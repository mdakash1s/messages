package com.messages.app.presentation.conversation

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.messages.app.core.common.SmsSegmentCalculator
import com.messages.app.core.ui.ContactAvatar
import com.messages.app.core.ui.DateTimeFormatter
import com.messages.app.core.ui.EmptyStateView
import com.messages.app.core.ui.MessageBodyText
import com.messages.app.core.ui.MessagesIcons
import com.messages.app.core.ui.MonoFontFamily
import com.messages.app.core.ui.OtpQuickCopyPill
import com.messages.app.core.ui.copyToClipboard
import com.messages.app.domain.model.DeliveryStatus
import com.messages.app.domain.model.SimInfo
import com.messages.app.domain.model.SmsMessage
import com.messages.app.presentation.scheduled.ScheduleDateTimeDialog
import kotlinx.coroutines.launch

private data class MessageUiItem(
    val message: SmsMessage,
    val dateHeader: String?
)

private val IncomingBubbleShape = RoundedCornerShape(
    topStart = 6.dp,
    topEnd = 20.dp,
    bottomEnd = 20.dp,
    bottomStart = 20.dp
)
private val OutgoingBubbleShape = RoundedCornerShape(
    topStart = 20.dp,
    topEnd = 6.dp,
    bottomEnd = 20.dp,
    bottomStart = 20.dp
)
private val DateSeparatorShape = RoundedCornerShape(12.dp)

