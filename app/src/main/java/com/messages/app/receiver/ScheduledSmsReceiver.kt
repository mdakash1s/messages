package com.messages.app.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.messages.app.di.MessagesServiceLocator
import com.messages.app.domain.model.ScheduledSmsStatus
import com.messages.app.service.SmsNotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ScheduledSmsReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_SEND_SCHEDULED_SMS = "com.messages.app.ACTION_SEND_SCHEDULED_SMS"
        const val EXTRA_SCHEDULED_ID = "extra_scheduled_id"
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_SEND_SCHEDULED_SMS) return
        val scheduledId = intent.getLongExtra(EXTRA_SCHEDULED_ID, -1L)
        if (scheduledId <= 0L) return

        val container = MessagesServiceLocator.getContainer(context)
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                container.smsRepository.executeScheduledSms(scheduledId)
                val updated = container.database.scheduledSmsDao().getById(scheduledId)
                if (updated != null) {
                    SmsNotificationHelper.showScheduledStatusNotification(
                        context = context,
                        scheduledId = scheduledId,
                        recipient = updated.recipientName?.takeIf { it.isNotBlank() } ?: updated.recipientAddress,
                        success = updated.status == ScheduledSmsStatus.SENT.name,
                        errorMessage = updated.errorMessage
                    )
                }
            } finally {
                pending.finish()
            }
        }
    }
}
