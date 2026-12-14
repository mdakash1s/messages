package com.messages.app.presentation.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.messages.app.di.AppContainer
import com.messages.app.domain.model.ContactInfo
import com.messages.app.domain.model.Conversation
import com.messages.app.domain.model.SmsMessage
import com.messages.app.domain.repository.ContactsRepository
import com.messages.app.domain.repository.SmsRepository
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

data class SearchUiState(
    val query: String = "",
    val isSearching: Boolean = false,
    val conversations: List<Conversation> = emptyList(),
    val messages: List<SmsMessage> = emptyList(),
    val contacts: List<ContactInfo> = emptyList()
)

@OptIn(FlowPreview::class)
class SearchViewModel(
    private val smsRepository: SmsRepository,
    private val contactsRepository: ContactsRepository
) : ViewModel() {

    private val _query = MutableStateFlow("")
    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            _query
                .debounce(180)
                .distinctUntilChanged()
                .collect { q ->
                    val trimmed = q.trim()
                    if (trimmed.isEmpty()) {
                        _uiState.value = SearchUiState(query = q)
                        return@collect
                    }
                    _uiState.value = _uiState.value.copy(query = q, isSearching = true)
                    val (convs, msgs) = smsRepository.searchConversationsAndMessages(trimmed)
                    val contacts = contactsRepository.searchContacts(trimmed)
                    _uiState.value = SearchUiState(
                        query = q,
                        isSearching = false,
                        conversations = convs,
                        messages = msgs,
                        contacts = contacts
                    )
                }
        }
    }

    fun updateQuery(query: String) {
        _query.value = query
        _uiState.value = _uiState.value.copy(query = query)
    }

    suspend fun resolveThreadId(address: String): Long =
        smsRepository.getOrCreateThreadId(address)

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SearchViewModel(
                smsRepository = container.smsRepository,
                contactsRepository = container.contactsRepository
            ) as T
        }
    }
}
