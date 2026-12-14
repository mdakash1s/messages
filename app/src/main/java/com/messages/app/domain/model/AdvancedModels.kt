package com.messages.app.domain.model

enum class ScheduledSmsStatus {
    PENDING,
    SENT,
    FAILED,
    CANCELLED
}

data class ScheduledSms(
    val id: Long = 0,
    val recipientAddress: String,
    val recipientName: String?,
    val body: String,
    val scheduledAtMillis: Long,
    val subscriptionId: Int = -1,
    val status: ScheduledSmsStatus = ScheduledSmsStatus.PENDING,
    val errorMessage: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

data class BlockedNumber(
    val normalizedNumber: String,
    val displayNumber: String,
    val reason: String? = null,
    val blockedAt: Long = System.currentTimeMillis()
)

data class SpamRule(
    val id: Long = 0,
    val pattern: String,
    val isRegex: Boolean = false,
    val matchSender: Boolean = true,
    val matchBody: Boolean = true,
    val isEnabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

data class SpamAssessment(
    val isSpam: Boolean,
    val confidence: Float,
    val reasons: List<String>
)

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

enum class AccentPalette(val label: String) {
    COBALT_BLUE("Cobalt Blue"),
    EMERALD_MINT("Emerald Mint"),
    AMBER_SUN("Amber Dusk"),
    CRIMSON_ROSE("Crimson Coral"),
    VIOLET_DUSK("Violet Pulse")
}

enum class NotificationPrivacy(val label: String, val description: String) {
    FULL("Show sender and message", "Displays sender name and message preview"),
    SENDER_ONLY("Show sender only", "Hides message body on lock screen and alerts"),
    HIDDEN_CONTENT("Hide sender and content", "Shows only that a new message arrived")
}

data class UserPreferences(
    val onboardingCompleted: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColorEnabled: Boolean = true,
    val accentPalette: AccentPalette = AccentPalette.COBALT_BLUE,
    val defaultSimSubscriptionId: Int = -1,
    val notificationsEnabled: Boolean = true,
    val notificationPrivacy: NotificationPrivacy = NotificationPrivacy.FULL,
    val deliveryReportsEnabled: Boolean = true,
    val spamFilterEnabled: Boolean = true,
    val otpAutoHighlightEnabled: Boolean = true
)

data class BackupRestoreSummary(
    val conversationsCount: Int,
    val messagesCount: Int,
    val blockedCount: Int,
    val rulesCount: Int,
    val scheduledCount: Int,
    val encrypted: Boolean
)

sealed interface Resource<out T> {
    data object Loading : Resource<Nothing>
    data class Success<T>(val data: T) : Resource<T>
    data class Error(val message: String, val throwable: Throwable? = null) : Resource<Nothing>
}
