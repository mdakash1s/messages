package com.messages.app.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.messages.app.di.MessagesServiceLocator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) return

        val container = MessagesServiceLocator.getContainer(context)
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val items = container.smsRepository.getPendingScheduledSms()
                container.scheduledSmsScheduler.rescheduleAll(items)
            } finally {
                pending.finish()
            }
        }
    }
}
