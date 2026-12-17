package com.messages.app.presentation.search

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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.messages.app.core.ui.ContactAvatar
import com.messages.app.core.ui.DateTimeFormatter
import com.messages.app.core.ui.EmptyStateView
import com.messages.app.domain.model.Conversation
import com.messages.app.domain.model.SmsMessage
import com.messages.app.presentation.contacts.ContactListRow

/**
 * Screen 9: Search Screen
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    uiState: SearchUiState,
    onQueryChange: (String) -> Unit,
    onOpenConversation: (threadId: Long, address: String) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    OutlinedTextField(
                        value = uiState.query,
                        onValueChange = onQueryChange,
                        placeholder = { Text("Search messages, numbers, contacts") },
                        singleLine = true,
                        shape = RoundedCornerShape(24.dp),
                        trailingIcon = {
                            if (uiState.query.isNotEmpty()) {
                                IconButton(onClick = { onQueryChange("") }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("global_search_input")
                    )
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (uiState.isSearching) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            if (uiState.query.isBlank()) {
                EmptyStateView(
                    title = "Search Messages",
                    subtitle = "Find conversations, message contents, phone numbers, or saved contacts.",
                    showIllustration = false,
                    modifier = Modifier.fillMaxSize()
                )
            } else if (!uiState.isSearching &&
                uiState.conversations.isEmpty() &&
                uiState.messages.isEmpty() &&
                uiState.contacts.isEmpty()
            ) {
                EmptyStateView(
                    title = "No results for \"${uiState.query}\"",
                    subtitle = "Try a different keyword or phone number.",
                    showIllustration = false,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (uiState.conversations.isNotEmpty()) {
                        item(key = "header_convs") {
                            SectionHeader("Conversations (${uiState.conversations.size})")
                        }
                        itemsIndexed(
                            items = uiState.conversations,
                            key = { index, it -> "conv_${it.threadId}_$index" }
                        ) { _, conv ->
                            SearchConversationRow(conv) {
                                onOpenConversation(conv.threadId, conv.address)
                            }
                        }
                    }

                    if (uiState.messages.isNotEmpty()) {
                        item(key = "header_msgs") {
                            Spacer(modifier = Modifier.height(8.dp))
                            SectionHeader("Messages (${uiState.messages.size})")
                        }
                        itemsIndexed(
                            items = uiState.messages,
                            key = { index, it -> "msg_${it.id}_$index" }
                        ) { _, msg ->
                            SearchMessageRow(
                                message = msg,
                                formattedTime = DateTimeFormatter.formatConversationTime(context, msg.timestamp),
                                onClick = { onOpenConversation(msg.threadId, msg.address) }
                            )
                        }
                    }

                    if (uiState.contacts.isNotEmpty()) {
                        item(key = "header_contacts") {
                            Spacer(modifier = Modifier.height(8.dp))
                            SectionHeader("Contacts (${uiState.contacts.size})")
                        }
                        itemsIndexed(
                            items = uiState.contacts,
                            key = { index, it -> "c_${it.id}_${it.normalizedNumber}_$index" }
                        ) { _, contact ->
                            ContactListRow(contact = contact) {
                                onOpenConversation(-1L, contact.phoneNumber)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(vertical = 4.dp)
    )
}

@Composable
private fun SearchConversationRow(
    conversation: Conversation,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ContactAvatar(
                nameOrAddress = conversation.displayTitle,
                photoUri = conversation.contactPhotoUri,
                size = 40.dp
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(conversation.displayTitle, style = MaterialTheme.typography.titleSmall)
                Text(
                    text = conversation.snippet,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SearchMessageRow(
    message: SmsMessage,
    formattedTime: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(message.address.ifBlank { "Unknown" }, style = MaterialTheme.typography.titleSmall)
                Text(
                    text = formattedTime,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = message.body,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
