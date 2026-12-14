package com.messages.app.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.messages.app.domain.model.AccentPalette
import com.messages.app.domain.model.NotificationPrivacy
import com.messages.app.domain.model.ThemeMode
import com.messages.app.domain.model.UserPreferences
import com.messages.app.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.messagesDataStore: DataStore<Preferences> by preferencesDataStore(name = "messages_settings")

class UserPreferencesRepository(private val context: Context) : SettingsRepository {

    private object Keys {
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val ACCENT_PALETTE = stringPreferencesKey("accent_palette")
        val DEFAULT_SIM_SUB_ID = intPreferencesKey("default_sim_sub_id")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val NOTIFICATION_PRIVACY = stringPreferencesKey("notification_privacy")
        val DELIVERY_REPORTS = booleanPreferencesKey("delivery_reports")
        val SPAM_FILTER_ENABLED = booleanPreferencesKey("spam_filter_enabled")
        val OTP_AUTO_HIGHLIGHT = booleanPreferencesKey("otp_auto_highlight")
    }

    override val preferences: Flow<UserPreferences> = context.messagesDataStore.data.map { prefs ->
        UserPreferences(
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            themeMode = prefs[Keys.THEME_MODE]?.let { name ->
                runCatching { ThemeMode.valueOf(name) }.getOrNull()
            } ?: ThemeMode.SYSTEM,
            dynamicColorEnabled = prefs[Keys.DYNAMIC_COLOR] ?: true,
            accentPalette = prefs[Keys.ACCENT_PALETTE]?.let { name ->
                runCatching { AccentPalette.valueOf(name) }.getOrNull()
            } ?: AccentPalette.COBALT_BLUE,
            defaultSimSubscriptionId = prefs[Keys.DEFAULT_SIM_SUB_ID] ?: -1,
            notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
            notificationPrivacy = prefs[Keys.NOTIFICATION_PRIVACY]?.let { name ->
                runCatching { NotificationPrivacy.valueOf(name) }.getOrNull()
            } ?: NotificationPrivacy.FULL,
            deliveryReportsEnabled = prefs[Keys.DELIVERY_REPORTS] ?: true,
            spamFilterEnabled = prefs[Keys.SPAM_FILTER_ENABLED] ?: true,
            otpAutoHighlightEnabled = prefs[Keys.OTP_AUTO_HIGHLIGHT] ?: true
        )
    }

    override suspend fun setOnboardingCompleted(completed: Boolean) {
        context.messagesDataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    override suspend fun setThemeMode(mode: ThemeMode) {
        context.messagesDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    override suspend fun setDynamicColorEnabled(enabled: Boolean) {
        context.messagesDataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    override suspend fun setAccentPalette(palette: AccentPalette) {
        context.messagesDataStore.edit { it[Keys.ACCENT_PALETTE] = palette.name }
    }

    override suspend fun setDefaultSimSubscriptionId(subscriptionId: Int) {
        context.messagesDataStore.edit { it[Keys.DEFAULT_SIM_SUB_ID] = subscriptionId }
    }

    override suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.messagesDataStore.edit { it[Keys.NOTIFICATIONS_ENABLED] = enabled }
    }

    override suspend fun setNotificationPrivacy(privacy: NotificationPrivacy) {
        context.messagesDataStore.edit { it[Keys.NOTIFICATION_PRIVACY] = privacy.name }
    }

    override suspend fun setDeliveryReportsEnabled(enabled: Boolean) {
        context.messagesDataStore.edit { it[Keys.DELIVERY_REPORTS] = enabled }
    }

    override suspend fun setSpamFilterEnabled(enabled: Boolean) {
        context.messagesDataStore.edit { it[Keys.SPAM_FILTER_ENABLED] = enabled }
    }

    override suspend fun setOtpAutoHighlightEnabled(enabled: Boolean) {
        context.messagesDataStore.edit { it[Keys.OTP_AUTO_HIGHLIGHT] = enabled }
    }
}
