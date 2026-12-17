package com.messages.app.data.repository

import android.content.Context
import android.content.SharedPreferences
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.messages.app.domain.model.AccentPalette
import com.messages.app.domain.model.DEFAULT_QUICK_REPLIES
import com.messages.app.domain.model.NotificationPrivacy
import com.messages.app.domain.model.ThemeMode
import com.messages.app.domain.model.UserPreferences
import com.messages.app.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import org.json.JSONArray
import java.io.IOException

private val Context.messagesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "messages_settings",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

class UserPreferencesRepository(private val context: Context) : SettingsRepository {

    private val startupPrefs: SharedPreferences by lazy {
        context.getSharedPreferences("messages_startup_cache", Context.MODE_PRIVATE)
    }

    private object Keys {
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val AMOLED_BLACK = booleanPreferencesKey("amoled_black")
        val ACCENT_PALETTE = stringPreferencesKey("accent_palette")
        val CHAT_FONT_SCALE = floatPreferencesKey("chat_font_scale")
        val DEFAULT_SIM_SUB_ID = intPreferencesKey("default_sim_sub_id")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val NOTIFICATION_PRIVACY = stringPreferencesKey("notification_privacy")
        val DELIVERY_REPORTS = booleanPreferencesKey("delivery_reports")
        val SPAM_FILTER_ENABLED = booleanPreferencesKey("spam_filter_enabled")
        val OTP_AUTO_HIGHLIGHT = booleanPreferencesKey("otp_auto_highlight")
        val APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
        val APP_LOCK_TIMEOUT_SEC = intPreferencesKey("app_lock_timeout_sec")
        val APP_PIN_HASH = stringPreferencesKey("app_pin_hash")
        val APP_PIN_SALT = stringPreferencesKey("app_pin_salt")
        val QUICK_REPLIES_JSON = stringPreferencesKey("quick_replies_json")
    }

    override fun getCachedPreferences(): UserPreferences {
        if (!startupPrefs.contains("initialized")) {
            return UserPreferences()
        }
        return UserPreferences(
            onboardingCompleted = startupPrefs.getBoolean("onboarding_completed", true),
            themeMode = startupPrefs.getString("theme_mode", null)?.let {
                runCatching { ThemeMode.valueOf(it) }.getOrNull()
            } ?: ThemeMode.SYSTEM,
            dynamicColorEnabled = startupPrefs.getBoolean("dynamic_color", true),
            amoledBlackEnabled = startupPrefs.getBoolean("amoled_black", false),
            accentPalette = startupPrefs.getString("accent_palette", null)?.let {
                runCatching { AccentPalette.valueOf(it) }.getOrNull()
            } ?: AccentPalette.COBALT_BLUE,
            chatFontScale = startupPrefs.getFloat("chat_font_scale", 1.0f).coerceIn(0.85f, 1.35f),
            defaultSimSubscriptionId = startupPrefs.getInt("default_sim_sub_id", -1),
            notificationsEnabled = startupPrefs.getBoolean("notifications_enabled", true),
            notificationPrivacy = startupPrefs.getString("notification_privacy", null)?.let {
                runCatching { NotificationPrivacy.valueOf(it) }.getOrNull()
            } ?: NotificationPrivacy.FULL,
            deliveryReportsEnabled = startupPrefs.getBoolean("delivery_reports", true),
            spamFilterEnabled = startupPrefs.getBoolean("spam_filter_enabled", true),
            otpAutoHighlightEnabled = startupPrefs.getBoolean("otp_auto_highlight", true),
            appLockEnabled = startupPrefs.getBoolean("app_lock_enabled", false),
            appLockTimeoutSeconds = startupPrefs.getInt("app_lock_timeout_sec", 0),
            appPinHash = startupPrefs.getString("app_pin_hash", null),
            appPinSalt = startupPrefs.getString("app_pin_salt", null)
        )
    }

