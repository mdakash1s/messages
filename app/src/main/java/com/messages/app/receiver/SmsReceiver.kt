package com.messages.app.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Telephony
import android.telephony.SubscriptionManager
import com.messages.app.core.common.OtpDetector
import com.messages.app.core.common.PhoneNumberNormalizer
import com.messages.app.core.common.SpamDetector
import com.messages.app.core.permissions.PermissionAndRoleHelper
import com.messages.app.di.MessagesServiceLocator
import com.messages.app.domain.model.BlockedNumber
import com.messages.app.domain.model.SpamRule
import com.messages.app.service.SmsNotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Handles SMS_DELIVER (when Messages is the Default SMS App) and
 * SMS_RECEIVED (observer refresh when another app is default).
 * Never logs OTP codes or message contents.
 */
class SmsReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val isDeliver = action == Telephony.Sms.Intents.SMS_DELIVER_ACTION
        val isReceived = action == Telephony.Sms.Intents.SMS_RECEIVED_ACTION
        if (!isDeliver && !isReceived) return

        val isDefault = PermissionAndRoleHelper.isDefaultSmsApp(context)
        val container = MessagesServiceLocator.getContainer(context)

        // If we are the Default SMS App, ignore SMS_RECEIVED to avoid double-inserting/notifying
        if (isReceived && isDefault) {
            return
        }

        val pdus = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        if (pdus.isEmpty()) return

        val subscriptionId = intent.extras?.let { extras ->
            val sub = extras.getInt("subscription", -1)
            when {
                sub > 0 -> sub
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O ->
                    extras.getInt(SubscriptionManager.EXTRA_SUBSCRIPTION_INDEX, -1)
                else -> -1
            }
        } ?: -1

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                // Reassemble multipart SMS parts per sender
                val groupedBodies = LinkedHashMap<String, StringBuilder>()
                val timestamps = LinkedHashMap<String, Long>()
                for (msg in pdus) {
                    val sender = msg.displayOriginatingAddress ?: msg.originatingAddress ?: continue
                    val sb = groupedBodies.getOrPut(sender) { StringBuilder() }
                    sb.append(msg.displayMessageBody ?: msg.messageBody.orEmpty())
                    timestamps.putIfAbsent(sender, msg.timestampMillis)
                }

                val prefs = container.settingsRepository.preferences.first()
                val blocked = container.database.blockedNumberDao().getAll().map {
                    BlockedNumber(it.normalizedNumber, it.displayNumber, it.reason, it.blockedAt)
                }
                val rules = container.database.spamRuleDao().getEnabledRules().map {
                    SpamRule(it.id, it.pattern, it.isRegex, it.matchSender, it.matchBody, it.isEnabled, it.createdAt)
                }

                for ((sender, bodyBuilder) in groupedBodies) {
                    val body = bodyBuilder.toString()
                    val timestamp = timestamps[sender] ?: System.currentTimeMillis()
                    val spamResult = SpamDetector.evaluate(
                        sender = sender,
                        body = body,
                        blockedNumbers = blocked,
                        customRules = rules,
                        heuristicsEnabled = prefs.spamFilterEnabled
                    )

                    var smsId = -1L
                    var threadId = -1L

                    if (isDeliver && isDefault) {
                        val insertedId = container.systemSmsDataSource.insertIncomingSms(
                            address = sender,
                            body = body,
                            timestamp = timestamp,
                            subscriptionId = subscriptionId,
                            isRead = spamResult.isSpam
                        )
                        if (insertedId != null) {
                            smsId = insertedId
                        }
                        threadId = container.systemSmsDataSource.getOrCreateThreadId(sender)
                        if (spamResult.isSpam) {
                            container.smsRepository.setSpam(threadId, sender, true)
                        }
                    } else {
                        // Non-default fallback: refresh observers so inbox updates
                        container.systemSmsDataSource.notifyLocalSmsChange()
                        threadId = container.systemSmsDataSource.getOrCreateThreadId(sender)
                    }

                    // Do not show notifications for blocked/spam senders
                    val senderBlocked = blocked.any {
                        PhoneNumberNormalizer.areSameAddress(it.normalizedNumber, sender)
                    }
                    if (isDeliver && !spamResult.isSpam && !senderBlocked && prefs.notificationsEnabled) {
                        val contact = container.contactsDataSource.lookupContactByAddress(sender)
                        val otp = if (prefs.otpAutoHighlightEnabled) OtpDetector.extractOtp(body) else null
                        SmsNotificationHelper.showIncomingSmsNotification(
                            context = context,
                            threadId = threadId,
                            smsId = smsId,
                            senderDisplay = contact?.displayName ?: sender,
                            senderAddress = sender,
                            body = body,
                            timestamp = timestamp,
                            detectedOtp = otp,
                            privacy = prefs.notificationPrivacy
                        )
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
