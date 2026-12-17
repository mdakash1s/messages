package com.messages.app.data.sms

import android.app.PendingIntent
import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Telephony
import com.messages.app.core.common.OtpDetector
import com.messages.app.core.common.PhoneNumberNormalizer
import com.messages.app.core.permissions.PermissionAndRoleHelper
import com.messages.app.domain.model.DeliveryStatus
import com.messages.app.domain.model.MessageBoxType
import com.messages.app.domain.model.SmsMessage
import com.messages.app.receiver.SmsStatusReceiver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class RawConversationSummary(
    val threadId: Long,
    val address: String,
    val normalizedAddress: String,
    val latestBody: String,
    val latestTimestamp: Long,
    val unreadCount: Int,
    val messageCount: Int,
    val latestIsIncoming: Boolean,
    val lastSubscriptionId: Int,
    val detectedOtp: String?
)

class SystemSmsDataSource(
    private val context: Context,
    private val simInfoProvider: SimInfoProvider
) {
    private val contentResolver: ContentResolver = context.contentResolver
    private val manualRefreshTrigger = MutableSharedFlow<Unit>(extraBufferCapacity = 8)

    @Volatile
    private var supportsSubIdColumn: Boolean = true

    fun notifyLocalSmsChange() {
        manualRefreshTrigger.tryEmit(Unit)
    }

    fun observeSmsChanges(): Flow<Unit> = callbackFlow {
        trySend(Unit)
        var pendingDebounceJob: Job? = null

        val scheduleEmit = {
            pendingDebounceJob?.cancel()
            pendingDebounceJob = launch {
                delay(120L)
                trySend(Unit)
            }
        }

        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                scheduleEmit()
            }

            override fun onChange(selfChange: Boolean, uri: Uri?) {
                scheduleEmit()
            }
        }
        runCatching {
            contentResolver.registerContentObserver(Telephony.Sms.CONTENT_URI, true, observer)
        }
        val refreshJob = launch {
            manualRefreshTrigger.collect { trySend(Unit) }
        }
        awaitClose {
            pendingDebounceJob?.cancel()
            refreshJob.cancel()
            runCatching { contentResolver.unregisterContentObserver(observer) }
        }
    }.flowOn(Dispatchers.IO)

    suspend fun loadRecentRawConversations(limitMessagesScan: Int = 350): List<RawConversationSummary> =
        loadRawConversations(limitMessagesScan = limitMessagesScan)

    suspend fun loadRawConversations(
        limitMessagesScan: Int = 10_000
    ): List<RawConversationSummary> =
        withContext(Dispatchers.IO) {
            if (!PermissionAndRoleHelper.canReadSms(context)) {
                return@withContext emptyList()
            }

            val summaries = LinkedHashMap<Long, MutableConversationAcc>()
            querySmsCursor(
                projection = conversationScanProjection(),
                fallbackProjection = CONVERSATION_SCAN_PROJECTION_BASE
            )?.use { cursor ->
                val colThread = cursor.getColumnIndex(Telephony.Sms.THREAD_ID)
                val colAddress = cursor.getColumnIndex(Telephony.Sms.ADDRESS)
                val colBody = cursor.getColumnIndex(Telephony.Sms.BODY)
                val colDate = cursor.getColumnIndex(Telephony.Sms.DATE)
                val colRead = cursor.getColumnIndex(Telephony.Sms.READ)
                val colType = cursor.getColumnIndex(Telephony.Sms.TYPE)
                val colSubId = cursor.getColumnIndex("sub_id")

                var scanned = 0
                while (cursor.moveToNext() && scanned < limitMessagesScan) {
                    scanned++
                    val rawThreadId = if (colThread >= 0 && !cursor.isNull(colThread)) cursor.getLong(colThread) else -1L
                    val address = if (colAddress >= 0 && !cursor.isNull(colAddress)) cursor.getString(colAddress).orEmpty() else ""
                    val effectiveThreadId = if (rawThreadId > 0L) {
                        rawThreadId
                    } else if (address.isNotBlank()) {
                        syntheticThreadId(address)
                    } else {
                        continue
                    }

                    val body = if (colBody >= 0 && !cursor.isNull(colBody)) cursor.getString(colBody).orEmpty() else ""
                    val date = if (colDate >= 0 && !cursor.isNull(colDate)) cursor.getLong(colDate) else 0L
                    val isRead = if (colRead >= 0 && !cursor.isNull(colRead)) cursor.getInt(colRead) == 1 else true
                    val type = if (colType >= 0 && !cursor.isNull(colType)) cursor.getInt(colType) else Telephony.Sms.MESSAGE_TYPE_INBOX
                    val subId = if (colSubId >= 0 && !cursor.isNull(colSubId)) cursor.getInt(colSubId) else -1
                    val isIncoming = type == Telephony.Sms.MESSAGE_TYPE_INBOX

                    val acc = summaries[effectiveThreadId]
                    if (acc == null) {
                        summaries[effectiveThreadId] = MutableConversationAcc(
                            threadId = effectiveThreadId,
                            address = address,
                            normalizedAddress = PhoneNumberNormalizer.normalize(address),
                            latestBody = body,
                            latestTimestamp = date,
                            unreadCount = if (!isRead && isIncoming) 1 else 0,
                            messageCount = 1,
                            latestIsIncoming = isIncoming,
                            lastSubscriptionId = subId,
                            detectedOtp = if (isIncoming) OtpDetector.extractOtp(body) else null
                        )
                    } else {
                        acc.messageCount += 1
                        if (!isRead && isIncoming) {
                            acc.unreadCount += 1
                        }
                        if (date > acc.latestTimestamp) {
                            acc.latestBody = body
                            acc.latestTimestamp = date
                            acc.latestIsIncoming = isIncoming
                            acc.lastSubscriptionId = subId
                            acc.detectedOtp = if (isIncoming) OtpDetector.extractOtp(body) else null
                            if (address.isNotBlank()) {
                                acc.address = address
                                acc.normalizedAddress = PhoneNumberNormalizer.normalize(address)
                            }
                        } else if (acc.address.isBlank() && address.isNotBlank()) {
                            acc.address = address
                            acc.normalizedAddress = PhoneNumberNormalizer.normalize(address)
                        }
                    }
                }
            }
            summaries.values
                .map { it.toSummary() }
                .sortedByDescending { it.latestTimestamp }
        }

    suspend fun loadMessagesForThread(threadId: Long, addressFallback: String? = null): List<SmsMessage> =
        withContext(Dispatchers.IO) {
            if (!PermissionAndRoleHelper.canReadSms(context)) {
                return@withContext emptyList()
            }

            fun queryBy(selection: String, selectionArgs: Array<String>): List<SmsMessage> {
                val list = mutableListOf<SmsMessage>()
                queryWithSubIdFallback(
                    uri = Telephony.Sms.CONTENT_URI,
                    projection = messageListProjection(),
                    fallbackProjection = MESSAGE_LIST_PROJECTION_BASE,
                    selection = selection,
                    selectionArgs = selectionArgs,
                    sortOrder = "${Telephony.Sms.DATE} ASC"
                )?.use { cursor ->
                    val indices = CursorIndices.from(cursor)
                    while (cursor.moveToNext()) {
                        list.add(cursor.toSmsMessage(indices))
                    }
                }
                return list.sortedBy { it.timestamp }
            }

            if (threadId > 0L) {
                val byThread = queryBy("${Telephony.Sms.THREAD_ID} = ?", arrayOf(threadId.toString()))
                if (byThread.isNotEmpty()) return@withContext byThread
            }
            if (!addressFallback.isNullOrBlank()) {
                return@withContext queryBy("${Telephony.Sms.ADDRESS} = ?", arrayOf(addressFallback))
            }
            emptyList()
        }

    suspend fun loadMessageById(messageId: Long): SmsMessage? = withContext(Dispatchers.IO) {
        if (!PermissionAndRoleHelper.canReadSms(context)) {
            return@withContext null
        }
        queryWithSubIdFallback(
            uri = ContentUris.withAppendedId(Telephony.Sms.CONTENT_URI, messageId),
            projection = messageListProjection(),
            fallbackProjection = MESSAGE_LIST_PROJECTION_BASE,
            selection = null,
            selectionArgs = null,
            sortOrder = null
        )?.use { cursor ->
            if (cursor.moveToFirst()) cursor.toSmsMessage(CursorIndices.from(cursor)) else null
        }
    }

    suspend fun searchMessages(query: String, limit: Int = 150): List<SmsMessage> =
        withContext(Dispatchers.IO) {
            val trimmed = query.trim()
            if (trimmed.isEmpty()) return@withContext emptyList()
            if (!PermissionAndRoleHelper.canReadSms(context)) {
                return@withContext emptyList()
            }
            val pattern = "%$trimmed%"
            val results = mutableListOf<SmsMessage>()
            queryWithSubIdFallback(
                uri = Telephony.Sms.CONTENT_URI,
                projection = messageListProjection(),
                fallbackProjection = MESSAGE_LIST_PROJECTION_BASE,
                selection = "${Telephony.Sms.BODY} LIKE ? OR ${Telephony.Sms.ADDRESS} LIKE ?",
                selectionArgs = arrayOf(pattern, pattern),
                sortOrder = "${Telephony.Sms.DATE} DESC"
            )?.use { cursor ->
                val indices = CursorIndices.from(cursor)
                while (cursor.moveToNext() && results.size < limit) {
                    results.add(cursor.toSmsMessage(indices))
                }
            }
            results
        }

    suspend fun getAllMessagesForBackup(): List<SmsMessage> = withContext(Dispatchers.IO) {
        if (!PermissionAndRoleHelper.canReadSms(context)) {
            return@withContext emptyList()
        }
        val list = mutableListOf<SmsMessage>()
        queryWithSubIdFallback(
            uri = Telephony.Sms.CONTENT_URI,
            projection = messageListProjection(),
            fallbackProjection = MESSAGE_LIST_PROJECTION_BASE,
            selection = null,
            selectionArgs = null,
            sortOrder = "${Telephony.Sms.DATE} ASC"
        )?.use { cursor ->
            val indices = CursorIndices.from(cursor)
            while (cursor.moveToNext()) {
                list.add(cursor.toSmsMessage(indices))
            }
        }
        list
    }

    suspend fun getOrCreateThreadId(address: String): Long = withContext(Dispatchers.IO) {
        runCatching {
            Telephony.Threads.getOrCreateThreadId(context, address)
        }.getOrDefault(-1L)
    }

    suspend fun insertIncomingSms(
        address: String,
        body: String,
        timestamp: Long,
        subscriptionId: Int,
        isRead: Boolean = false
    ): Long? = withContext(Dispatchers.IO) {
        if (!PermissionAndRoleHelper.isDefaultSmsApp(context)) return@withContext null
        runCatching {
            val threadId = getOrCreateThreadId(address)
            val values = ContentValues().apply {
                put(Telephony.Sms.ADDRESS, address)
                put(Telephony.Sms.BODY, body)
                put(Telephony.Sms.DATE, timestamp)
                put(Telephony.Sms.DATE_SENT, timestamp)
                put(Telephony.Sms.READ, if (isRead) 1 else 0)
                put(Telephony.Sms.SEEN, if (isRead) 1 else 0)
                put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_INBOX)
                if (threadId > 0) put(Telephony.Sms.THREAD_ID, threadId)
                if (subscriptionId > 0) put("sub_id", subscriptionId)
            }
            val uri = contentResolver.insert(Telephony.Sms.Inbox.CONTENT_URI, values)
            notifyLocalSmsChange()
            uri?.let(ContentUris::parseId)
        }.getOrNull()
    }

    suspend fun insertBackupMessage(
        address: String,
        body: String,
        timestamp: Long,
        isIncoming: Boolean,
        isRead: Boolean,
        subscriptionId: Int
    ): Boolean = withContext(Dispatchers.IO) {
        if (!PermissionAndRoleHelper.isDefaultSmsApp(context)) return@withContext false
        runCatching {
            val threadId = getOrCreateThreadId(address)
            val values = ContentValues().apply {
                put(Telephony.Sms.ADDRESS, address)
                put(Telephony.Sms.BODY, body)
                put(Telephony.Sms.DATE, timestamp)
                put(Telephony.Sms.READ, if (isRead) 1 else 0)
                put(
                    Telephony.Sms.TYPE,
                    if (isIncoming) Telephony.Sms.MESSAGE_TYPE_INBOX else Telephony.Sms.MESSAGE_TYPE_SENT
                )
                if (threadId > 0) put(Telephony.Sms.THREAD_ID, threadId)
                if (subscriptionId > 0) put("sub_id", subscriptionId)
            }
            val uri = contentResolver.insert(Telephony.Sms.CONTENT_URI, values)
            uri != null
        }.getOrDefault(false)
    }

    suspend fun sendSms(
        address: String,
        body: String,
        subscriptionId: Int,
        requestDeliveryReport: Boolean
    ): Result<Long> = withContext(Dispatchers.IO) {
        val trimmedAddress = address.trim()
        val trimmedBody = body.trimEnd()
        if (trimmedAddress.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Recipient number is required"))
        }
        if (trimmedBody.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Message text cannot be empty"))
        }
        if (!PermissionAndRoleHelper.isPermissionGranted(context, android.Manifest.permission.SEND_SMS)) {
            return@withContext Result.failure(SecurityException("SEND_SMS permission is required"))
        }
        if (simInfoProvider.isAirplaneModeOn()) {
            return@withContext Result.failure(IllegalStateException("Airplane mode is on. Turn off Airplane mode to send SMS."))
        }
        if (!simInfoProvider.hasReadySim()) {
            return@withContext Result.failure(IllegalStateException("No active SIM card detected."))
        }

        val smsManager = simInfoProvider.getSmsManager(subscriptionId)
            ?: return@withContext Result.failure(IllegalStateException("SMS service unavailable on this device."))

        val now = System.currentTimeMillis()
        val threadId = getOrCreateThreadId(trimmedAddress)
        var smsId = -1L

        if (PermissionAndRoleHelper.isDefaultSmsApp(context)) {
            runCatching {
                val values = ContentValues().apply {
                    put(Telephony.Sms.ADDRESS, trimmedAddress)
                    put(Telephony.Sms.BODY, trimmedBody)
                    put(Telephony.Sms.DATE, now)
                    put(Telephony.Sms.READ, 1)
                    put(Telephony.Sms.SEEN, 1)
                    put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_QUEUED)
                    put(Telephony.Sms.STATUS, Telephony.Sms.STATUS_PENDING)
                    if (threadId > 0) put(Telephony.Sms.THREAD_ID, threadId)
                    if (subscriptionId > 0) put("sub_id", subscriptionId)
                }
                val uri = contentResolver.insert(Telephony.Sms.CONTENT_URI, values)
                if (uri != null) {
                    smsId = ContentUris.parseId(uri)
                }
            }
        }

        val parts = smsManager.divideMessage(trimmedBody)
        val baseReqCode = (if (smsId > 0) smsId.toInt() else (now and 0x7FFFFFFF).toInt())

        val sentIntents = ArrayList<PendingIntent>(parts.size)
        val deliveryIntents = if (requestDeliveryReport) ArrayList<PendingIntent>(parts.size) else null

        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

        for (index in parts.indices) {
            val sentIntent = Intent(context, SmsStatusReceiver::class.java).apply {
                action = SmsStatusReceiver.ACTION_SMS_SENT
                putExtra(SmsStatusReceiver.EXTRA_SMS_ID, smsId)
                putExtra(SmsStatusReceiver.EXTRA_SUB_ID, subscriptionId)
                putExtra(SmsStatusReceiver.EXTRA_PART_INDEX, index)
                putExtra(SmsStatusReceiver.EXTRA_TOTAL_PARTS, parts.size)
            }
            sentIntents.add(PendingIntent.getBroadcast(context, baseReqCode * 100 + index, sentIntent, flags))

            if (deliveryIntents != null) {
                val deliverIntent = Intent(context, SmsStatusReceiver::class.java).apply {
                    action = SmsStatusReceiver.ACTION_SMS_DELIVERED
                    putExtra(SmsStatusReceiver.EXTRA_SMS_ID, smsId)
                    putExtra(SmsStatusReceiver.EXTRA_SUB_ID, subscriptionId)
                    putExtra(SmsStatusReceiver.EXTRA_PART_INDEX, index)
                    putExtra(SmsStatusReceiver.EXTRA_TOTAL_PARTS, parts.size)
                }
                deliveryIntents.add(
                    PendingIntent.getBroadcast(context, baseReqCode * 100 + 50 + index, deliverIntent, flags)
                )
            }
        }

        return@withContext runCatching {
            if (parts.size == 1) {
                smsManager.sendTextMessage(
                    trimmedAddress,
                    null,
                    parts[0],
                    sentIntents[0],
                    deliveryIntents?.getOrNull(0)
                )
            } else {
                smsManager.sendMultipartTextMessage(
                    trimmedAddress,
                    null,
                    parts,
                    sentIntents,
                    deliveryIntents
                )
            }
            notifyLocalSmsChange()
            smsId
        }.onFailure {
            if (smsId > 0) {
                updateSmsStatus(smsId, Telephony.Sms.MESSAGE_TYPE_FAILED, Telephony.Sms.STATUS_FAILED, -1)
            }
        }
    }

    suspend fun updateSmsStatus(
        smsId: Long,
        boxType: Int,
        deliveryStatusCode: Int,
        errorCode: Int
    ) = withContext(Dispatchers.IO) {
        if (smsId <= 0 || !PermissionAndRoleHelper.isDefaultSmsApp(context)) return@withContext
        runCatching {
            val values = ContentValues().apply {
                put(Telephony.Sms.TYPE, boxType)
                put(Telephony.Sms.STATUS, deliveryStatusCode)
                if (errorCode >= 0) put(Telephony.Sms.ERROR_CODE, errorCode)
            }
            contentResolver.update(
                ContentUris.withAppendedId(Telephony.Sms.CONTENT_URI, smsId),
                values,
                null,
                null
            )
            notifyLocalSmsChange()
        }
    }

    suspend fun markThreadAsRead(threadId: Long): Result<Unit> = withContext(Dispatchers.IO) {
        if (threadId <= 0) return@withContext Result.success(Unit)
        if (!PermissionAndRoleHelper.isDefaultSmsApp(context)) {
            return@withContext Result.failure(
                IllegalStateException("Set Messages as your Default SMS app to mark system messages read.")
            )
        }
        runCatching {
            val values = ContentValues().apply {
                put(Telephony.Sms.READ, 1)
                put(Telephony.Sms.SEEN, 1)
            }
            contentResolver.update(
                Telephony.Sms.CONTENT_URI,
                values,
                "${Telephony.Sms.THREAD_ID} = ? AND ${Telephony.Sms.READ} = 0",
                arrayOf(threadId.toString())
            )
            notifyLocalSmsChange()
        }
    }

    suspend fun deleteMessage(messageId: Long): Result<Unit> = withContext(Dispatchers.IO) {
        if (!PermissionAndRoleHelper.isDefaultSmsApp(context)) {
            return@withContext Result.failure(
                IllegalStateException("Set Messages as your Default SMS app to delete messages.")
            )
        }
        runCatching {
            contentResolver.delete(
                ContentUris.withAppendedId(Telephony.Sms.CONTENT_URI, messageId),
                null,
                null
            )
            notifyLocalSmsChange()
        }
    }

    suspend fun deleteConversation(threadId: Long): Result<Unit> = withContext(Dispatchers.IO) {
        if (!PermissionAndRoleHelper.isDefaultSmsApp(context)) {
            return@withContext Result.failure(
                IllegalStateException("Set Messages as your Default SMS app to delete conversations.")
            )
        }
        runCatching {
            contentResolver.delete(
                Telephony.Sms.CONTENT_URI,
                "${Telephony.Sms.THREAD_ID} = ?",
                arrayOf(threadId.toString())
            )
            notifyLocalSmsChange()
        }
    }

    private fun querySmsCursor(
        projection: Array<String>,
        fallbackProjection: Array<String>
    ): Cursor? {
        return queryWithSubIdFallback(
            uri = Telephony.Sms.CONTENT_URI,
            projection = projection,
            fallbackProjection = fallbackProjection,
            selection = null,
            selectionArgs = null,
            sortOrder = "${Telephony.Sms.DATE} DESC"
        ) ?: queryWithSubIdFallback(
            uri = Telephony.Sms.CONTENT_URI,
            projection = projection,
            fallbackProjection = fallbackProjection,
            selection = null,
            selectionArgs = null,
            sortOrder = null
        )
    }

    private fun queryWithSubIdFallback(
        uri: Uri,
        projection: Array<String>,
        fallbackProjection: Array<String>,
        selection: String?,
        selectionArgs: Array<String>?,
        sortOrder: String?
    ): Cursor? {
        return runCatching {
            contentResolver.query(uri, projection, selection, selectionArgs, sortOrder)
        }.getOrElse {
            supportsSubIdColumn = false
            runCatching {
                contentResolver.query(uri, fallbackProjection, selection, selectionArgs, sortOrder)
            }.getOrNull()
        }
    }

    private fun syntheticThreadId(address: String): Long {
        val key = PhoneNumberNormalizer.matchingKey(address).ifBlank { address }
        return -(kotlin.math.abs(key.hashCode().toLong()) + 1L)
    }

    private fun conversationScanProjection(): Array<String> =
        if (supportsSubIdColumn) CONVERSATION_SCAN_PROJECTION_WITH_SUB else CONVERSATION_SCAN_PROJECTION_BASE

    private fun messageListProjection(): Array<String> =
        if (supportsSubIdColumn) MESSAGE_LIST_PROJECTION_WITH_SUB else MESSAGE_LIST_PROJECTION_BASE

    private data class CursorIndices(
        val id: Int,
        val threadId: Int,
        val address: Int,
        val body: Int,
        val date: Int,
        val read: Int,
        val type: Int,
        val status: Int,
        val errorCode: Int,
        val subId: Int
    ) {
        companion object {
            fun from(cursor: Cursor) = CursorIndices(
                id = cursor.getColumnIndex(Telephony.Sms._ID),
                threadId = cursor.getColumnIndex(Telephony.Sms.THREAD_ID),
                address = cursor.getColumnIndex(Telephony.Sms.ADDRESS),
                body = cursor.getColumnIndex(Telephony.Sms.BODY),
                date = cursor.getColumnIndex(Telephony.Sms.DATE),
                read = cursor.getColumnIndex(Telephony.Sms.READ),
                type = cursor.getColumnIndex(Telephony.Sms.TYPE),
                status = cursor.getColumnIndex(Telephony.Sms.STATUS),
                errorCode = cursor.getColumnIndex(Telephony.Sms.ERROR_CODE),
                subId = cursor.getColumnIndex("sub_id")
            )
        }
    }

    private fun Cursor.toSmsMessage(indices: CursorIndices): SmsMessage {
        val id = if (indices.id >= 0 && !isNull(indices.id)) getLong(indices.id) else -1L
        val threadId = if (indices.threadId >= 0 && !isNull(indices.threadId)) getLong(indices.threadId) else -1L
        val address = if (indices.address >= 0 && !isNull(indices.address)) getString(indices.address) ?: "" else ""
        val body = if (indices.body >= 0 && !isNull(indices.body)) getString(indices.body) ?: "" else ""
        val date = if (indices.date >= 0 && !isNull(indices.date)) getLong(indices.date) else 0L
        val isRead = if (indices.read >= 0 && !isNull(indices.read)) getInt(indices.read) == 1 else true
        val typeCode = if (indices.type >= 0 && !isNull(indices.type)) getInt(indices.type) else Telephony.Sms.MESSAGE_TYPE_INBOX
        val statusCode = if (indices.status >= 0 && !isNull(indices.status)) getInt(indices.status) else Telephony.Sms.STATUS_NONE
        val errorCode = if (indices.errorCode >= 0 && !isNull(indices.errorCode)) getInt(indices.errorCode) else 0
        val subId = if (indices.subId >= 0 && !isNull(indices.subId)) getInt(indices.subId) else -1

        val boxType = MessageBoxType.fromProviderCode(typeCode)
        val isIncoming = boxType == MessageBoxType.INBOX
        val deliveryStatus = when {
            boxType == MessageBoxType.FAILED -> DeliveryStatus.FAILED
            boxType == MessageBoxType.OUTBOX || boxType == MessageBoxType.QUEUED -> DeliveryStatus.SENDING
            statusCode == Telephony.Sms.STATUS_COMPLETE -> DeliveryStatus.DELIVERED
            statusCode == Telephony.Sms.STATUS_FAILED -> DeliveryStatus.FAILED
            boxType == MessageBoxType.SENT -> DeliveryStatus.SENT
            else -> DeliveryStatus.NONE
        }

        return SmsMessage(
            id = id,
            threadId = threadId,
            address = address,
            normalizedAddress = PhoneNumberNormalizer.normalize(address),
            body = body,
            timestamp = date,
            isIncoming = isIncoming,
            isRead = isRead,
            boxType = boxType,
            deliveryStatus = deliveryStatus,
            subscriptionId = subId,
            errorCode = errorCode,
            detectedOtp = if (isIncoming) OtpDetector.extractOtp(body) else null
        )
    }

    private class MutableConversationAcc(
        val threadId: Long,
        var address: String,
        var normalizedAddress: String,
        var latestBody: String,
        var latestTimestamp: Long,
        var unreadCount: Int,
        var messageCount: Int,
        var latestIsIncoming: Boolean,
        var lastSubscriptionId: Int,
        var detectedOtp: String?
    ) {
        fun toSummary() = RawConversationSummary(
            threadId = threadId,
            address = address,
            normalizedAddress = normalizedAddress,
            latestBody = latestBody,
            latestTimestamp = latestTimestamp,
            unreadCount = unreadCount,
            messageCount = messageCount,
            latestIsIncoming = latestIsIncoming,
            lastSubscriptionId = lastSubscriptionId,
            detectedOtp = detectedOtp
        )
    }

    companion object {
        private val CONVERSATION_SCAN_PROJECTION_BASE = arrayOf(
            Telephony.Sms.THREAD_ID,
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.DATE,
            Telephony.Sms.READ,
            Telephony.Sms.TYPE
        )

        private val CONVERSATION_SCAN_PROJECTION_WITH_SUB = CONVERSATION_SCAN_PROJECTION_BASE + "sub_id"

        private val MESSAGE_LIST_PROJECTION_BASE = arrayOf(
            Telephony.Sms._ID,
            Telephony.Sms.THREAD_ID,
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.DATE,
            Telephony.Sms.READ,
            Telephony.Sms.TYPE,
            Telephony.Sms.STATUS,
            Telephony.Sms.ERROR_CODE
        )

        private val MESSAGE_LIST_PROJECTION_WITH_SUB = MESSAGE_LIST_PROJECTION_BASE + "sub_id"
    }
}