    private fun mirrorToStartupCache(prefs: UserPreferences) {
        startupPrefs.edit()
            .putBoolean("initialized", true)
            .putBoolean("onboarding_completed", prefs.onboardingCompleted)
            .putString("theme_mode", prefs.themeMode.name)
            .putBoolean("dynamic_color", prefs.dynamicColorEnabled)
            .putBoolean("amoled_black", prefs.amoledBlackEnabled)
            .putString("accent_palette", prefs.accentPalette.name)
            .putFloat("chat_font_scale", prefs.chatFontScale)
            .putInt("default_sim_sub_id", prefs.defaultSimSubscriptionId)
            .putBoolean("notifications_enabled", prefs.notificationsEnabled)
            .putString("notification_privacy", prefs.notificationPrivacy.name)
            .putBoolean("delivery_reports", prefs.deliveryReportsEnabled)
            .putBoolean("spam_filter_enabled", prefs.spamFilterEnabled)
            .putBoolean("otp_auto_highlight", prefs.otpAutoHighlightEnabled)
            .putBoolean("app_lock_enabled", prefs.appLockEnabled)
            .putInt("app_lock_timeout_sec", prefs.appLockTimeoutSeconds)
            .putString("app_pin_hash", prefs.appPinHash)
            .putString("app_pin_salt", prefs.appPinSalt)
            .apply()
    }

    override val preferences: Flow<UserPreferences> = context.messagesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { prefs ->
            val templatesJson = prefs[Keys.QUICK_REPLIES_JSON]
            val parsedTemplates = if (templatesJson != null) {
                runCatching {
                    val arr = JSONArray(templatesJson)
                    buildList(arr.length()) {
                        for (i in 0 until arr.length()) {
                            val item = arr.optString(i).trim()
                            if (item.isNotEmpty()) add(item)
                        }
                    }
                }.getOrDefault(DEFAULT_QUICK_REPLIES)
            } else {
                DEFAULT_QUICK_REPLIES
            }

            UserPreferences(
                onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: true,
                themeMode = prefs[Keys.THEME_MODE]?.let { name ->
                    runCatching { ThemeMode.valueOf(name) }.getOrNull()
                } ?: ThemeMode.SYSTEM,
                dynamicColorEnabled = prefs[Keys.DYNAMIC_COLOR] ?: true,
                amoledBlackEnabled = prefs[Keys.AMOLED_BLACK] ?: false,
                accentPalette = prefs[Keys.ACCENT_PALETTE]?.let { name ->
                    runCatching { AccentPalette.valueOf(name) }.getOrNull()
                } ?: AccentPalette.COBALT_BLUE,
                chatFontScale = (prefs[Keys.CHAT_FONT_SCALE] ?: 1.0f).coerceIn(0.85f, 1.35f),
                defaultSimSubscriptionId = prefs[Keys.DEFAULT_SIM_SUB_ID] ?: -1,
                notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
                notificationPrivacy = prefs[Keys.NOTIFICATION_PRIVACY]?.let { name ->
                    runCatching { NotificationPrivacy.valueOf(name) }.getOrNull()
                } ?: NotificationPrivacy.FULL,
                deliveryReportsEnabled = prefs[Keys.DELIVERY_REPORTS] ?: true,
                spamFilterEnabled = prefs[Keys.SPAM_FILTER_ENABLED] ?: true,
                otpAutoHighlightEnabled = prefs[Keys.OTP_AUTO_HIGHLIGHT] ?: true,
                appLockEnabled = prefs[Keys.APP_LOCK_ENABLED] ?: false,
                appLockTimeoutSeconds = prefs[Keys.APP_LOCK_TIMEOUT_SEC] ?: 0,
                appPinHash = prefs[Keys.APP_PIN_HASH],
                appPinSalt = prefs[Keys.APP_PIN_SALT],
                quickReplyTemplates = parsedTemplates
            )
        }
        .onEach { mirrorToStartupCache(it) }

