package com.messages.app.presentation.conversation

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.messages.app.core.common.PhoneNumberNormalizer
import com.messages.app.core.common.SmsSegmentCalculator
import com.messages.app.core.common.SmsSegmentInfo
import com.messages.app.core.permissions.PermissionAndRoleHelper
import com.messages.app.di.AppContainer
import com.messages.app.domain.model.BlockedNumber
import com.messages.app.domain.model.ContactInfo
import com.messages.app.domain.model.DEFAULT_QUICK_REPLIES
import com.messages.app.domain.model.ScheduledSms
import com.messages.app.domain.model.SimInfo
import com.messages.app.domain.model.SmsMessage
import com.messages.app.domain.model.UserPreferences
import com.messages.app.domain.repository.ContactsRepository
import com.messages.app.domain.repository.SettingsRepository
import com.messages.app.domain.repository.SmsRepository
import com.messages.app.service.SmsNotificationHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ConversationUiState(
    val threadId: Long = -1L,
    val address: String = "",
    val contact: ContactInfo? = null,
    val messages: List<SmsMessage> = emptyList(),
    val activeSims: List<SimInfo> = emptyList(),
    val selectedSimSubId: Int = -1,
    val draftText: String = "",
    val segmentInfo: SmsSegmentInfo = SmsSegmentCalculator.calculate(""),
    val isSending: Boolean = false,
    val isDefaultSmsApp: Boolean = false,
    val searchQuery: String = "",
    val isSearchActive: Boolean = false,
    val selectedMessageIds: Set<Long> = emptySet(),
    val isBlocked: Boolean = false,
    val chatFontScale: Float = 1.0f,
    val quickReplyTemplates: List<String> = DEFAULT_QUICK_REPLIES
)

