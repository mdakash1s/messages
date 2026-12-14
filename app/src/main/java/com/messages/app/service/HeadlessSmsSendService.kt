package com.messages.app.service

import android.app.Service
import android.content.Intent
import android.os.IBinder
import com.messages.app.di.MessagesServiceLocator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Handles quick-reply SMS intents from the incoming call screen (RESPOND_VIA_MESSAGE).
 * Required for Android Default SMS App compliance.
 */
class HeadlessSmsSendService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "android.intent.action.RESPOND_VIA_MESSAGE") {
            val recipient = intent.data?.schemeSpecificPart?.substringBefore("?")?.trim().orEmpty()
            val message = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
            if (recipient.isNotBlank() && message.isNotBlank()) {
                val container = MessagesServiceLocator.getContainer(applicationContext)
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        container.smsRepository.sendSms(recipient, message)
                    } finally {
                        stopSelf(startId)
                    }
                }
                return START_NOT_STICKY
            }
        }
        stopSelf(startId)
        return START_NOT_STICKY
    }
}