/**
 * Screen 6: Conversation Screen
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConversationScreen(
    uiState: ConversationUiState,
    onBack: () -> Unit,
    onDraftChange: (String) -> Unit,
    onSend: () -> Unit,
    onScheduleDraft: (Long) -> Unit,
    onSelectSim: (Int) -> Unit,
    onRetryMessage: (Long) -> Unit,
    onDeleteMessage: (Long) -> Unit,
    onDeleteSelectedMessages: () -> Unit,
    onDeleteConversation: () -> Unit,
    onArchiveConversation: () -> Unit,
    onReportSpamAndBlock: () -> Unit,
    onToggleBlock: () -> Unit,
    onToggleSearch: (Boolean) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onToggleSelectMessage: (Long) -> Unit,
    onClearMessageSelection: () -> Unit,
    onOpenMessageDetails: (Long) -> Unit,
    onShowToast: (String) -> Unit,
    onAppendDraft: (String, Boolean) -> Unit = { snippet, addSpace ->
        val next = when {
            uiState.draftText.isEmpty() -> snippet
            addSpace && !uiState.draftText.last().isWhitespace() -> "${uiState.draftText} $snippet"
            else -> "${uiState.draftText}$snippet"
        }
        onDraftChange(next)
    },
    onAddQuickReply: (String) -> Unit = {},
    onRemoveQuickReply: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    var menuExpanded by remember { mutableStateOf(false) }
    var simMenuExpanded by remember { mutableStateOf(false) }
    var showScheduleDialog by remember { mutableStateOf(false) }
    var showDeleteThreadDialog by remember { mutableStateOf(false) }
    var showQuickTray by remember { mutableStateOf(false) }
    var quickTrayTab by remember { mutableIntStateOf(0) }
    var didInitialScroll by remember(uiState.threadId, uiState.address) { mutableStateOf(false) }
    var prevMessageCount by remember(uiState.threadId, uiState.address) { mutableStateOf(0) }

    val messageUiItems = remember(uiState.messages, uiState.isSearchActive, uiState.searchQuery) {
        val filtered = if (uiState.isSearchActive && uiState.searchQuery.isNotBlank()) {
            uiState.messages.filter {
                it.body.contains(uiState.searchQuery, ignoreCase = true)
            }
        } else {
            uiState.messages
        }
        var lastDateLabel: String? = null
        filtered.map { msg ->
            val dateLabel = DateTimeFormatter.formatDateSeparator(msg.timestamp)
            val header = if (dateLabel != lastDateLabel) {
                lastDateLabel = dateLabel
                dateLabel
            } else {
                null
            }
            MessageUiItem(message = msg, dateHeader = header)
        }
    }

    val showScrollToBottom by remember {
        derivedStateOf {
            val total = messageUiItems.size
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 4 && lastVisible < total - 2
        }
    }

    LaunchedEffect(messageUiItems.size, uiState.isSearchActive) {
        val count = messageUiItems.size
        if (count > 0 && !uiState.isSearchActive) {
            if (!didInitialScroll) {
                listState.scrollToItem(count - 1)
                didInitialScroll = true
            } else if (count > prevMessageCount) {
                val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                val lastMsg = messageUiItems.last().message
                if (lastVisible >= prevMessageCount - 3 || !lastMsg.isIncoming) {
                    listState.animateScrollToItem(count - 1)
                }
            }
        }
        prevMessageCount = count
    }

    val selectedMessages = remember(uiState.messages, uiState.selectedMessageIds) {
        uiState.messages.filter { it.id in uiState.selectedMessageIds }
    }
    val isMultiSelect = uiState.selectedMessageIds.isNotEmpty()

    Scaffold(
        topBar = {
            if (isMultiSelect) {
                TopAppBar(
                    title = { Text("${selectedMessages.size} selected") },
                    navigationIcon = {
                        IconButton(onClick = onClearMessageSelection) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear selection")
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = {
                                val combinedText = selectedMessages.joinToString("\n\n") { it.body }
                                copyToClipboard(context, "Messages", combinedText)
                                onShowToast("Copied to clipboard")
                                onClearMessageSelection()
                            }
                        ) {
                            Icon(MessagesIcons.ContentCopy, contentDescription = "Copy text")
                        }
                        IconButton(
                            onClick = {
                                val combinedText = selectedMessages.joinToString("\n\n") { it.body }
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, combinedText)
                                }
                                context.startActivity(Intent.createChooser(shareIntent, "Share message"))
                                onClearMessageSelection()
                            }
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = "Share")
                        }
                        if (selectedMessages.size == 1) {
                            IconButton(
                                onClick = {
                                    val id = selectedMessages.first().id
                                    onClearMessageSelection()
                                    onOpenMessageDetails(id)
                                }
                            ) {
                                Icon(Icons.Rounded.Info, contentDescription = "Message details")
                            }
                        }
                        IconButton(onClick = onDeleteSelectedMessages) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete selected")
                        }
                    }
                )
            } else {
                TopAppBar(
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("conversation_back_button")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                    },
                    title = {
                        if (uiState.isSearchActive) {
                            OutlinedTextField(
                                value = uiState.searchQuery,
                                onValueChange = onSearchQueryChange,
                                placeholder = { Text("Search in chat") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                ContactAvatar(
                                    nameOrAddress = uiState.contact?.displayName ?: uiState.address,
                                    photoUri = uiState.contact?.photoUri,
                                    size = 38.dp
                                )
                                Column {
                                    Text(
                                        text = uiState.contact?.displayName ?: uiState.address.ifBlank { "Unknown" },
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (uiState.contact != null && uiState.address.isNotBlank()) {
                                        Text(
                                            text = uiState.address,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    },
                    actions = {
                        if (uiState.isSearchActive) {
                            IconButton(onClick = { onToggleSearch(false) }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Close search")
                            }
                        } else {
                            IconButton(
                                onClick = {
                                    runCatching {
                                        val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${uiState.address}"))
                                        context.startActivity(dialIntent)
                                    }
                                }
                            ) {
                                Icon(Icons.Rounded.Call, contentDescription = "Call contact")
                            }
                            IconButton(onClick = { onToggleSearch(true) }) {
                                Icon(Icons.Rounded.Search, contentDescription = "Search conversation")
                            }
                            Box {
                                IconButton(onClick = { menuExpanded = true }) {
                                    Icon(Icons.Rounded.MoreVert, contentDescription = "More actions")
                                }
                                DropdownMenu(
                                    expanded = menuExpanded,
                                    onDismissRequest = { menuExpanded = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Archive") },
                                        leadingIcon = { Icon(MessagesIcons.Archive, contentDescription = null) },
                                        onClick = {
                                            menuExpanded = false
                                            onArchiveConversation()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(if (uiState.isBlocked) "Unblock sender" else "Block sender") },
                                        leadingIcon = { Icon(MessagesIcons.Block, contentDescription = null) },
                                        onClick = {
                                            menuExpanded = false
                                            onToggleBlock()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Report spam & block") },
                                        onClick = {
                                            menuExpanded = false
                                            onReportSpamAndBlock()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Delete conversation") },
                                        leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null) },
                                        onClick = {
                                            menuExpanded = false
                                            showDeleteThreadDialog = true
                                        }
                                    )
                                }
                            }
                        }
                    }
                )
            }
        },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .navigationBarsPadding()
                    .imePadding()
            ) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                if (uiState.isBlocked) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                "Sender is blocked",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            TextButton(onClick = onToggleBlock) {
                                Text("Unblock")
                            }
                        }
                    }
                }

                // Composer Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (uiState.activeSims.size > 1) {
                        val activeSim = uiState.activeSims.firstOrNull {
                            it.subscriptionId == uiState.selectedSimSubId
                        } ?: uiState.activeSims.first()

                        Box {
                            Surface(
                                onClick = { simMenuExpanded = true },
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("composer_sim_selector")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = MessagesIcons.SimCard,
                                        contentDescription = "Select SIM",
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                    Text(
                                        text = "${activeSim.slotIndex + 1}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                            DropdownMenu(
                                expanded = simMenuExpanded,
                                onDismissRequest = { simMenuExpanded = false }
                            ) {
                                uiState.activeSims.forEach { sim ->
                                    DropdownMenuItem(
                                        text = { Text(sim.fullLabel) },
                                        leadingIcon = { Icon(MessagesIcons.SimCard, contentDescription = null) },
                                        onClick = {
                                            simMenuExpanded = false
                                            onSelectSim(sim.subscriptionId)
                                        }
                                    )
                                }
                            }
                        }
                    }

                    IconButton(
                        onClick = {
                            if (showQuickTray && quickTrayTab == 0) {
                                showQuickTray = false
                            } else {
                                quickTrayTab = 0
                                showQuickTray = true
                            }
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("composer_quick_replies_button")
                    ) {
                        Icon(
                            imageVector = MessagesIcons.Bolt,
                            contentDescription = "Quick replies",
                            tint = if (showQuickTray && quickTrayTab == 0) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }

                    IconButton(
                        onClick = {
                            if (showQuickTray && quickTrayTab == 1) {
                                showQuickTray = false
                            } else {
                                quickTrayTab = 1
                                showQuickTray = true
                            }
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("composer_emoji_button")
                    ) {
                        Icon(
                            imageVector = MessagesIcons.Mood,
                            contentDescription = "Emojis",
                            tint = if (showQuickTray && quickTrayTab == 1) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }

                    OutlinedTextField(
                        value = uiState.draftText,
                        onValueChange = onDraftChange,
                        placeholder = { Text("Text message") },
                        maxLines = 5,
                        shape = RoundedCornerShape(24.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            focusedBorderColor = Color.Transparent,
                            unfocusedBorderColor = Color.Transparent
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("message_composer_input")
                    )

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        if (uiState.draftText.isNotBlank()) {
                            IconButton(
                                onClick = { showScheduleDialog = true },
                                modifier = Modifier
                                    .size(32.dp)
                                    .testTag("composer_schedule_button")
                            ) {
                                Icon(
                                    imageVector = MessagesIcons.Schedule,
                                    contentDescription = "Schedule SMS",
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        Surface(
                            onClick = {
                                showQuickTray = false
                                onSend()
                            },
                            enabled = uiState.draftText.isNotBlank() && !uiState.isSending,
                            shape = CircleShape,
                            color = if (uiState.draftText.isNotBlank()) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("send_sms_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = "Send SMS",
                                    tint = if (uiState.draftText.isNotBlank()) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }
                    }
                }

                // Multipart / Unicode counter when typing longer messages
                if (uiState.segmentInfo.segmentCount > 1 || uiState.segmentInfo.remainingInCurrentSegment <= 30) {
                    Text(
                        text = "${uiState.segmentInfo.remainingInCurrentSegment} / ${uiState.segmentInfo.segmentCount} SMS" +
                            if (uiState.segmentInfo.isUnicode) " (Unicode)" else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 20.dp, bottom = 6.dp)
                    )
                }

                AnimatedVisibility(visible = showQuickTray) {
                    QuickReplyEmojiTray(
                        templates = uiState.quickReplyTemplates,
                        initialTab = quickTrayTab,
                        onInsertQuickReply = { template ->
                            onAppendDraft(template, true)
                        },
                        onInsertEmoji = { emoji ->
                            onAppendDraft(emoji, false)
                        },
                        onAddTemplate = onAddQuickReply,
                        onRemoveTemplate = onRemoveQuickReply
                    )
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (messageUiItems.isEmpty()) {
                EmptyStateView(
                    title = if (uiState.isSearchActive) "No matching messages" else "Say hello",
                    subtitle = if (uiState.isSearchActive) {
                        "Try another keyword in this conversation."
                    } else {
                        "Messages sent here use your SIM card directly."
                    },
                    showIllustration = false,
                    modifier = Modifier.align(Alignment.Center)
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    itemsIndexed(
                        items = messageUiItems,
                        key = { index, item ->
                            if (item.message.id > 0L) "${item.message.id}_$index" else "neg_${index}_${item.message.timestamp}"
                        },
                        contentType = { _, _ -> "message_bubble" }
                    ) { _, item ->
                        val message = item.message
                        Column(modifier = Modifier.animateItem()) {
                            if (item.dateHeader != null) {
                                DateSeparatorChip(item.dateHeader)
                            }

                            MessageBubbleItem(
                                message = message,
                                sims = uiState.activeSims,
                                isSelected = message.id in uiState.selectedMessageIds,
                                chatFontScale = uiState.chatFontScale,
                                onClick = {
                                    if (isMultiSelect) {
                                        onToggleSelectMessage(message.id)
                                    } else if (message.deliveryStatus == DeliveryStatus.FAILED) {
                                        onRetryMessage(message.id)
                                    }
                                },
                                onLongClick = { onToggleSelectMessage(message.id) },
                                onCopyOtp = { otp ->
                                    copyToClipboard(context, "OTP Code", otp, isSensitive = true)
                                    onShowToast("Copied OTP $otp")
                                },
                                onShowMessage = onShowToast,
                                onRetry = { onRetryMessage(message.id) },
                                onOpenDetails = { onOpenMessageDetails(message.id) }
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = showScrollToBottom,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
            ) {
                SmallFloatingActionButton(
                    onClick = {
                        scope.launch {
                            if (messageUiItems.isNotEmpty()) {
                                listState.animateScrollToItem(messageUiItems.lastIndex)
                            }
                        }
                    },
                    modifier = Modifier.testTag("scroll_to_latest_fab")
                ) {
                    Icon(MessagesIcons.ArrowDownward, contentDescription = "Scroll to latest")
                }
            }
        }
    }

    if (showScheduleDialog) {
        ScheduleDateTimeDialog(
            initialMillis = System.currentTimeMillis() + 15 * 60_000L,
            onDismiss = { showScheduleDialog = false },
            onConfirm = { targetMillis ->
                showScheduleDialog = false
                onScheduleDraft(targetMillis)
            }
        )
    }

    if (showDeleteThreadDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteThreadDialog = false },
            title = { Text("Delete conversation?") },
            text = { Text("All messages in this thread will be removed from your device.") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteThreadDialog = false
                    onDeleteConversation()
                }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteThreadDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun DateSeparatorChip(label: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = DateSeparatorShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageBubbleItem(
    message: SmsMessage,
    sims: List<SimInfo>,
    isSelected: Boolean,
    chatFontScale: Float,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onCopyOtp: (String) -> Unit,
    onShowMessage: (String) -> Unit,
    onRetry: () -> Unit,
    onOpenDetails: () -> Unit
) {
    val context = LocalContext.current
    val isIncoming = message.isIncoming
    val simSlot = remember(message.subscriptionId, sims) {
        if (sims.size > 1 && message.subscriptionId > 0) {
            sims.firstOrNull { it.subscriptionId == message.subscriptionId }?.slotLabel
        } else null
    }
    val formattedTime = remember(message.timestamp) {
        DateTimeFormatter.formatMessageTime(context, message.timestamp)
    }

    val bubbleColor = when {
        isSelected -> MaterialTheme.colorScheme.tertiaryContainer
        isIncoming -> MaterialTheme.colorScheme.surfaceContainerHigh
        message.deliveryStatus == DeliveryStatus.FAILED -> MaterialTheme.colorScheme.errorContainer
        else -> MaterialTheme.colorScheme.primary
    }
    val textColor = when {
        isSelected -> MaterialTheme.colorScheme.onTertiaryContainer
        isIncoming -> MaterialTheme.colorScheme.onSurface
        message.deliveryStatus == DeliveryStatus.FAILED -> MaterialTheme.colorScheme.onErrorContainer
        else -> MaterialTheme.colorScheme.onPrimary
    }
    val linkColor = when {
        isSelected -> MaterialTheme.colorScheme.primary
        isIncoming -> MaterialTheme.colorScheme.primary
        message.deliveryStatus == DeliveryStatus.FAILED -> MaterialTheme.colorScheme.onErrorContainer
        else -> MaterialTheme.colorScheme.onPrimary
    }
    val bubbleShape = if (isIncoming) IncomingBubbleShape else OutgoingBubbleShape

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isIncoming) Alignment.Start else Alignment.End
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 320.dp)
                .clip(bubbleShape)
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = onLongClick
                )
                .testTag("message_bubble_${message.id}"),
            shape = bubbleShape,
            color = bubbleColor
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                MessageBodyText(
                    body = message.body,
                    detectedOtp = message.detectedOtp,
                    textColor = textColor,
                    linkColor = linkColor,
                    fontScale = chatFontScale,
                    style = MaterialTheme.typography.bodyLarge,
                    onCopyOtp = onCopyOtp,
                    onShowMessage = onShowMessage
                )

                if (!message.detectedOtp.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OtpQuickCopyPill(
                        otpCode = message.detectedOtp,
                        onClick = { onCopyOtp(message.detectedOtp) }
                    )
                }
            }
        }

        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (simSlot != null) {
                Text(
                    text = simSlot,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text("·", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                text = formattedTime,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.clickable(onClick = onOpenDetails)
            )
            if (!isIncoming) {
                when (message.deliveryStatus) {
                    DeliveryStatus.SENDING -> Text(
                        text = "· Sending...",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    DeliveryStatus.SENT -> Icon(
                        imageVector = Icons.Rounded.Done,
                        contentDescription = "Sent",
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    DeliveryStatus.DELIVERED -> Icon(
                        imageVector = MessagesIcons.DoneAll,
                        contentDescription = "Delivered",
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    DeliveryStatus.FAILED -> Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable(onClick = onRetry)
                    ) {
                        Icon(
                            imageVector = MessagesIcons.ErrorOutline,
                            contentDescription = "Failed",
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.error
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = "Tap to retry",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Retry",
                            modifier = Modifier.size(13.dp),
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                    DeliveryStatus.NONE -> Unit
                }
            }
        }
    }
}

/**
 * Screen 13: Message Details
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessageDetailsScreen(
    message: SmsMessage?,
    sims: List<SimInfo>,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Message Details") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        if (message == null) {
            EmptyStateView(
                title = "Message not found",
                subtitle = "This message may have been deleted.",
                showIllustration = false,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            )
            return@Scaffold
        }

        val segment = remember(message.body) { SmsSegmentCalculator.calculate(message.body) }
        val simInfo = sims.firstOrNull { it.subscriptionId == message.subscriptionId }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    DetailRow("Type", if (message.isIncoming) "Received" else "Sent")
                    DetailRow(if (message.isIncoming) "From" else "To", message.address)
                    DetailRow("Time", DateTimeFormatter.formatFullDateTime(context, message.timestamp))
                    if (message.deliveryStatus != DeliveryStatus.NONE) {
                        DetailRow(
                            "Status",
                            message.deliveryStatus.name.lowercase().replaceFirstChar { it.uppercase() }
                        )
                    }
                    if (message.errorCode != 0) {
                        DetailRow("Error Code", message.errorCode.toString())
                    }
                    DetailRow("SIM", simInfo?.fullLabel ?: "Default SIM")
                    DetailRow(
                        "Length",
                        "${message.body.length} chars · ${segment.segmentCount} part${if (segment.segmentCount > 1) "s" else ""}"
                    )
                }
            }

            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Message Content", style = MaterialTheme.typography.titleSmall)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = message.body,
                        style = MaterialTheme.typography.bodyMedium,
                        fontFamily = if (message.detectedOtp != null) MonoFontFamily else MaterialTheme.typography.bodyMedium.fontFamily
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium
        )
    }
}
