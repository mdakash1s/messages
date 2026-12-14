package com.messages.app.presentation.spam

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.messages.app.core.ui.ContactAvatar
import com.messages.app.core.ui.EmptyStateView
import com.messages.app.core.ui.MessagesIcons
import com.messages.app.domain.model.BlockedNumber
import com.messages.app.domain.model.Conversation
import com.messages.app.domain.model.SpamRule

/**
 * Screen 11: Spam and Blocked Conversations
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpamAndBlockedScreen(
    spamConversations: List<Conversation>,
    blockedNumbers: List<BlockedNumber>,
    spamRules: List<SpamRule>,
    onOpenConversation: (Conversation) -> Unit,
    onMarkNotSpam: (Conversation) -> Unit,
    onDeleteConversation: (Long) -> Unit,
    onBlockNumber: (number: String, reason: String?) -> Unit,
    onUnblockNumber: (normalizedNumber: String) -> Unit,
    onAddRule: (pattern: String, isRegex: Boolean, matchSender: Boolean, matchBody: Boolean) -> Unit,
    onToggleRule: (Long, Boolean) -> Unit,
    onDeleteRule: (Long) -> Unit,
    onBack: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var showBlockDialog by remember { mutableStateOf(false) }
    var showAddRuleDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Spam & Blocked") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        },
        floatingActionButton = {
            if (selectedTab == 1 || selectedTab == 2) {
                FloatingActionButton(
                    onClick = {
                        if (selectedTab == 1) showBlockDialog = true else showAddRuleDialog = true
                    },
                    modifier = Modifier.testTag("spam_add_fab")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add")
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            ) {
                Text(
                    text = "Filtering runs locally on your device using your blocked list, custom rules, and pattern heuristics (not carrier-level spam protection).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(12.dp)
                )
            }

            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Spam (${spamConversations.size})") }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Blocked (${blockedNumbers.size})") }
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text("Rules (${spamRules.size})") }
                )
            }

            when (selectedTab) {
                0 -> {
                    if (spamConversations.isEmpty()) {
                        EmptyStateView(
                            title = "No spam conversations",
                            subtitle = "Messages flagged by local filters or reported as spam appear here.",
                            showIllustration = false,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(spamConversations, key = { it.threadId }) { conv ->
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(MaterialTheme.shapes.medium)
                                        .clickable { onOpenConversation(conv) },
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.surfaceContainerLow
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        ContactAvatar(nameOrAddress = conv.displayTitle, size = 40.dp)
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(conv.displayTitle, style = MaterialTheme.typography.titleSmall)
                                            Text(
                                                conv.snippet,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        IconButton(onClick = { onMarkNotSpam(conv) }) {
                                            Icon(MessagesIcons.Restore, contentDescription = "Not spam")
                                        }
                                        IconButton(onClick = { onDeleteConversation(conv.threadId) }) {
                                            Icon(Icons.Rounded.Delete, contentDescription = "Delete")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    if (blockedNumbers.isEmpty()) {
                        EmptyStateView(
                            title = "No blocked numbers",
                            subtitle = "Tap + to block a phone number or sender ID.",
                            showIllustration = false,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(blockedNumbers, key = { it.normalizedNumber }) { blocked ->
                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Icon(
                                            MessagesIcons.Block,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(blocked.displayNumber, style = MaterialTheme.typography.titleSmall)
                                            if (!blocked.reason.isNullOrBlank()) {
                                                Text(
                                                    blocked.reason,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        TextButton(onClick = { onUnblockNumber(blocked.normalizedNumber) }) {
                                            Text("Unblock")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> {
                    if (spamRules.isEmpty()) {
                        EmptyStateView(
                            title = "No custom filter rules",
                            subtitle = "Add keywords or regex rules to filter unwanted senders or text patterns.",
                            showIllustration = false,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(spamRules, key = { it.id }) { rule ->
                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(rule.pattern, style = MaterialTheme.typography.titleSmall)
                                            Text(
                                                buildString {
                                                    append(if (rule.isRegex) "Regex" else "Contains")
                                                    if (rule.matchSender) append(" · Sender")
                                                    if (rule.matchBody) append(" · Body")
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Switch(
                                            checked = rule.isEnabled,
                                            onCheckedChange = { onToggleRule(rule.id, it) }
                                        )
                                        IconButton(onClick = { onDeleteRule(rule.id) }) {
                                            Icon(Icons.Rounded.Delete, contentDescription = "Delete rule")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showBlockDialog) {
        var number by remember { mutableStateOf("") }
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showBlockDialog = false },
            title = { Text("Block phone number") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = number,
                        onValueChange = { number = it },
                        label = { Text("Number or sender ID") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("Reason (optional)") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = number.isNotBlank(),
                    onClick = {
                        showBlockDialog = false
                        onBlockNumber(number.trim(), reason.trim().takeIf { it.isNotBlank() })
                    }
                ) {
                    Text("Block")
                }
            },
            dismissButton = {
                TextButton(onClick = { showBlockDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showAddRuleDialog) {
        var pattern by remember { mutableStateOf("") }
        var isRegex by remember { mutableStateOf(false) }
        var matchSender by remember { mutableStateOf(true) }
        var matchBody by remember { mutableStateOf(true) }

        AlertDialog(
            onDismissRequest = { showAddRuleDialog = false },
            title = { Text("Add local filter rule") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = pattern,
                        onValueChange = { pattern = it },
                        label = { Text("Keyword or regex pattern") },
                        singleLine = true
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = isRegex, onCheckedChange = { isRegex = it })
                        Text("Use regular expression")
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = matchSender, onCheckedChange = { matchSender = it })
                        Text("Match sender address")
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = matchBody, onCheckedChange = { matchBody = it })
                        Text("Match message body")
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = pattern.isNotBlank() && (matchSender || matchBody),
                    onClick = {
                        showAddRuleDialog = false
                        onAddRule(pattern, isRegex, matchSender, matchBody)
                    }
                ) {
                    Text("Save rule")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddRuleDialog = false }) { Text("Cancel") }
            }
        )
    }
}
