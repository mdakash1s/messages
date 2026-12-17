package com.messages.app.presentation.main

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.messages.app.core.common.AppLockHelper
import com.messages.app.core.permissions.AppPermissionState
import com.messages.app.core.permissions.PermissionAndRoleHelper
import com.messages.app.di.AppContainer
import com.messages.app.domain.model.AccentPalette
import com.messages.app.domain.model.BlockedNumber
import com.messages.app.domain.model.Conversation
import com.messages.app.domain.model.DEFAULT_QUICK_REPLIES
import com.messages.app.domain.model.NotificationPrivacy
import com.messages.app.domain.model.ScheduledSms
import com.messages.app.domain.model.SimInfo
import com.messages.app.domain.model.SpamRule
import com.messages.app.domain.model.ThemeMode
import com.messages.app.domain.model.UserPreferences
import com.messages.app.domain.repository.SettingsRepository
import com.messages.app.domain.repository.SmsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

data class MainUiState(
    val isLoading: Boolean = true,
    val preferences: UserPreferences = UserPreferences(),
    val permissionState: AppPermissionState = AppPermissionState(),
    val activeSims: List<SimInfo> = emptyList(),
    val selectedSimFilterSubId: Int? = null,
    val inboxConversations: List<Conversation> = emptyList(),
    val archivedConversations: List<Conversation> = emptyList(),
    val spamConversations: List<Conversation> = emptyList(),
    val blockedNumbers: List<BlockedNumber> = emptyList(),
    val spamRules: List<SpamRule> = emptyList(),
    val scheduledMessages: List<ScheduledSms> = emptyList(),
    val selectedThreadIds: Set<Long> = emptySet(),
    val bannerDismissedForSession: Boolean = false
)

