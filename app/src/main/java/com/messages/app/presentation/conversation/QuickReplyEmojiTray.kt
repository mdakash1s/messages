package com.messages.app.presentation.conversation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.unit.sp
import com.messages.app.core.ui.MessagesIcons

private data class EmojiCategory(
    val label: String,
    val emojis: List<String>
)

private val EMOJI_CATEGORIES = listOf(
    EmojiCategory(
        label = "Smileys",
        emojis = listOf(
            "\uD83D\uDE00", "\uD83D\uDE04", "\uD83D\uDE01", "\uD83D\uDE02",
            "\uD83E\uDD23", "\uD83D\uDE0A", "\uD83D\uDE07", "\uD83E\uDD70",
            "\uD83D\uDE0D", "\uD83E\uDD29", "\uD83D\uDE18", "\uD83D\uDE0B",
            "\uD83D\uDE0E", "\uD83E\uDD14", "\uD83D\uDE05", "\uD83D\uDE2D",
            "\uD83D\uDE22", "\uD83D\uDE21", "\uD83E\uDD7A", "\uD83D\uDE34"
        )
    ),
    EmojiCategory(
        label = "Gestures",
        emojis = listOf(
            "\uD83D\uDC4D", "\uD83D\uDC4E", "\uD83D\uDC4C", "\u270C\uFE0F",
            "\uD83E\uDD1E", "\uD83D\uDC4F", "\uD83D\uDE4C", "\uD83D\uDE4F",
            "\uD83E\uDD1D", "\uD83D\uDC4B", "\uD83D\uDCAA", "\u2764\uFE0F\u200D\uD83E\uDE79"
        )
    ),
    EmojiCategory(
        label = "Hearts",
        emojis = listOf(
            "\u2764\uFE0F", "\uD83E\uDDE1", "\uD83D\uDC9B", "\uD83D\uDC9A",
            "\uD83D\uDC99", "\uD83D\uDC9C", "\uD83D\uDDA4", "\uD83E\uDD0D",
            "\uD83D\uDC96", "\uD83D\uDC95", "\u2728", "\uD83C\uDF89"
        )
    ),
    EmojiCategory(
        label = "Daily",
        emojis = listOf(
            "\u2615", "\uD83C\uDF7D\uFE0F", "\uD83C\uDF82", "\uD83D\uDCDE",
            "\uD83D\uDCCD", "\u23F0", "\uD83D\uDE97", "\u2708\uFE0F",
            "\uD83C\uDFE0", "\uD83D\uDCBC", "\uD83D\uDD25", "\u2705"
        )
    )
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuickReplyEmojiTray(
    templates: List<String>,
    initialTab: Int = 0,
    onInsertQuickReply: (String) -> Unit,
    onInsertEmoji: (String) -> Unit,
    onAddTemplate: (String) -> Unit,
    onRemoveTemplate: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab) }
    var selectedEmojiCategory by remember { mutableIntStateOf(0) }
    var showAddDialog by remember { mutableStateOf(false) }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
            .fillMaxWidth()
            .testTag("quick_reply_emoji_tray")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Quick Replies", maxLines = 1) },
                    icon = { Icon(MessagesIcons.Bolt, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.testTag("tray_tab_quick_replies")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Emojis", maxLines = 1) },
                    icon = { Icon(MessagesIcons.Mood, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.testTag("tray_tab_emojis")
                )
            }

            if (selectedTab == 0) {
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 100.dp, max = 188.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    templates.forEachIndexed { index, template ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                            modifier = Modifier.heightIn(min = 38.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(start = 12.dp, end = 6.dp)
                            ) {
                                Text(
                                    text = template,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .clickable { onInsertQuickReply(template) }
                                        .padding(vertical = 8.dp)
                                        .testTag("quick_reply_chip_$index")
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { onRemoveTemplate(template) }
                                        .testTag("remove_quick_reply_$index"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Remove template",
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                    AssistChip(
                        onClick = { showAddDialog = true },
                        label = { Text("Add") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        modifier = Modifier.testTag("add_quick_reply_button")
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 140.dp, max = 204.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        EMOJI_CATEGORIES.forEachIndexed { idx, cat ->
                            FilterChip(
                                selected = selectedEmojiCategory == idx,
                                onClick = { selectedEmojiCategory = idx },
                                label = { Text(cat.label) }
                            )
                        }
                    }

                    val emojis = EMOJI_CATEGORIES[selectedEmojiCategory].emojis
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        emojis.forEach { emoji ->
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onInsertEmoji(emoji) }
                                    .testTag("emoji_button_$emoji"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(text = emoji, fontSize = 24.sp)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var newTemplate by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Add quick reply") },
            text = {
                OutlinedTextField(
                    value = newTemplate,
                    onValueChange = { if (it.length <= 120) newTemplate = it },
                    label = { Text("Reply text") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_quick_reply_input")
                )
            },
            confirmButton = {
                TextButton(
                    enabled = newTemplate.isNotBlank(),
                    onClick = {
                        onAddTemplate(newTemplate.trim())
                        showAddDialog = false
                    },
                    modifier = Modifier.testTag("save_quick_reply_button")
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
