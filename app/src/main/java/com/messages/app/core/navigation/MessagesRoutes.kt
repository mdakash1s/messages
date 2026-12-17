package com.messages.app.core.navigation

import android.net.Uri

object MessagesRoutes {
    const val SPLASH = "splash"
    const val ONBOARDING = "onboarding"
    const val DEFAULT_SMS_ROLE = "default_sms_role"

    // Core Screens
    const val INBOX = "inbox"
    const val ARCHIVED = "archived"
    const val SCHEDULED = "scheduled"
    const val SETTINGS = "settings"

    // Secondary Screens
    const val CONVERSATION = "conversation/{threadId}?address={address}"
    const val NEW_MESSAGE = "new_message"
    const val CONTACT_PICKER = "contact_picker"
    const val SEARCH = "search"
    const val SPAM_BLOCKED = "spam_blocked"
    const val MESSAGE_DETAILS = "message_details/{messageId}"

    // Settings Sub-screens
    const val SETTINGS_THEME = "settings_theme"
    const val SETTINGS_NOTIFICATIONS = "settings_notifications"
    const val SETTINGS_SIM = "settings_sim"
    const val SETTINGS_BACKUP = "settings_backup"
    const val SETTINGS_ABOUT = "settings_about"

    fun conversation(threadId: Long, address: String): String {
        val safeAddress = address.trim().ifBlank { "unknown" }
        return "conversation/$threadId?address=${Uri.encode(safeAddress)}"
    }

    fun messageDetails(messageId: Long): String =
        "message_details/$messageId"
}
