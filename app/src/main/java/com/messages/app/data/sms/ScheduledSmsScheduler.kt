package com.messages.app.data.sms

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.messages.app.core.permissions.PermissionAndRoleHelper
import com.messages.app.domain.model.ScheduledSms
import com.messages.app.receiver.ScheduledSmsReceiver

class ScheduledSmsScheduler(private val context: Context) {

    private val alarmManager: AlarmManager?
        get() = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager

    fun schedule(item: ScheduledSms) {
        val manager = alarmManager ?: return
        val triggerAt = item.scheduledAtMillis.coerceAtLeast(System.currentTimeMillis() + 1_000L)
        val pendingIntent = buildPendingIntent(item.id)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !PermissionAndRoleHelper.canScheduleExactAlarms(context)) {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
        } else {
            runCatching {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
            }.onFailure {
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
            }
        }
    }

    fun cancel(scheduledSmsId: Long) {
        alarmManager?.cancel(buildPendingIntent(scheduledSmsId))
    }

    fun rescheduleAll(items: List<ScheduledSms>) {
        items.forEach { schedule(it) }
    }

    private fun buildPendingIntent(scheduledSmsId: Long): PendingIntent {
        val intent = Intent(context, ScheduledSmsReceiver::class.java).apply {
            action = ScheduledSmsReceiver.ACTION_SEND_SCHEDULED_SMS
            putExtra(ScheduledSmsReceiver.EXTRA_SCHEDULED_ID, scheduledSmsId)
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getBroadcast(
            context,
            (scheduledSmsId and 0x7FFFFFFF).toInt() + 10_000,
            intent,
            flags
        )
    }
}
