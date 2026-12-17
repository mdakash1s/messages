package com.messages.app.data.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "conversation_states")
data class ConversationStateEntity(
    @PrimaryKey val addressKey: String,
    val threadId: Long,
    val isArchived: Boolean = false,
    val isPinned: Boolean = false,
    val isSpam: Boolean = false,
    val explicitlyMarkedNotSpam: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "blocked_numbers")
data class BlockedNumberEntity(
    @PrimaryKey val normalizedNumber: String,
    val displayNumber: String,
    val reason: String? = null,
    val blockedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "spam_rules")
data class SpamRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val pattern: String,
    val isRegex: Boolean = false,
    val matchSender: Boolean = true,
    val matchBody: Boolean = true,
    val isEnabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "scheduled_sms")
data class ScheduledSmsEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val recipientAddress: String,
    val recipientName: String?,
    val body: String,
    val scheduledAtMillis: Long,
    val subscriptionId: Int = -1,
    val status: String = "PENDING",
    val errorMessage: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "message_status_overlays")
data class MessageStatusOverlayEntity(
    @PrimaryKey val smsId: Long,
    val deliveryStatus: String,
    val subscriptionId: Int = -1,
    val errorCode: Int = 0,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "cached_conversations")
data class CachedConversationEntity(
    @PrimaryKey val threadId: Long,
    val address: String,
    val normalizedAddress: String,
    val contactName: String?,
    val contactPhotoUri: String?,
    val snippet: String,
    val timestamp: Long,
    val unreadCount: Int,
    val messageCount: Int,
    val isArchived: Boolean,
    val isPinned: Boolean,
    val isSpam: Boolean,
    val isBlocked: Boolean,
    val lastSubscriptionId: Int,
    val detectedOtp: String?
)
