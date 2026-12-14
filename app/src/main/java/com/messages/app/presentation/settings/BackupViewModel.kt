package com.messages.app.presentation.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.messages.app.di.AppContainer
import com.messages.app.domain.model.BackupRestoreSummary
import com.messages.app.domain.repository.SmsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class BackupUiState(
    val isProcessing: Boolean = false,
    val lastSummary: BackupRestoreSummary? = null,
    val lastActionWasExport: Boolean = true,
    val errorMessage: String? = null
)

class BackupViewModel(private val smsRepository: SmsRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(BackupUiState())
    val uiState: StateFlow<BackupUiState> = _uiState.asStateFlow()

    fun exportBackup(uri: Uri, passphrase: String?) {
        viewModelScope.launch {
            _uiState.value = BackupUiState(isProcessing = true)
            val result = smsRepository.exportBackup(uri, passphrase)
            _uiState.value = result.fold(
                onSuccess = {
                    BackupUiState(isProcessing = false, lastSummary = it, lastActionWasExport = true)
                },
                onFailure = {
                    BackupUiState(isProcessing = false, errorMessage = it.message ?: "Export failed")
                }
            )
        }
    }

    fun importBackup(uri: Uri, passphrase: String?) {
        viewModelScope.launch {
            _uiState.value = BackupUiState(isProcessing = true)
            val result = smsRepository.importBackup(uri, passphrase)
            _uiState.value = result.fold(
                onSuccess = {
                    BackupUiState(isProcessing = false, lastSummary = it, lastActionWasExport = false)
                },
                onFailure = {
                    BackupUiState(isProcessing = false, errorMessage = it.message ?: "Restore failed")
                }
            )
        }
    }

    fun clearMessage() {
        _uiState.value = _uiState.value.copy(errorMessage = null)
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return BackupViewModel(container.smsRepository) as T
        }
    }
}
