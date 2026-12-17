package com.messages.app.data.repository

import android.content.Context
import android.net.Uri
import android.provider.Telephony
import com.messages.app.core.common.BackupDocument
import com.messages.app.core.common.OtpDetector
import com.messages.app.core.common.PhoneNumberNormalizer
import com.messages.app.core.common.SmsBackupCrypto
import com.messages.app.core.common.SmsBackupSerializer
import com.messages.app.core.common.SmsBackupSerializer.toBackupRecord
import com.messages.app.core.common.SpamDetector
import com.messages.app.data.contacts.ContactsDataSource
import com.messages.app.data.database.BlockedNumberEntity
import com.messages.app.data.database.CachedConversationEntity
import com.messages.app.data.database.ConversationStateEntity
import com.messages.app.data.database.MessageStatusOverlayEntity
import com.messages.app.data.database.MessagesDatabase
import com.messages.app.data.database.ScheduledSmsEntity
import com.messages.app.data.database.SpamRuleEntity
import com.messages.app.data.sms.RawConversationSummary
import com.messages.app.data.sms.ScheduledSmsScheduler
import com.messages.app.data.sms.SimInfoProvider
import com.messages.app.data.sms.SystemSmsDataSource
import com.messages.app.domain.model.BackupRestoreSummary
import com.messages.app.domain.model.BlockedNumber
import com.messages.app.domain.model.ContactInfo
import com.messages.app.domain.model.Conversation
import com.messages.app.domain.model.DeliveryStatus
import com.messages.app.domain.model.ScheduledSms
import com.messages.app.domain.model.ScheduledSmsStatus
import com.messages.app.domain.model.SimInfo
import com.messages.app.domain.model.SmsMessage
import com.messages.app.domain.model.SpamRule
import com.messages.app.domain.model.UserPreferences
import com.messages.app.domain.repository.SettingsRepository
import com.messages.app.domain.repository.SmsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalCoroutinesApi::class)
class SmsRepositoryImpl(
    private val context: Context,
    private val database: MessagesDatabase,
    private val systemSmsDataSource: SystemSmsDataSource,
    private val contactsDataSource: ContactsDataSource,
    private val simInfoProvider: SimInfoProvider,
    private val scheduler: ScheduledSmsScheduler,
    private val settingsRepository: SettingsRepository
) : SmsRepository {

    private val conversationStateDao = database.conversationStateDao()
    private val blockedNumberDao = database.blockedNumberDao()
    private val spamRuleDao = database.spamRuleDao()
    private val scheduledSmsDao = database.scheduledSmsDao()
    private val statusOverlayDao = database.messageStatusOverlayDao()
    private val cachedConversationDao = database.cachedConversationDao()

    private val syncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var lastSyncedEntities: List<CachedConversationEntity>? = null

    private val progressiveRawSummariesFlow: Flow<List<RawConversationSummary>> =
        systemSmsDataSource.observeSmsChanges()
            .transformLatest {
                val recent = systemSmsDataSource.loadRecentRawConversations(limitMessagesScan = 350)
                if (recent.isNotEmpty()) {
                    emit(recent)
                }
                val full = systemSmsDataSource.loadRawConversations(limitMessagesScan = 10_000)
                if (full != recent || recent.isEmpty()) {
                    emit(full)
                }
            }
            .distinctUntilChanged()
            .flowOn(Dispatchers.IO)

    override fun observeConversations(): Flow<List<Conversation>> {
        val liveMergedFlow = combine(
            progressiveRawSummariesFlow,
            contactsDataSource.observeContacts(),
            conversationStateDao.observeAll(),
            blockedNumberDao.observeAll(),
            spamRuleDao.observeAll(),
            settingsRepository.preferences
        ) { flows ->
            @Suppress("UNCHECKED_CAST")
            val rawConversations = flows[0] as List<RawConversationSummary>
            @Suppress("UNCHECKED_CAST")
            val contacts = flows[1] as List<ContactInfo>
            @Suppress("UNCHECKED_CAST")
            val states = flows[2] as List<ConversationStateEntity>
            @Suppress("UNCHECKED_CAST")
            val blockedEntities = flows[3] as List<BlockedNumberEntity>
            @Suppress("UNCHECKED_CAST")
            val ruleEntities = flows[4] as List<SpamRuleEntity>
            val prefs = flows[5] as UserPreferences

            mergeConversations(
                rawConversations = rawConversations,
                contacts = contacts,
                states = states,
                blockedEntities = blockedEntities,
                ruleEntities = ruleEntities,
                prefs = prefs
            )
        }
            .distinctUntilChanged()
            .flowOn(Dispatchers.Default)

        return flow {
            val cached = withContext(Dispatchers.IO) {
                cachedConversationDao.getAll().map { it.toDomain() }
            }
            if (cached.isNotEmpty()) {
                emit(cached)
            }
            liveMergedFlow.collect { fresh ->
                emit(fresh)
                val entities = fresh.map { it.toCacheEntity() }
                if (entities != lastSyncedEntities) {
                    lastSyncedEntities = entities
                    syncScope.launch {
                        runCatching { cachedConversationDao.replaceAll(entities) }
                    }
                }
            }
        }
    }

    private fun mergeConversations(
        rawConversations: List<RawConversationSummary>,
        contacts: List<ContactInfo>,
        states: List<ConversationStateEntity>,
        blockedEntities: List<BlockedNumberEntity>,
        ruleEntities: List<SpamRuleEntity>,
        prefs: UserPreferences
    ): List<Conversation> {
        if (rawConversations.isEmpty()) return emptyList()

        val contactByKey = HashMap<String, ContactInfo>(contacts.size)
        for (contact in contacts) {
            val key = PhoneNumberNormalizer.matchingKey(contact.phoneNumber)
            if (key.isNotEmpty() && !contactByKey.containsKey(key)) {
                contactByKey[key] = contact
            }
        }
        val stateByKey = states.associateBy { it.addressKey }
        val blocked = blockedEntities.map { it.toDomain() }
        val blockedKeys = HashSet<String>(blocked.size)
        for (entry in blocked) {
            val k = PhoneNumberNormalizer.matchingKey(entry.normalizedNumber)
            if (k.isNotEmpty()) blockedKeys.add(k)
        }
        val rules = ruleEntities.map { it.toDomain() }

        return rawConversations.map { raw ->
            val senderKey = PhoneNumberNormalizer.matchingKey(raw.address)
            val matchKey = senderKey.ifBlank { "thread:${raw.threadId}" }
            val contact = if (senderKey.isNotEmpty()) contactByKey[senderKey] else null
            val state = stateByKey[matchKey]
            val isBlocked = senderKey.isNotEmpty() && senderKey in blockedKeys

            val autoSpam = if (state?.explicitlyMarkedNotSpam == true) {
                false
            } else {
                SpamDetector.evaluate(
                    sender = raw.address,
                    body = raw.latestBody,
                    blockedNumbers = blocked,
                    customRules = rules,
                    heuristicsEnabled = prefs.spamFilterEnabled,
                    isBlockedKnown = isBlocked
                ).isSpam
            }

            Conversation(
                threadId = raw.threadId,
                address = raw.address,
                normalizedAddress = raw.normalizedAddress,
                contactName = contact?.displayName,
                contactPhotoUri = contact?.photoUri,
                snippet = raw.latestBody,
                timestamp = raw.latestTimestamp,
                unreadCount = raw.unreadCount,
                messageCount = raw.messageCount,
                isArchived = state?.isArchived ?: false,
                isPinned = state?.isPinned ?: false,
                isSpam = (state?.isSpam ?: false) || autoSpam || isBlocked,
                isBlocked = isBlocked,
                lastSubscriptionId = raw.lastSubscriptionId,
                detectedOtp = if (prefs.otpAutoHighlightEnabled) raw.detectedOtp else null
            )
        }.sortedWith(
            compareByDescending<Conversation> { it.isPinned }
                .thenByDescending { it.timestamp }
        )
    }

    override fun observeMessages(threadId: Long, addressFallback: String?): Flow<List<SmsMessage>> {
        return combine(
            systemSmsDataSource.observeSmsChanges(),
            statusOverlayDao.observeAll(),
            settingsRepository.preferences
        ) { _, overlays, prefs ->
            val overlayMap = overlays.associateBy { it.smsId }
            systemSmsDataSource.loadMessagesForThread(threadId, addressFallback).map { msg ->
                val overlay = overlayMap[msg.id]
                val effectiveStatus = overlay?.deliveryStatus?.let {
                    runCatching { DeliveryStatus.valueOf(it) }.getOrNull()
                } ?: msg.deliveryStatus
                val effectiveSubId = if (msg.subscriptionId > 0) msg.subscriptionId else (overlay?.subscriptionId ?: -1)
                msg.copy(
                    deliveryStatus = effectiveStatus,
                    subscriptionId = effectiveSubId,
                    errorCode = overlay?.errorCode ?: msg.errorCode,
                    detectedOtp = if (prefs.otpAutoHighlightEnabled && msg.isIncoming) {
                        msg.detectedOtp ?: OtpDetector.extractOtp(msg.body)
                    } else null
                )
            }
        }.flowOn(Dispatchers.IO)
    }

    override fun observeMessageById(messageId: Long): Flow<SmsMessage?> {
        return combine(
            systemSmsDataSource.observeSmsChanges(),
            statusOverlayDao.observeAll()
        ) { _, overlays ->
            val msg = systemSmsDataSource.loadMessageById(messageId) ?: return@combine null
            val overlay = overlays.firstOrNull { it.smsId == messageId }
            val effectiveStatus = overlay?.deliveryStatus?.let {
                runCatching { DeliveryStatus.valueOf(it) }.getOrNull()
            } ?: msg.deliveryStatus
            msg.copy(
                deliveryStatus = effectiveStatus,
                subscriptionId = if (msg.subscriptionId > 0) msg.subscriptionId else (overlay?.subscriptionId ?: -1),
                errorCode = overlay?.errorCode ?: msg.errorCode
            )
        }.flowOn(Dispatchers.IO)
    }

    override fun observeBlockedNumbers(): Flow<List<BlockedNumber>> =
        blockedNumberDao.observeAll().map { list -> list.map { it.toDomain() } }

    override fun observeSpamRules(): Flow<List<SpamRule>> =
        spamRuleDao.observeAll().map { list -> list.map { it.toDomain() } }

    override fun observeScheduledMessages(): Flow<List<ScheduledSms>> =
        scheduledSmsDao.observeAll().map { list -> list.map { it.toDomain() } }

    override fun getActiveSims(): List<SimInfo> = simInfoProvider.getActiveSims()

    override fun refreshConversations() {
        systemSmsDataSource.notifyLocalSmsChange()
        contactsDataSource.notifyContactsChanged()
    }

    override suspend fun searchConversationsAndMessages(
        query: String
    ): Pair<List<Conversation>, List<SmsMessage>> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext emptyList<Conversation>() to emptyList()
        val cached = cachedConversationDao.getAll().map { it.toDomain() }
        val allConversations = if (cached.isNotEmpty()) cached else observeConversations().first()
        val matchedConversations = allConversations.filter { conv ->
            conv.displayTitle.contains(trimmed, ignoreCase = true) ||
                conv.address.contains(trimmed, ignoreCase = true) ||
                conv.snippet.contains(trimmed, ignoreCase = true)
        }
        val matchedMessages = systemSmsDataSource.searchMessages(trimmed)
        matchedConversations to matchedMessages
    }

    override suspend fun sendSms(address: String, body: String, subscriptionId: Int): Result<Long> {
        val prefs = settingsRepository.preferences.first()
        val resolvedSubId = if (subscriptionId > 0) subscriptionId else prefs.defaultSimSubscriptionId
        val result = systemSmsDataSource.sendSms(
            address = address,
            body = body,
            subscriptionId = resolvedSubId,
            requestDeliveryReport = prefs.deliveryReportsEnabled
        )
        result.onSuccess { smsId ->
            if (smsId > 0) {
                statusOverlayDao.upsert(
                    MessageStatusOverlayEntity(
                        smsId = smsId,
                        deliveryStatus = DeliveryStatus.SENDING.name,
                        subscriptionId = resolvedSubId
                    )
                )
            }
        }
        return result
    }

    override suspend fun retrySendSms(messageId: Long): Result<Unit> {
        val msg = systemSmsDataSource.loadMessageById(messageId)
            ?: return Result.failure(IllegalArgumentException("Message no longer exists"))
        val sendResult = sendSms(msg.address, msg.body, msg.subscriptionId)
        if (sendResult.isSuccess) {
            systemSmsDataSource.deleteMessage(messageId)
        }
        return sendResult.map { }
    }

    override suspend fun markThreadAsRead(threadId: Long): Result<Unit> =
        systemSmsDataSource.markThreadAsRead(threadId)

    override suspend fun deleteMessage(messageId: Long): Result<Unit> {
        statusOverlayDao.deleteBySmsId(messageId)
        return systemSmsDataSource.deleteMessage(messageId)
    }

    override suspend fun deleteMessages(messageIds: Set<Long>): Result<Unit> {
        var lastError: Throwable? = null
        for (id in messageIds) {
            val res = deleteMessage(id)
            if (res.isFailure) lastError = res.exceptionOrNull()
        }
        return if (lastError != null) Result.failure(lastError) else Result.success(Unit)
    }

    override suspend fun deleteConversation(threadId: Long): Result<Unit> =
        systemSmsDataSource.deleteConversation(threadId)

    override suspend fun setArchived(threadId: Long, address: String, archived: Boolean) {
        val key = addressStateKey(address, threadId)
        val existing = conversationStateDao.getByKey(key)
        conversationStateDao.upsert(
            (existing ?: ConversationStateEntity(addressKey = key, threadId = threadId)).copy(
                threadId = threadId,
                isArchived = archived,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    override suspend fun setPinned(threadId: Long, address: String, pinned: Boolean) {
        val key = addressStateKey(address, threadId)
        val existing = conversationStateDao.getByKey(key)
        conversationStateDao.upsert(
            (existing ?: ConversationStateEntity(addressKey = key, threadId = threadId)).copy(
                threadId = threadId,
                isPinned = pinned,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    override suspend fun setSpam(threadId: Long, address: String, isSpam: Boolean) {
        val key = addressStateKey(address, threadId)
        val existing = conversationStateDao.getByKey(key)
        conversationStateDao.upsert(
            (existing ?: ConversationStateEntity(addressKey = key, threadId = threadId)).copy(
                threadId = threadId,
                isSpam = isSpam,
                explicitlyMarkedNotSpam = !isSpam,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    override suspend fun blockNumber(address: String, reason: String?) {
        val normalized = PhoneNumberNormalizer.normalize(address)
        if (normalized.isBlank()) return
        blockedNumberDao.upsert(
            BlockedNumberEntity(
                normalizedNumber = normalized,
                displayNumber = address,
                reason = reason?.takeIf { it.isNotBlank() }
            )
        )
    }

    override suspend fun unblockNumber(normalizedNumber: String) {
        blockedNumberDao.delete(normalizedNumber)
    }

    override suspend fun addSpamRule(
        pattern: String,
        isRegex: Boolean,
        matchSender: Boolean,
        matchBody: Boolean
    ) {
        if (pattern.isBlank()) return
        spamRuleDao.insert(
            SpamRuleEntity(
                pattern = pattern.trim(),
                isRegex = isRegex,
                matchSender = matchSender,
                matchBody = matchBody,
                isEnabled = true
            )
        )
    }

    override suspend fun toggleSpamRule(ruleId: Long, enabled: Boolean) {
        spamRuleDao.setEnabled(ruleId, enabled)
    }

    override suspend fun deleteSpamRule(ruleId: Long) {
        spamRuleDao.deleteById(ruleId)
    }

    override suspend fun scheduleSms(scheduledSms: ScheduledSms): Long {
        val id = scheduledSmsDao.insert(scheduledSms.toEntity())
        val persisted = scheduledSms.copy(id = id)
        if (persisted.status == ScheduledSmsStatus.PENDING) {
            scheduler.schedule(persisted)
        }
        return id
    }

    override suspend fun updateScheduledSms(scheduledSms: ScheduledSms) {
        scheduledSmsDao.update(scheduledSms.toEntity())
        if (scheduledSms.status == ScheduledSmsStatus.PENDING) {
            scheduler.schedule(scheduledSms)
        } else {
            scheduler.cancel(scheduledSms.id)
        }
    }

    override suspend fun cancelScheduledSms(id: Long) {
        scheduledSmsDao.updateStatus(id, ScheduledSmsStatus.CANCELLED.name, null)
        scheduler.cancel(id)
    }

    override suspend fun deleteScheduledSms(id: Long) {
        scheduler.cancel(id)
        scheduledSmsDao.deleteById(id)
    }

    override suspend fun getPendingScheduledSms(): List<ScheduledSms> =
        scheduledSmsDao.getPending().map { it.toDomain() }

    override suspend fun getOrCreateThreadId(address: String): Long =
        systemSmsDataSource.getOrCreateThreadId(address)

    override suspend fun exportBackup(
        destinationUri: Uri,
        passphrase: String?
    ): Result<BackupRestoreSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val messages = systemSmsDataSource.getAllMessagesForBackup()
            val states = conversationStateDao.observeAll().first()
            val blocked = blockedNumberDao.getAll().map { it.toDomain() }
            val rules = spamRuleDao.observeAll().first().map { it.toDomain() }
            val scheduled = scheduledSmsDao.observeAll().first().map { it.toDomain() }

            val doc = BackupDocument(
                exportedAt = System.currentTimeMillis(),
                messages = messages.map { it.toBackupRecord() },
                archivedAddresses = states.filter { it.isArchived }.map { it.addressKey },
                spamAddresses = states.filter { it.isSpam }.map { it.addressKey },
                blockedNumbers = blocked,
                spamRules = rules,
                scheduledMessages = scheduled
            )
            val plainJson = SmsBackupSerializer.toJson(doc)
            val nonBlankPassphrase = passphrase?.takeIf { it.isNotBlank() }
            val useEncryption = nonBlankPassphrase != null
            val outputContent = if (nonBlankPassphrase != null) {
                SmsBackupCrypto.encrypt(plainJson, nonBlankPassphrase)
            } else {
                plainJson
            }

            context.contentResolver.openOutputStream(destinationUri)?.use { stream ->
                stream.write(outputContent.toByteArray(Charsets.UTF_8))
            } ?: error("Unable to open destination file")

            BackupRestoreSummary(
                conversationsCount = messages.map { it.threadId }.distinct().size,
                messagesCount = messages.size,
                blockedCount = blocked.size,
                rulesCount = rules.size,
                scheduledCount = scheduled.size,
                encrypted = useEncryption
            )
        }
    }

    override suspend fun importBackup(
        sourceUri: Uri,
        passphrase: String?
    ): Result<BackupRestoreSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val raw = context.contentResolver.openInputStream(sourceUri)?.use { stream ->
                stream.bufferedReader(Charsets.UTF_8).readText()
            } ?: error("Unable to read backup file")

            val encrypted = SmsBackupCrypto.isEncryptedEnvelope(raw)
            val plainJson = if (encrypted) {
                val pass = passphrase?.takeIf { it.isNotBlank() }
                    ?: error("This backup is encrypted. Please enter your passphrase.")
                runCatching { SmsBackupCrypto.decrypt(raw, pass) }
                    .getOrElse { error("Incorrect passphrase or corrupted backup file.") }
            } else {
                raw
            }

            val doc = SmsBackupSerializer.fromJson(plainJson)

            var restoredMessages = 0
            val existingKeys = systemSmsDataSource.getAllMessagesForBackup()
                .map { "${PhoneNumberNormalizer.matchingKey(it.address)}:${it.timestamp}:${it.body.hashCode()}" }
                .toHashSet()

            for (msg in doc.messages) {
                val dedup = "${PhoneNumberNormalizer.matchingKey(msg.address)}:${msg.timestamp}:${msg.body.hashCode()}"
                if (dedup !in existingKeys) {
                    val inserted = systemSmsDataSource.insertBackupMessage(
                        address = msg.address,
                        body = msg.body,
                        timestamp = msg.timestamp,
                        isIncoming = msg.isIncoming,
                        isRead = msg.isRead,
                        subscriptionId = msg.subscriptionId
                    )
                    if (inserted) restoredMessages++
                }
            }

            doc.archivedAddresses.forEach { key ->
                val existing = conversationStateDao.getByKey(key)
                conversationStateDao.upsert(
                    (existing ?: ConversationStateEntity(addressKey = key, threadId = 0L)).copy(
                        isArchived = true
                    )
                )
            }
            doc.spamAddresses.forEach { key ->
                val existing = conversationStateDao.getByKey(key)
                conversationStateDao.upsert(
                    (existing ?: ConversationStateEntity(addressKey = key, threadId = 0L)).copy(
                        isSpam = true
                    )
                )
            }
            doc.blockedNumbers.forEach { blocked ->
                blockedNumberDao.upsert(
                    BlockedNumberEntity(
                        normalizedNumber = blocked.normalizedNumber,
                        displayNumber = blocked.displayNumber,
                        reason = blocked.reason,
                        blockedAt = blocked.blockedAt
                    )
                )
            }
            doc.spamRules.forEach { rule ->
                spamRuleDao.insert(
                    SpamRuleEntity(
                        pattern = rule.pattern,
                        isRegex = rule.isRegex,
                        matchSender = rule.matchSender,
                        matchBody = rule.matchBody,
                        isEnabled = rule.isEnabled,
                        createdAt = rule.createdAt
                    )
                )
            }
            doc.scheduledMessages.forEach { item ->
                if (item.status == ScheduledSmsStatus.PENDING && item.scheduledAtMillis > System.currentTimeMillis()) {
                    scheduleSms(item)
                }
            }

            systemSmsDataSource.notifyLocalSmsChange()

            BackupRestoreSummary(
                conversationsCount = doc.messages.map { PhoneNumberNormalizer.matchingKey(it.address) }.distinct().size,
                messagesCount = restoredMessages,
                blockedCount = doc.blockedNumbers.size,
                rulesCount = doc.spamRules.size,
                scheduledCount = doc.scheduledMessages.size,
                encrypted = encrypted
            )
        }
    }

    suspend fun handleIncomingSmsStatusUpdate(
        smsId: Long,
        newBoxType: Int,
        deliveryStatus: DeliveryStatus,
        subscriptionId: Int,
        errorCode: Int
    ) {
        if (smsId <= 0) return
        val statusCode = when (deliveryStatus) {
            DeliveryStatus.DELIVERED -> Telephony.Sms.STATUS_COMPLETE
            DeliveryStatus.FAILED -> Telephony.Sms.STATUS_FAILED
            else -> Telephony.Sms.STATUS_NONE
        }
        systemSmsDataSource.updateSmsStatus(smsId, newBoxType, statusCode, errorCode)
        statusOverlayDao.upsert(
            MessageStatusOverlayEntity(
                smsId = smsId,
                deliveryStatus = deliveryStatus.name,
                subscriptionId = subscriptionId,
                errorCode = errorCode
            )
        )
    }

    suspend fun executeScheduledSms(scheduledId: Long) {
        val entity = scheduledSmsDao.getById(scheduledId) ?: return
        if (entity.status != ScheduledSmsStatus.PENDING.name) return
        val result = sendSms(entity.recipientAddress, entity.body, entity.subscriptionId)
        if (result.isSuccess) {
            scheduledSmsDao.updateStatus(scheduledId, ScheduledSmsStatus.SENT.name, null)
        } else {
            scheduledSmsDao.updateStatus(
                scheduledId,
                ScheduledSmsStatus.FAILED.name,
                result.exceptionOrNull()?.message ?: "Failed to send scheduled message"
            )
        }
    }

    private fun addressStateKey(address: String, threadId: Long): String {
        val key = PhoneNumberNormalizer.matchingKey(address)
        return key.ifBlank { "thread:$threadId" }
    }

    private fun CachedConversationEntity.toDomain() = Conversation(
        threadId = threadId,
        address = address,
        normalizedAddress = normalizedAddress,
        contactName = contactName,
        contactPhotoUri = contactPhotoUri,
        snippet = snippet,
        timestamp = timestamp,
        unreadCount = unreadCount,
        messageCount = messageCount,
        isArchived = isArchived,
        isPinned = isPinned,
        isSpam = isSpam,
        isBlocked = isBlocked,
        lastSubscriptionId = lastSubscriptionId,
        detectedOtp = detectedOtp
    )

    private fun Conversation.toCacheEntity() = CachedConversationEntity(
        threadId = threadId,
        address = address,
        normalizedAddress = normalizedAddress,
        contactName = contactName,
        contactPhotoUri = contactPhotoUri,
        snippet = snippet,
        timestamp = timestamp,
        unreadCount = unreadCount,
        messageCount = messageCount,
        isArchived = isArchived,
        isPinned = isPinned,
        isSpam = isSpam,
        isBlocked = isBlocked,
        lastSubscriptionId = lastSubscriptionId,
        detectedOtp = detectedOtp
    )

    private fun BlockedNumberEntity.toDomain() = BlockedNumber(
        normalizedNumber = normalizedNumber,
        displayNumber = displayNumber,
        reason = reason,
        blockedAt = blockedAt
    )

    private fun SpamRuleEntity.toDomain() = SpamRule(
        id = id,
        pattern = pattern,
        isRegex = isRegex,
        matchSender = matchSender,
        matchBody = matchBody,
        isEnabled = isEnabled,
        createdAt = createdAt
    )

    private fun ScheduledSmsEntity.toDomain() = ScheduledSms(
        id = id,
        recipientAddress = recipientAddress,
        recipientName = recipientName,
        body = body,
        scheduledAtMillis = scheduledAtMillis,
        subscriptionId = subscriptionId,
        status = runCatching { ScheduledSmsStatus.valueOf(status) }.getOrDefault(ScheduledSmsStatus.PENDING),
        errorMessage = errorMessage,
        createdAt = createdAt
    )

    private fun ScheduledSms.toEntity() = ScheduledSmsEntity(
        id = id,
        recipientAddress = recipientAddress,
        recipientName = recipientName,
        body = body,
        scheduledAtMillis = scheduledAtMillis,
        subscriptionId = subscriptionId,
        status = status.name,
        errorMessage = errorMessage,
        createdAt = createdAt
    )
}
