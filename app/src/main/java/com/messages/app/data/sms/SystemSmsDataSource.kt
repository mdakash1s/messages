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
import kotlinx.coroutines.channels.awaitClose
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

    fun notifyLocalSmsChange() {
        manualRefreshTrigger.tryEmit(Unit)
    }

    fun observeSmsChanges(): Flow<Unit> = callbackFlow {
        trySend(Unit)
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }

            override fun onChange(selfChange: Boolean, uri: Uri?) {
                trySend(Unit)
            }
        }
        runCatching {
            contentResolver.registerContentObserver(Telephony.Sms.CONTENT_URI, true, observer)
        }
        val refreshJob = launch {
            manualRefreshTrigger.collect { trySend(Unit) }
        }
        awaitClose {
            refreshJob.cancel()
            runCatching { contentResolver.unregisterContentObserver(observer) }
        }
    }.flowOn(Dispatchers.IO)

    suspend fun loadRawConversations(limitMessagesScan: Int = 5000): List<RawConversationSummary> =
        withContext(Dispatchers.IO) {
            if (!PermissionAndRoleHelper.hasCoreSmsPermissions(context) &&
                !PermissionAndRoleHelper.isPermissionGranted(context, android.Manifest.permission.READ_SMS)
            ) {
                return@withContext emptyList()
            }

            val summaries = LinkedHashMap<Long, MutableConversationAcc>()

            runCatching {
                contentResolver.query(
                    Telephony.Sms.CONTENT_URI,
                    null,
                    null,
                    null,
                    "${Telephony.Sms.DATE} DESC"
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
                        val threadId = if (colThread >= 0) cursor.getLong(colThread) else -1L
                        if (threadId <= 0L) continue

                        val address = if (colAddress >= 0) cursor.getString(colAddress).orEmpty() else ""
                        val body = if (colBody >= 0) cursor.getString(colBody).orEmpty() else ""
                        val date = if (colDate >= 0) cursor.getLong(colDate) else 0L
                        val isRead = if (colRead >= 0) cursor.getInt(colRead) == 1 else true
                        val type = if (colType >= 0) cursor.getInt(colType) else Telephony.Sms.MESSAGE_TYPE_INBOX
                        val subId = if (colSubId >= 0) cursor.getInt(colSubId) else -1
                        val isIncoming = type == Telephony.Sms.MESSAGE_TYPE_INBOX

                        val acc = summaries[threadId]
                        if (acc == null) {
                            summaries[threadId] = MutableConversationAcc(
                                threadId = threadId,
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
                            if (acc.address.isBlank() && address.isNotBlank()) {
                                acc.address = address
                                acc.normalizedAddress = PhoneNumberNormalizer.normalize(address)
                            }
                        }
                    }
                }
            }
            summaries.values.map { it.toSummary() }
        }

    suspend fun loadMessagesForThread(threadId: Long, addressFallback: String? = null): List<SmsMessage> =
        withContext(Dispatchers.IO) {
            if (!PermissionAndRoleHelper.isPermissionGranted(context, android.Manifest.permission.READ_SMS)) {
                return@withContext emptyList()
            }

            val selection: String?
            val selectionArgs: Array<String>?
            if (threadId > 0L) {
                selection = "${Telephony.Sms.THREAD_ID} = ?"
                selectionArgs = arrayOf(threadId.toString())
            } else if (!addressFallback.isNullOrBlank()) {
                selection = "${Telephony.Sms.ADDRESS} = ?"
                selectionArgs = arrayOf(addressFallback)
            } else {
                return@withContext emptyList()
            }

            val list = mutableListOf<SmsMessage>()
            runCatching {
                contentResolver.query(
                    Telephony.Sms.CONTENT_URI,
                    null,
                    selection,
                    selectionArgs,
                    "${Telephony.Sms.DATE} ASC"
                )?.use { cursor ->
                    while (cursor.moveToNext()) {
                        list.add(cursor.toSmsMessage())
                    }
                }
            }
            list
        }

    suspend fun loadMessageById(messageId: Long): SmsMessage? = withContext(Dispatchers.IO) {
        if (!PermissionAndRoleHelper.isPermissionGranted(context, android.Manifest.permission.READ_SMS)) {
            return@withContext null
        }
        runCatching {
            contentResolver.query(
                ContentUris.withAppendedId(Telephony.Sms.CONTENT_URI, messageId),
                null,
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.toSmsMessage() else null
            }
        }.getOrNull()
    }

    suspend fun searchMessages(query: String, limit: Int = 150): List<SmsMessage> =
        withContext(Dispatchers.IO) {
            val trimmed = query.trim()
            if (trimmed.isEmpty()) return@withContext emptyList()
            if (!PermissionAndRoleHelper.isPermissionGranted(context, android.Manifest.permission.READ_SMS)) {
                return@withContext emptyList()
            }
            val pattern = "%$trimmed%"
            val results = mutableListOf<SmsMessage>()
            runCatching {
                contentResolver.query(
                    Telephony.Sms.CONTENT_URI,
                    null,
                    "${Telephony.Sms.BODY} LIKE ? OR ${Telephony.Sms.ADDRESS} LIKE ?",
                    arrayOf(pattern, pattern),
                    "${Telephony.Sms.DATE} DESC"
                )?.use { cursor ->
                    while (cursor.moveToNext() && results.size < limit) {
                        results.add(cursor.toSmsMessage())
                    }
                }
            }
            results
        }

    suspend fun getAllMessagesForBackup(): List<SmsMessage> = withContext(Dispatchers.IO) {
        if (!PermissionAndRoleHelper.isPermissionGranted(context, android.Manifest.permission.READ_SMS)) {
            return@withContext emptyList()
        }
        val list = mutableListOf<SmsMessage>()
        runCatching {
            contentResolver.query(
                Telephony.Sms.CONTENT_URI,
                null,
                null,
                null,
                "${Telephony.Sms.DATE} ASC"
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    list.add(cursor.toSmsMessage())
                }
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

    private fun Cursor.toSmsMessage(): SmsMessage {
        val id = getLongOrDefault(Telephony.Sms._ID, -1L)
        val threadId = getLongOrDefault(Telephony.Sms.THREAD_ID, -1L)
        val address = getStringOrDefault(Telephony.Sms.ADDRESS, "")
        val body = getStringOrDefault(Telephony.Sms.BODY, "")
        val date = getLongOrDefault(Telephony.Sms.DATE, 0L)
        val isRead = getIntOrDefault(Telephony.Sms.READ, 1) == 1
        val typeCode = getIntOrDefault(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_INBOX)
        val statusCode = getIntOrDefault(Telephony.Sms.STATUS, Telephony.Sms.STATUS_NONE)
        val errorCode = getIntOrDefault(Telephony.Sms.ERROR_CODE, 0)
        val subId = getIntOrDefault("sub_id", -1)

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

    private fun Cursor.getLongOrDefault(column: String, default: Long): Long {
        val idx = getColumnIndex(column)
        return if (idx >= 0 && !isNull(idx)) getLong(idx) else default
    }

    private fun Cursor.getIntOrDefault(column: String, default: Int): Int {
        val idx = getColumnIndex(column)
        return if (idx >= 0 && !isNull(idx)) getInt(idx) else default
    }

    private fun Cursor.getStringOrDefault(column: String, default: String): String {
        val idx = getColumnIndex(column)
        return if (idx >= 0 && !isNull(idx)) getString(idx) ?: default else default
    }

    private class MutableConversationAcc(
        val threadId: Long,
        var address: String,
        var normalizedAddress: String,
        val latestBody: String,
        val latestTimestamp: Long,
        var unreadCount: Int,
        var messageCount: Int,
        val latestIsIncoming: Boolean,
        val lastSubscriptionId: Int,
        val detectedOtp: String?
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
}