    override suspend fun setOnboardingCompleted(completed: Boolean) {
        startupPrefs.edit().putBoolean("initialized", true).putBoolean("onboarding_completed", completed).apply()
        context.messagesDataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    override suspend fun setThemeMode(mode: ThemeMode) {
        startupPrefs.edit().putBoolean("initialized", true).putString("theme_mode", mode.name).apply()
        context.messagesDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    override suspend fun setDynamicColorEnabled(enabled: Boolean) {
        startupPrefs.edit().putBoolean("initialized", true).putBoolean("dynamic_color", enabled).apply()
        context.messagesDataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    override suspend fun setAmoledBlackEnabled(enabled: Boolean) {
        startupPrefs.edit().putBoolean("initialized", true).putBoolean("amoled_black", enabled).apply()
        context.messagesDataStore.edit { it[Keys.AMOLED_BLACK] = enabled }
    }

    override suspend fun setAccentPalette(palette: AccentPalette) {
        startupPrefs.edit().putBoolean("initialized", true).putString("accent_palette", palette.name).apply()
        context.messagesDataStore.edit { it[Keys.ACCENT_PALETTE] = palette.name }
    }

    override suspend fun setChatFontScale(scale: Float) {
        val clamped = scale.coerceIn(0.85f, 1.35f)
        startupPrefs.edit().putBoolean("initialized", true).putFloat("chat_font_scale", clamped).apply()
        context.messagesDataStore.edit { it[Keys.CHAT_FONT_SCALE] = clamped }
    }

    override suspend fun setDefaultSimSubscriptionId(subscriptionId: Int) {
        startupPrefs.edit().putBoolean("initialized", true).putInt("default_sim_sub_id", subscriptionId).apply()
        context.messagesDataStore.edit { it[Keys.DEFAULT_SIM_SUB_ID] = subscriptionId }
    }

    override suspend fun setNotificationsEnabled(enabled: Boolean) {
        startupPrefs.edit().putBoolean("initialized", true).putBoolean("notifications_enabled", enabled).apply()
        context.messagesDataStore.edit { it[Keys.NOTIFICATIONS_ENABLED] = enabled }
    }

    override suspend fun setNotificationPrivacy(privacy: NotificationPrivacy) {
        startupPrefs.edit().putBoolean("initialized", true).putString("notification_privacy", privacy.name).apply()
        context.messagesDataStore.edit { it[Keys.NOTIFICATION_PRIVACY] = privacy.name }
    }

    override suspend fun setDeliveryReportsEnabled(enabled: Boolean) {
        startupPrefs.edit().putBoolean("initialized", true).putBoolean("delivery_reports", enabled).apply()
        context.messagesDataStore.edit { it[Keys.DELIVERY_REPORTS] = enabled }
    }

    override suspend fun setSpamFilterEnabled(enabled: Boolean) {
        startupPrefs.edit().putBoolean("initialized", true).putBoolean("spam_filter_enabled", enabled).apply()
        context.messagesDataStore.edit { it[Keys.SPAM_FILTER_ENABLED] = enabled }
    }

    override suspend fun setOtpAutoHighlightEnabled(enabled: Boolean) {
        startupPrefs.edit().putBoolean("initialized", true).putBoolean("otp_auto_highlight", enabled).apply()
        context.messagesDataStore.edit { it[Keys.OTP_AUTO_HIGHLIGHT] = enabled }
    }

    override suspend fun setAppLockEnabled(enabled: Boolean) {
        startupPrefs.edit().putBoolean("initialized", true).putBoolean("app_lock_enabled", enabled).apply()
        context.messagesDataStore.edit { it[Keys.APP_LOCK_ENABLED] = enabled }
    }

    override suspend fun setAppLockTimeoutSeconds(seconds: Int) {
        startupPrefs.edit().putBoolean("initialized", true).putInt("app_lock_timeout_sec", seconds).apply()
        context.messagesDataStore.edit { it[Keys.APP_LOCK_TIMEOUT_SEC] = seconds }
    }

    override suspend fun setAppPin(hash: String?, salt: String?) {
        startupPrefs.edit()
            .putBoolean("initialized", true)
            .putString("app_pin_hash", hash)
            .putString("app_pin_salt", salt)
            .apply()
        context.messagesDataStore.edit { prefs ->
            if (hash == null || salt == null) {
                prefs.remove(Keys.APP_PIN_HASH)
                prefs.remove(Keys.APP_PIN_SALT)
            } else {
                prefs[Keys.APP_PIN_HASH] = hash
                prefs[Keys.APP_PIN_SALT] = salt
            }
        }
    }

    override suspend fun setQuickReplyTemplates(templates: List<String>) {
        val arr = JSONArray()
        templates.map { it.trim() }.filter { it.isNotEmpty() }.forEach { arr.put(it) }
        context.messagesDataStore.edit { it[Keys.QUICK_REPLIES_JSON] = arr.toString() }
    }
}