class ConversationViewModel(
    application: Application,
    private val initialThreadId: Long,
    private val address: String,
    private val smsRepository: SmsRepository,
    private val contactsRepository: ContactsRepository,
    private val settingsRepository: SettingsRepository
) : AndroidViewModel(application) {

    private val _threadId = MutableStateFlow(initialThreadId)
    private val _contact = MutableStateFlow<ContactInfo?>(null)
    private val _activeSims = MutableStateFlow<List<SimInfo>>(emptyList())
    private val _isDefaultSmsApp = MutableStateFlow(false)
    private val _draftText = MutableStateFlow("")
    private val _selectedSimSubId = MutableStateFlow(-1)
    private val _isSending = MutableStateFlow(false)
    private val _searchQuery = MutableStateFlow("")
    private val _isSearchActive = MutableStateFlow(false)
    private val _selectedMessageIds = MutableStateFlow<Set<Long>>(emptySet())

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events: SharedFlow<String> = _events.asSharedFlow()

    init {
        viewModelScope.launch {
            val (sims, isDefault) = withContext(Dispatchers.IO) {
                smsRepository.getActiveSims() to PermissionAndRoleHelper.isDefaultSmsApp(application)
            }
            _activeSims.value = sims
            _isDefaultSmsApp.value = isDefault

            if (initialThreadId <= 0L && address.isNotBlank()) {
                _threadId.value = smsRepository.getOrCreateThreadId(address)
            }
            _contact.value = contactsRepository.lookupContactByAddress(address)
            val prefs = settingsRepository.preferences.first()
            _selectedSimSubId.value = when {
                prefs.defaultSimSubscriptionId > 0 -> prefs.defaultSimSubscriptionId
                sims.isNotEmpty() -> sims.first().subscriptionId
                else -> -1
            }
            if (_threadId.value > 0L && isDefault) {
                smsRepository.markThreadAsRead(_threadId.value)
                SmsNotificationHelper.cancelThreadNotification(application, _threadId.value)
            }
        }
    }

    val uiState: StateFlow<ConversationUiState> = combine(
        _threadId,
        _contact,
        smsRepository.observeMessages(initialThreadId, address),
        _draftText,
        _selectedSimSubId,
        _isSending,
        _searchQuery,
        _isSearchActive,
        _selectedMessageIds,
        smsRepository.observeBlockedNumbers(),
        _activeSims,
        _isDefaultSmsApp,
        settingsRepository.preferences
    ) { values ->
        val tid = values[0] as Long
        val contactInfo = values[1] as ContactInfo?
        @Suppress("UNCHECKED_CAST")
        val msgs = values[2] as List<SmsMessage>
        val draft = values[3] as String
        val simId = values[4] as Int
        val sending = values[5] as Boolean
        val query = values[6] as String
        val searchActive = values[7] as Boolean
        @Suppress("UNCHECKED_CAST")
        val selectedIds = values[8] as Set<Long>
        @Suppress("UNCHECKED_CAST")
        val blocked = values[9] as List<BlockedNumber>
        @Suppress("UNCHECKED_CAST")
        val sims = values[10] as List<SimInfo>
        val isDefault = values[11] as Boolean
        val prefs = values[12] as UserPreferences

        val isBlocked = blocked.any {
            PhoneNumberNormalizer.areSameAddress(
                it.normalizedNumber,
                address
            )
        }

        ConversationUiState(
            threadId = tid,
            address = address,
            contact = contactInfo,
            messages = msgs,
            activeSims = sims,
            selectedSimSubId = simId,
            draftText = draft,
            segmentInfo = SmsSegmentCalculator.calculate(draft),
            isSending = sending,
            isDefaultSmsApp = isDefault,
            searchQuery = query,
            isSearchActive = searchActive,
            selectedMessageIds = selectedIds,
            isBlocked = isBlocked,
            chatFontScale = prefs.chatFontScale,
            quickReplyTemplates = prefs.quickReplyTemplates
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ConversationUiState(threadId = initialThreadId, address = address)
    )

    fun updateDraft(text: String) {
        _draftText.value = text
    }

    fun appendToDraft(snippet: String, addSpaceIfNeeded: Boolean = false) {
        val current = _draftText.value
        _draftText.value = when {
            current.isEmpty() -> snippet
            addSpaceIfNeeded && !current.last().isWhitespace() -> "$current $snippet"
            else -> "$current$snippet"
        }
    }

    fun addQuickReplyTemplate(template: String) {
        val trimmed = template.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            val current = settingsRepository.preferences.first().quickReplyTemplates
            if (trimmed !in current) {
                settingsRepository.setQuickReplyTemplates(current + trimmed)
            }
        }
    }

    fun removeQuickReplyTemplate(template: String) {
        viewModelScope.launch {
            val current = settingsRepository.preferences.first().quickReplyTemplates
            settingsRepository.setQuickReplyTemplates(current.filterNot { it == template })
        }
    }

    fun selectSim(subscriptionId: Int) {
        _selectedSimSubId.value = subscriptionId
    }

    fun setSearchActive(active: Boolean) {
        _isSearchActive.value = active
        if (!active) _searchQuery.value = ""
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun toggleMessageSelection(messageId: Long) {
        val current = _selectedMessageIds.value.toMutableSet()
        if (!current.add(messageId)) current.remove(messageId)
        _selectedMessageIds.value = current
    }

    fun clearMessageSelection() {
        _selectedMessageIds.value = emptySet()
    }

    fun sendMessage() {
        val body = _draftText.value.trimEnd()
        if (body.isBlank() || _isSending.value) return
        viewModelScope.launch {
            _isSending.value = true
            val result = smsRepository.sendSms(
                address = address,
                body = body,
                subscriptionId = _selectedSimSubId.value
            )
            _isSending.value = false
            if (result.isSuccess) {
                _draftText.value = ""
            } else {
                _events.tryEmit(result.exceptionOrNull()?.message ?: "Failed to send SMS")
            }
        }
    }

    fun scheduleDraftMessage(scheduledAtMillis: Long) {
        val body = _draftText.value.trimEnd()
        if (body.isBlank()) return
        viewModelScope.launch {
            smsRepository.scheduleSms(
                ScheduledSms(
                    recipientAddress = address,
                    recipientName = _contact.value?.displayName,
                    body = body,
                    scheduledAtMillis = scheduledAtMillis,
                    subscriptionId = _selectedSimSubId.value
                )
            )
            _draftText.value = ""
            _events.tryEmit("Scheduled SMS saved")
        }
    }

    fun retryMessage(messageId: Long) {
        viewModelScope.launch {
            val res = smsRepository.retrySendSms(messageId)
            if (res.isFailure) {
                _events.tryEmit(res.exceptionOrNull()?.message ?: "Retry failed")
            }
        }
    }

    fun deleteMessage(messageId: Long) {
        viewModelScope.launch {
            val res = smsRepository.deleteMessage(messageId)
            _events.tryEmit(res.exceptionOrNull()?.message ?: "Message deleted")
        }
    }

    fun deleteSelectedMessages() {
        viewModelScope.launch {
            val ids = _selectedMessageIds.value
            val res = smsRepository.deleteMessages(ids)
            clearMessageSelection()
            _events.tryEmit(res.exceptionOrNull()?.message ?: "Deleted ${ids.size} message(s)")
        }
    }

    fun deleteEntireConversation(onDeleted: () -> Unit) {
        viewModelScope.launch {
            val res = smsRepository.deleteConversation(_threadId.value)
            if (res.isSuccess) {
                _events.tryEmit("Conversation deleted")
                onDeleted()
            } else {
                _events.tryEmit(res.exceptionOrNull()?.message ?: "Default SMS role required to delete")
            }
        }
    }

    fun archiveConversation(onArchived: () -> Unit) {
        viewModelScope.launch {
            smsRepository.setArchived(_threadId.value, address, true)
            _events.tryEmit("Conversation archived")
            onArchived()
        }
    }

    fun reportSpamAndBlock(onDone: () -> Unit) {
        viewModelScope.launch {
            smsRepository.setSpam(_threadId.value, address, true)
            smsRepository.blockNumber(address, "Reported as spam")
            _events.tryEmit("Sender blocked and moved to Spam")
            onDone()
        }
    }

    fun toggleBlock() {
        viewModelScope.launch {
            val blockedNow = uiState.value.isBlocked
            if (blockedNow) {
                smsRepository.unblockNumber(
                    PhoneNumberNormalizer.normalize(address)
                )
                _events.tryEmit("Unblocked $address")
            } else {
                smsRepository.blockNumber(address, "Blocked from conversation")
                _events.tryEmit("Blocked $address")
            }
        }
    }

    class Factory(
        private val application: Application,
        private val threadId: Long,
        private val address: String,
        private val container: AppContainer
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ConversationViewModel(
                application = application,
                initialThreadId = threadId,
                address = address,
                smsRepository = container.smsRepository,
                contactsRepository = container.contactsRepository,
                settingsRepository = container.settingsRepository
            ) as T
        }
    }
}
