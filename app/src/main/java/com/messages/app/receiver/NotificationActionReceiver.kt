package com.messages.app.receiver

import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PersistableBundle
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import com.messages.app.di.MessagesServiceLocator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class NotificationActionReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_REPLY = "com.messages.app.NOTIF_ACTION_REPLY"
        const val ACTION_MARK_READ = "com.messages.app.NOTIF_ACTION_MARK_READ"
        const val ACTION_DELETE_SMS = "com.messages.app.NOTIF_ACTION_DELETE_SMS"
        const val ACTION_COPY_OTP = "com.messages.app.NOTIF_ACTION_COPY_OTP"

        const val KEY_TEXT_REPLY = "key_text_reply"
        const val EXTRA_THREAD_ID = "extra_thread_id"
        const val EXTRA_ADDRESS = "extra_address"
        const val EXTRA_SMS_ID = "extra_sms_id"
        const val EXTRA_OTP_CODE = "extra_otp_code"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val notifId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, -1)
        val threadId = intent.getLongExtra(EXTRA_THREAD_ID, -1L)
        val address = intent.getStringExtra(EXTRA_ADDRESS).orEmpty()
        val smsId = intent.getLongExtra(EXTRA_SMS_ID, -1L)

        if (action == ACTION_COPY_OTP) {
            val otp = intent.getStringExtra(EXTRA_OTP_CODE)
            if (!otp.isNullOrBlank()) {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                val clip = ClipData.newPlainText("Verification Code", otp).apply {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        description.extras = PersistableBundle().apply {
                            putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
                        }
                    }
                }
                clipboard?.setPrimaryClip(clip)
            }
            if (notifId > 0) NotificationManagerCompat.from(context).cancel(notifId)
            return
        }

        val container = MessagesServiceLocator.getContainer(context)
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (action) {
                    ACTION_REPLY -> {
                        val replyText = RemoteInput.getResultsFromIntent(intent)
                            ?.getCharSequence(KEY_TEXT_REPLY)
                            ?.toString()
                            ?.trim()
                        if (!replyText.isNullOrEmpty() && address.isNotBlank()) {
                            container.smsRepository.sendSms(address, replyText)
                            if (threadId > 0) {
                                container.smsRepository.markThreadAsRead(threadId)
                            }
                        }
                    }

                    ACTION_MARK_READ -> {
                        if (threadId > 0) {
                            container.smsRepository.markThreadAsRead(threadId)
                        }
                    }

                    ACTION_DELETE_SMS -> {
                        if (smsId > 0) {
                            container.smsRepository.deleteMessage(smsId)
                        }
                    }
                }
                if (notifId > 0) {
                    NotificationManagerCompat.from(context).cancel(notifId)
                }
            } finally {
                pending.finish()
            }
        }
    }
}
