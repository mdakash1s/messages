package com.messages.app.presentation.contacts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.messages.app.core.common.PhoneNumberNormalizer
import com.messages.app.di.AppContainer
import com.messages.app.domain.model.ContactInfo
import com.messages.app.domain.repository.ContactsRepository
import com.messages.app.domain.repository.SmsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class ContactsUiState(
    val query: String = "",
    val contacts: List<ContactInfo> = emptyList(),
    val directNumberCandidate: String? = null
)

class ContactsViewModel(
    private val contactsRepository: ContactsRepository,
    private val smsRepository: SmsRepository
) : ViewModel() {

    private val _query = MutableStateFlow("")

    val uiState: StateFlow<ContactsUiState> = combine(
        _query,
        contactsRepository.observeContacts()
    ) { query, allContacts ->
        val trimmed = query.trim()
        val filtered = if (trimmed.isEmpty()) {
            allContacts
        } else {
            val key = PhoneNumberNormalizer.matchingKey(trimmed)
            allContacts.filter { contact ->
                contact.displayName.contains(trimmed, ignoreCase = true) ||
                    contact.phoneNumber.contains(trimmed, ignoreCase = true) ||
                    (key.isNotEmpty() && PhoneNumberNormalizer.matchingKey(contact.phoneNumber).contains(key))
            }
        }
        val directCandidate = if (PhoneNumberNormalizer.isValidDialableRecipient(trimmed)) trimmed else null
        ContactsUiState(
            query = query,
            contacts = filtered,
            directNumberCandidate = directCandidate
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ContactsUiState()
    )

    fun updateQuery(value: String) {
        _query.value = value
    }

    suspend fun resolveThreadId(address: String): Long =
        smsRepository.getOrCreateThreadId(address)

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ContactsViewModel(
                contactsRepository = container.contactsRepository,
                smsRepository = container.smsRepository
            ) as T
        }
    }
}
