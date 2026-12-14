package com.messages.app.presentation.contacts

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.messages.app.core.ui.ContactAvatar
import com.messages.app.core.ui.EmptyStateView
import com.messages.app.core.ui.MessagesIcons
import com.messages.app.domain.model.ContactInfo

/**
 * Screen 7: New Message Screen
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewMessageScreen(
    uiState: ContactsUiState,
    hasContactsPermission: Boolean,
    onQueryChange: (String) -> Unit,
    onOpenContactPicker: () -> Unit,
    onSelectRecipient: (address: String) -> Unit,
    onRequestContactsPermission: () -> Unit,
    onBack: () -> Unit
) {
    var requestedContactsOnce by remember { mutableStateOf(false) }
    LaunchedEffect(hasContactsPermission) {
        if (!hasContactsPermission && !requestedContactsOnce) {
            requestedContactsOnce = true
            onRequestContactsPermission()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("New conversation") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = onOpenContactPicker,
                        modifier = Modifier.testTag("open_contact_picker_button")
                    ) {
                        Icon(MessagesIcons.Contacts, contentDescription = "Browse contacts")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
        ) {
            OutlinedTextField(
                value = uiState.query,
                onValueChange = onQueryChange,
                label = { Text("To") },
                placeholder = { Text("Type a name or phone number") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Text,
                    imeAction = ImeAction.Go
                ),
                keyboardActions = KeyboardActions(
                    onGo = {
                        uiState.directNumberCandidate?.let(onSelectRecipient)
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("new_message_recipient_input")
            )

            Spacer(modifier = Modifier.height(10.dp))

            if (uiState.directNumberCandidate != null) {
                Surface(
                    onClick = { onSelectRecipient(uiState.directNumberCandidate) },
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                        .testTag("new_message_send_to_number")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = MessagesIcons.Dialpad,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Column {
                            Text(
                                text = "Send to ${uiState.directNumberCandidate}",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "Start SMS conversation with this number",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                            )
                        }
                    }
                }
            }

            if (!hasContactsPermission && uiState.contacts.isEmpty()) {
                EmptyStateView(
                    title = "No contacts loaded",
                    subtitle = "Type any phone number above or load your device contacts.",
                    showIllustration = false,
                    actionLabel = "Load contacts",
                    onAction = onRequestContactsPermission
                )
            } else if (uiState.contacts.isEmpty()) {
                EmptyStateView(
                    title = "No matching contacts",
                    subtitle = "Enter a valid phone number above to message an unknown sender.",
                    showIllustration = false
                )
            } else {
                Text(
                    text = "Contacts",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(vertical = 6.dp)
                )
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(uiState.contacts, key = { "${it.id}_${it.normalizedNumber}" }) { contact ->
                        ContactListRow(
                            contact = contact,
                            onClick = { onSelectRecipient(contact.phoneNumber) }
                        )
                    }
                }
            }
        }
    }
}

/**
 * Screen 8: Contact Picker Screen
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactPickerScreen(
    uiState: ContactsUiState,
    onQueryChange: (String) -> Unit,
    onContactPicked: (ContactInfo) -> Unit,
    onUnknownNumberPicked: (String) -> Unit,
    onBack: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Pick a Contact") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
        ) {
            OutlinedTextField(
                value = uiState.query,
                onValueChange = onQueryChange,
                placeholder = { Text("Search name or phone number") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("contact_picker_search")
            )
            Spacer(modifier = Modifier.height(10.dp))

            if (uiState.directNumberCandidate != null) {
                Surface(
                    onClick = { onUnknownNumberPicked(uiState.directNumberCandidate) },
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(MessagesIcons.PersonAdd, contentDescription = null)
                        Text(
                            text = "Use \"${uiState.directNumberCandidate}\"",
                            style = MaterialTheme.typography.titleSmall
                        )
                    }
                }
            }

            if (uiState.contacts.isEmpty()) {
                EmptyStateView(
                    title = "No contacts found",
                    subtitle = "Try typing a phone number directly above.",
                    showIllustration = false
                )
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(uiState.contacts, key = { "${it.id}_${it.normalizedNumber}" }) { contact ->
                        ContactListRow(
                            contact = contact,
                            onClick = { onContactPicked(contact) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ContactListRow(
    contact: ContactInfo,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ContactAvatar(
            nameOrAddress = contact.displayName,
            photoUri = contact.photoUri,
            size = 42.dp
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(contact.displayName, style = MaterialTheme.typography.titleSmall)
            Text(
                text = buildString {
                    append(contact.phoneNumber)
                    if (!contact.label.isNullOrBlank()) {
                        append(" · ")
                        append(contact.label)
                    }
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
