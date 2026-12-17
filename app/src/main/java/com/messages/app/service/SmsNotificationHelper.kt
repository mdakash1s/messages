package com.messages.app.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.messages.app.core.permissions.PermissionAndRoleHelper
import com.messages.app.domain.model.NotificationPrivacy
import com.messages.app.receiver.NotificationActionReceiver

object SmsNotificationHelper {

    const val CHANNEL_MESSAGES = "messages_incoming"
    const val CHANNEL_SCHEDULED = "messages_scheduled"
    private const val GROUP_MESSAGES = "com.messages.app.SMS_GROUP"
    private const val SUMMARY_NOTIFICATION_ID = 99_001

    const val EXTRA_OPEN_THREAD_ID = "extra_open_thread_id"
    const val EXTRA_OPEN_ADDRESS = "extra_open_address"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        runCatching {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            val messagesChannel = NotificationChannel(
                CHANNEL_MESSAGES,
                context.getString(R.string.notification_channel_messages_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.notification_channel_messages_desc)
                enableLights(true)
                enableVibration(true)
            }

            val scheduledChannel = NotificationChannel(
                CHANNEL_SCHEDULED,
                context.getString(R.string.notification_channel_scheduled_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.notification_channel_scheduled_desc)
            }

            manager.createNotificationChannels(listOf(messagesChannel, scheduledChannel))
        }
    }

    fun showIncomingSmsNotification(
        context: Context,
        threadId: Long,
        smsId: Long,
        senderDisplay: String,
        senderAddress: String,
        body: String,
        timestamp: Long,
        detectedOtp: String?,
        privacy: NotificationPrivacy
    ) {
        if (!PermissionAndRoleHelper.hasNotificationPermission(context)) return
        ensureChannels(context)

        val notificationId = if (threadId > 0) (threadId and 0x7FFF_FFFF).toInt() else senderAddress.hashCode()
        val pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val mutablePendingFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_THREAD_ID, threadId)
            putExtra(EXTRA_OPEN_ADDRESS, senderAddress)
        }
        val openPendingIntent = PendingIntent.getActivity(context, notificationId, openIntent, pendingFlags)

        val titleText = when (privacy) {
            NotificationPrivacy.FULL, NotificationPrivacy.SENDER_ONLY -> senderDisplay.ifBlank { senderAddress }
            NotificationPrivacy.HIDDEN_CONTENT -> "New Message"
        }
        val contentText = when (privacy) {
            NotificationPrivacy.FULL -> body
            NotificationPrivacy.SENDER_ONLY -> "New SMS message"
            NotificationPrivacy.HIDDEN_CONTENT -> "Open Messages to read"
        }

        val builder = NotificationCompat.Builder(context, CHANNEL_MESSAGES)
            .setSmallIcon(android.R.drawable.sym_action_chat)
            .setContentTitle(titleText)
            .setContentText(contentText)
            .setWhen(timestamp)
            .setShowWhen(true)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setGroup(GROUP_MESSAGES)
            .setContentIntent(openPendingIntent)

        if (privacy == NotificationPrivacy.FULL) {
            val senderPerson = Person.Builder().setName(senderDisplay.ifBlank { senderAddress }).build()
            val messagingStyle = NotificationCompat.MessagingStyle(
                Person.Builder().setName("Me").build()
            ).addMessage(body, timestamp, senderPerson)
            builder.setStyle(messagingStyle)
        }

        // Direct reply action
        val remoteInput = RemoteInput.Builder(NotificationActionReceiver.KEY_TEXT_REPLY)
            .setLabel("Reply")
            .build()
        val replyIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_REPLY
            putExtra(NotificationActionReceiver.EXTRA_THREAD_ID, threadId)
            putExtra(NotificationActionReceiver.EXTRA_ADDRESS, senderAddress)
            putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
        }
        val replyPendingIntent = PendingIntent.getBroadcast(
            context,
            notificationId * 10 + 1,
            replyIntent,
            mutablePendingFlags
        )
        builder.addAction(
            NotificationCompat.Action.Builder(
                android.R.drawable.ic_menu_send,
                "Reply",
                replyPendingIntent
            ).addRemoteInput(remoteInput).build()
        )

        // Mark as Read action
        if (threadId > 0) {
            val markReadIntent = Intent(context, NotificationActionReceiver::class.java).apply {
                action = NotificationActionReceiver.ACTION_MARK_READ
                putExtra(NotificationActionReceiver.EXTRA_THREAD_ID, threadId)
                putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
            }
            val markReadPending = PendingIntent.getBroadcast(
                context,
                notificationId * 10 + 2,
                markReadIntent,
                pendingFlags
            )
            builder.addAction(0, "Mark read", markReadPending)
        }

        // Copy OTP quick action
        if (!detectedOtp.isNullOrBlank() && privacy == NotificationPrivacy.FULL) {
            val copyOtpIntent = Intent(context, NotificationActionReceiver::class.java).apply {
                action = NotificationActionReceiver.ACTION_COPY_OTP
                putExtra(NotificationActionReceiver.EXTRA_OTP_CODE, detectedOtp)
                putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
            }
            val copyOtpPending = PendingIntent.getBroadcast(
                context,
                notificationId * 10 + 3,
                copyOtpIntent,
                pendingFlags
            )
            builder.addAction(0, "Copy $detectedOtp", copyOtpPending)
        } else if (smsId > 0 && PermissionAndRoleHelper.isDefaultSmsApp(context)) {
            val deleteIntent = Intent(context, NotificationActionReceiver::class.java).apply {
                action = NotificationActionReceiver.ACTION_DELETE_SMS
                putExtra(NotificationActionReceiver.EXTRA_SMS_ID, smsId)
                putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
            }
            val deletePending = PendingIntent.getBroadcast(
                context,
                notificationId * 10 + 4,
                deleteIntent,
                pendingFlags
            )
            builder.addAction(0, "Delete", deletePending)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val manager = NotificationManagerCompat.from(context)
        try {
            manager.notify(notificationId, builder.build())

            val summary = NotificationCompat.Builder(context, CHANNEL_MESSAGES)
                .setSmallIcon(android.R.drawable.sym_action_chat)
                .setContentTitle("Messages")
                .setContentText("New messages")
                .setGroup(GROUP_MESSAGES)
                .setGroupSummary(true)
                .setAutoCancel(true)
                .build()
            manager.notify(SUMMARY_NOTIFICATION_ID, summary)
        } catch (_: SecurityException) {
        }
    }

    fun showScheduledStatusNotification(
        context: Context,
        scheduledId: Long,
        recipient: String,
        success: Boolean,
        errorMessage: String?
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        ensureChannels(context)
        val notificationId = 70_000 + (scheduledId and 0xFFFF).toInt()
        val builder = NotificationCompat.Builder(context, CHANNEL_SCHEDULED)
            .setSmallIcon(android.R.drawable.sym_action_chat)
            .setContentTitle(
                if (success) "Scheduled SMS sent" else "Scheduled SMS failed"
            )
            .setContentText(
                if (success) "Delivered to $recipient" else (errorMessage ?: "Could not send to $recipient")
            )
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
        try {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
        } catch (_: SecurityException) {
        }
    }

    fun cancelThreadNotification(context: Context, threadId: Long) {
        if (threadId <= 0) return
        val notificationId = (threadId and 0x7FFF_FFFF).toInt()
        NotificationManagerCompat.from(context).cancel(notificationId)
    }
}
