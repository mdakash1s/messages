package com.messages.app.domain.model

enum class MessageBoxType(val providerCode: Int) {
    ALL(0),
    INBOX(1),
    SENT(2),
    DRAFT(3),
    OUTBOX(4),
    FAILED(5),
    QUEUED(6);

    companion object {
        fun fromProviderCode(code: Int): MessageBoxType =
            entries.firstOrNull { it.providerCode == code } ?: INBOX
    }
}

enum class DeliveryStatus {
    NONE,
    SENDING,
    SENT,
    DELIVERED,
    FAILED
}

data class SmsMessage(
    val id: Long,
    val threadId: Long,
    val address: String,
    val normalizedAddress: String,
    val body: String,
    val timestamp: Long,
    val isIncoming: Boolean,
    val isRead: Boolean,
    val boxType: MessageBoxType,
    val deliveryStatus: DeliveryStatus,
    val subscriptionId: Int = -1,
    val errorCode: Int = 0,
    val detectedOtp: String? = null
)

data class Conversation(
    val threadId: Long,
    val address: String,
    val normalizedAddress: String,
    val contactName: String?,
    val contactPhotoUri: String?,
    val snippet: String,
    val timestamp: Long,
    val unreadCount: Int,
    val messageCount: Int,
    val isArchived: Boolean = false,
    val isPinned: Boolean = false,
    val isSpam: Boolean = false,
    val isBlocked: Boolean = false,
    val lastSubscriptionId: Int = -1,
    val detectedOtp: String? = null
) {
    val displayTitle: String
        get() = contactName?.takeIf { it.isNotBlank() } ?: address.ifBlank { "Unknown" }
}

data class ContactInfo(
    val id: Long,
    val displayName: String,
    val phoneNumber: String,
    val normalizedNumber: String,
    val photoUri: String? = null,
    val label: String? = null
)

data class SimInfo(
    val subscriptionId: Int,
    val slotIndex: Int,
    val displayName: String,
    val carrierName: String,
    val number: String?,
    val iccId: String? = null
) {
    val slotLabel: String get() = "SIM ${slotIndex + 1}"
    val fullLabel: String
        get() = buildString {
            append(slotLabel)
            val carrier = carrierName.ifBlank { displayName }
            if (carrier.isNotBlank()) {
                append(" · ")
                append(carrier)
            }
        }
}