class MainViewModel(
    application: Application,
    private val smsRepository: SmsRepository,
    private val settingsRepository: SettingsRepository
) : AndroidViewModel(application) {

    private val cachedInitialPrefs = settingsRepository.getCachedPreferences()

    private val _permissionState = MutableStateFlow(PermissionAndRoleHelper.snapshot(application))
    private val _selectedSimFilter = MutableStateFlow<Int?>(null)
    private val _selectedThreadIds = MutableStateFlow<Set<Long>>(emptySet())
    private val _bannerDismissed = MutableStateFlow(false)
    private val _activeSims = MutableStateFlow<List<SimInfo>>(emptyList())

    private val _isPreferencesLoaded = MutableStateFlow(true)
    val isPreferencesLoaded: StateFlow<Boolean> = _isPreferencesLoaded.asStateFlow()

    private val _isAppLocked = MutableStateFlow(cachedInitialPrefs.appLockEnabled)
    val isAppLocked: StateFlow<Boolean> = _isAppLocked.asStateFlow()

    private var lastBackgroundedAtMillis: Long = 0L
    private var unlockedInSession: Boolean = false
    private var systemAuthInProgress: Boolean = false

    val preferences: StateFlow<UserPreferences> = settingsRepository.preferences
        .stateIn(viewModelScope, SharingStarted.Eagerly, cachedInitialPrefs)

    init {
        refreshPermissionsAndSims()
        viewModelScope.launch {
            val initialPrefs = runCatching {
                withTimeoutOrNull(1_500L) {
                    settingsRepository.preferences.first()
                }
            }.getOrNull()
            if (initialPrefs != null && !unlockedInSession) {
                _isAppLocked.value = initialPrefs.appLockEnabled
            }
            _isPreferencesLoaded.value = true
        }
    }

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events: SharedFlow<String> = _events.asSharedFlow()

    val permissionState: StateFlow<AppPermissionState> = _permissionState.asStateFlow()

    val uiState: StateFlow<MainUiState> = combine(
        preferences,
        _permissionState,
        _activeSims,
        _selectedSimFilter,
        smsRepository.observeConversations(),
        smsRepository.observeBlockedNumbers(),
        smsRepository.observeSpamRules(),
        smsRepository.observeScheduledMessages(),
        _selectedThreadIds,
        _bannerDismissed
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val prefs = values[0] as UserPreferences
        val perms = values[1] as AppPermissionState
        @Suppress("UNCHECKED_CAST")
        val sims = values[2] as List<SimInfo>
        val simFilter = values[3] as Int?
        @Suppress("UNCHECKED_CAST")
        val allConversations = values[4] as List<Conversation>
        @Suppress("UNCHECKED_CAST")
        val blocked = values[5] as List<BlockedNumber>
        @Suppress("UNCHECKED_CAST")
        val rules = values[6] as List<SpamRule>
        @Suppress("UNCHECKED_CAST")
        val scheduled = values[7] as List<ScheduledSms>
        @Suppress("UNCHECKED_CAST")
        val selectedIds = values[8] as Set<Long>
        val dismissed = values[9] as Boolean

        val filteredBySim = if (simFilter == null) {
            allConversations
        } else {
            allConversations.filter { it.lastSubscriptionId == simFilter }
        }

        MainUiState(
            isLoading = false,
            preferences = prefs,
            permissionState = perms,
            activeSims = sims,
            selectedSimFilterSubId = simFilter,
            inboxConversations = filteredBySim.filter { !it.isArchived && !it.isSpam },
            archivedConversations = filteredBySim.filter { it.isArchived && !it.isSpam },
            spamConversations = allConversations.filter { it.isSpam },
            blockedNumbers = blocked,
            spamRules = rules,
            scheduledMessages = scheduled,
            selectedThreadIds = selectedIds,
            bannerDismissedForSession = dismissed
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = MainUiState(isLoading = true, preferences = cachedInitialPrefs)
    )

    fun refreshPermissionsAndSims() {
        viewModelScope.launch {
            val prevPerms = _permissionState.value
            val ctx = getApplication<Application>()
            val (perms, sims) = withContext(Dispatchers.IO) {
                PermissionAndRoleHelper.snapshot(ctx) to smsRepository.getActiveSims()
            }
            _permissionState.value = perms
            _activeSims.value = sims
            val shouldRefresh = (!prevPerms.canReadSms && perms.canReadSms) ||
                (!prevPerms.hasReadSms && perms.hasReadSms) ||
                (!prevPerms.isDefaultSmsApp && perms.isDefaultSmsApp) ||
                (!prevPerms.hasCoreSmsPermissions && perms.hasCoreSmsPermissions) ||
                (!prevPerms.hasReadContacts && perms.hasReadContacts) ||
                (perms.canReadSms && uiState.value.inboxConversations.isEmpty())
            if (shouldRefresh) {
                smsRepository.refreshConversations()
            }
        }
    }

    fun dismissDefaultBannerForSession() {
        _bannerDismissed.value = true
    }

    fun setSimFilter(subscriptionId: Int?) {
        _selectedSimFilter.value = subscriptionId
    }

    fun toggleThreadSelection(threadId: Long) {
        val current = _selectedThreadIds.value.toMutableSet()
        if (!current.add(threadId)) current.remove(threadId)
        _selectedThreadIds.value = current
    }

    fun clearThreadSelection() {
        _selectedThreadIds.value = emptySet()
    }

    fun archiveSelected(allConversations: List<Conversation>, archived: Boolean) {
        viewModelScope.launch {
            val selected = allConversations.filter { it.threadId in _selectedThreadIds.value }
            selected.forEach { smsRepository.setArchived(it.threadId, it.address, archived) }
            clearThreadSelection()
            _events.tryEmit(if (archived) "Conversations archived" else "Restored to inbox")
        }
    }

    fun deleteSelectedConversations() {
        viewModelScope.launch {
            val ids = _selectedThreadIds.value
            var anyError: String? = null
            ids.forEach { id ->
                val res = smsRepository.deleteConversation(id)
                if (res.isFailure) anyError = res.exceptionOrNull()?.message
            }
            clearThreadSelection()
            _events.tryEmit(anyError ?: "Deleted ${ids.size} conversation(s)")
        }
    }

    fun archiveConversation(conversation: Conversation, archived: Boolean, emitEvent: Boolean = true) {
        viewModelScope.launch {
            smsRepository.setArchived(conversation.threadId, conversation.address, archived)
            if (emitEvent) {
                _events.tryEmit(if (archived) "Archived conversation" else "Moved to inbox")
            }
        }
    }

    fun pinConversation(conversation: Conversation, pinned: Boolean) {
        viewModelScope.launch {
            smsRepository.setPinned(conversation.threadId, conversation.address, pinned)
        }
    }

    fun markConversationAsRead(threadId: Long) {
        viewModelScope.launch {
            val res = smsRepository.markThreadAsRead(threadId)
            if (res.isFailure) {
                _events.tryEmit(res.exceptionOrNull()?.message ?: "Default SMS role needed")
            }
        }
    }

    fun deleteConversation(threadId: Long) {
        viewModelScope.launch {
            val res = smsRepository.deleteConversation(threadId)
            _events.tryEmit(res.exceptionOrNull()?.message ?: "Conversation deleted")
        }
    }

    fun markSpam(conversation: Conversation, isSpam: Boolean) {
        viewModelScope.launch {
            smsRepository.setSpam(conversation.threadId, conversation.address, isSpam)
            _events.tryEmit(if (isSpam) "Moved to Spam" else "Marked as not spam")
        }
    }

    fun blockNumber(address: String, reason: String? = null) {
        viewModelScope.launch {
            smsRepository.blockNumber(address, reason)
            _events.tryEmit("Blocked $address")
        }
    }

    fun unblockNumber(normalizedNumber: String) {
        viewModelScope.launch {
            smsRepository.unblockNumber(normalizedNumber)
            _events.tryEmit("Number unblocked")
        }
    }

    fun addSpamRule(pattern: String, isRegex: Boolean, matchSender: Boolean, matchBody: Boolean) {
        viewModelScope.launch {
            smsRepository.addSpamRule(pattern, isRegex, matchSender, matchBody)
            _events.tryEmit("Filter rule added")
        }
    }

    fun toggleSpamRule(ruleId: Long, enabled: Boolean) {
        viewModelScope.launch { smsRepository.toggleSpamRule(ruleId, enabled) }
    }

    fun deleteSpamRule(ruleId: Long) {
        viewModelScope.launch { smsRepository.deleteSpamRule(ruleId) }
    }

    fun scheduleSms(item: ScheduledSms) {
        viewModelScope.launch {
            if (item.id > 0) {
                smsRepository.updateScheduledSms(item)
                _events.tryEmit("Scheduled SMS updated")
            } else {
                smsRepository.scheduleSms(item)
                _events.tryEmit("Message scheduled")
            }
        }
    }

    fun cancelScheduledSms(id: Long) {
        viewModelScope.launch {
            smsRepository.cancelScheduledSms(id)
            _events.tryEmit("Scheduled SMS cancelled")
        }
    }

    fun deleteScheduledSms(id: Long) {
        viewModelScope.launch {
            smsRepository.deleteScheduledSms(id)
            _events.tryEmit("Scheduled item removed")
        }
    }

    fun sendScheduledNow(item: ScheduledSms) {
        viewModelScope.launch {
            val res = smsRepository.sendSms(item.recipientAddress, item.body, item.subscriptionId)
            if (res.isSuccess) {
                smsRepository.deleteScheduledSms(item.id)
                _events.tryEmit("Message sent now")
            } else {
                _events.tryEmit(res.exceptionOrNull()?.message ?: "Failed to send message")
            }
        }
    }

    // Settings mutations
    fun completeOnboarding() {
        viewModelScope.launch { settingsRepository.setOnboardingCompleted(true) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsRepository.setThemeMode(mode) }
    }

    fun setDynamicColorEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setDynamicColorEnabled(enabled) }
    }

    fun setAmoledBlackEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setAmoledBlackEnabled(enabled) }
    }

    fun setAccentPalette(palette: AccentPalette) {
        viewModelScope.launch { settingsRepository.setAccentPalette(palette) }
    }

    fun setChatFontScale(scale: Float) {
        viewModelScope.launch { settingsRepository.setChatFontScale(scale) }
    }

    fun setDefaultSimSubscriptionId(subId: Int) {
        viewModelScope.launch { settingsRepository.setDefaultSimSubscriptionId(subId) }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setNotificationsEnabled(enabled) }
    }

    fun setNotificationPrivacy(privacy: NotificationPrivacy) {
        viewModelScope.launch { settingsRepository.setNotificationPrivacy(privacy) }
    }

    fun setDeliveryReportsEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setDeliveryReportsEnabled(enabled) }
    }

    fun setSpamFilterEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setSpamFilterEnabled(enabled) }
    }

    fun setOtpAutoHighlightEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setOtpAutoHighlightEnabled(enabled) }
    }

    fun setAppLockEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setAppLockEnabled(enabled)
            if (!enabled) {
                _isAppLocked.value = false
                systemAuthInProgress = false
                lastBackgroundedAtMillis = 0L
            }
        }
    }

    fun setAppLockTimeoutSeconds(seconds: Int) {
        viewModelScope.launch { settingsRepository.setAppLockTimeoutSeconds(seconds) }
    }

    fun setCustomPin(pin: String) {
        if (pin.length < 4) return
        viewModelScope.launch {
            val (hash, salt) = AppLockHelper.hashPin(pin)
            settingsRepository.setAppPin(hash, salt)
            _events.tryEmit("App PIN saved")
        }
    }

    fun clearCustomPin() {
        viewModelScope.launch {
            settingsRepository.setAppPin(null, null)
            _events.tryEmit("Custom PIN removed")
        }
    }

    fun setSystemAuthInProgress(active: Boolean) {
        systemAuthInProgress = active
    }

    fun unlockApp() {
        _isAppLocked.value = false
        unlockedInSession = true
        systemAuthInProgress = false
        lastBackgroundedAtMillis = 0L
    }

    fun unlockWithPin(pin: String): Boolean {
        val prefs = preferences.value
        val valid = AppLockHelper.verifyPin(pin, prefs.appPinHash, prefs.appPinSalt)
        if (valid) {
            unlockApp()
        }
        return valid
    }

    fun onAppBackgrounded() {
        if (systemAuthInProgress || _isAppLocked.value) return
        if (preferences.value.appLockEnabled) {
            lastBackgroundedAtMillis = System.currentTimeMillis()
        }
    }

    fun onAppForegrounded() {
        if (systemAuthInProgress) return
        val prefs = preferences.value
        if (!prefs.appLockEnabled) {
            _isAppLocked.value = false
            lastBackgroundedAtMillis = 0L
            return
        }
        val bgAt = lastBackgroundedAtMillis
        if (bgAt > 0L) {
            val elapsedMs = System.currentTimeMillis() - bgAt
            val timeoutMs = prefs.appLockTimeoutSeconds * 1000L
            if (elapsedMs >= timeoutMs) {
                _isAppLocked.value = true
            }
            lastBackgroundedAtMillis = 0L
        }
    }

    fun addQuickReplyTemplate(template: String) {
        val trimmed = template.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            val current = preferences.value.quickReplyTemplates
            if (trimmed !in current) {
                settingsRepository.setQuickReplyTemplates(current + trimmed)
            }
        }
    }

    fun removeQuickReplyTemplate(template: String) {
        viewModelScope.launch {
            val updated = preferences.value.quickReplyTemplates.filterNot { it == template }
            settingsRepository.setQuickReplyTemplates(updated)
        }
    }

    fun resetQuickReplyTemplates() {
        viewModelScope.launch {
            settingsRepository.setQuickReplyTemplates(DEFAULT_QUICK_REPLIES)
        }
    }

    class Factory(
        private val application: Application,
        private val container: AppContainer
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(
                application = application,
                smsRepository = container.smsRepository,
                settingsRepository = container.settingsRepository
            ) as T
        }
    }
}
