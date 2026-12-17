package com.messages.app.presentation.inbox

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.messages.app.core.permissions.PermissionAndRoleHelper
import com.messages.app.core.ui.ContactAvatar
import com.messages.app.core.ui.DateTimeFormatter
import com.messages.app.core.ui.DefaultSmsBanner
import com.messages.app.core.ui.EmptyStateView
import com.messages.app.core.ui.MessagesIcons
import com.messages.app.core.ui.OtpQuickCopyPill
import com.messages.app.core.ui.SimPillBadge
import com.messages.app.core.ui.SmsAccessRequiredBanner
import com.messages.app.core.ui.copyToClipboard
import com.messages.app.domain.model.Conversation
import com.messages.app.domain.model.SimInfo
import com.messages.app.presentation.main.MainUiState

/**
 * Screen 5: Main Inbox
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InboxScreen(
    uiState: MainUiState,
    onOpenConversation: (Conversation) -> Unit,
    onNewMessage: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onRefreshRoleAndPermissions: () -> Unit,
    onDismissDefaultBanner: () -> Unit,
    onSelectSimFilter: (Int?) -> Unit,
    onToggleThreadSelection: (Long) -> Unit,
    onClearSelection: () -> Unit,
    onArchiveSelected: () -> Unit,
    onDeleteSelected: () -> Unit,
    onArchiveConversation: (Conversation) -> Unit,
    onPinConversation: (Conversation) -> Unit,
    onMarkRead: (Long) -> Unit,
    onReportSpam: (Conversation) -> Unit,
    onDeleteConversation: (Long) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var overflowExpanded by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var pendingDeleteConversation by remember { mutableStateOf<Conversation?>(null) }
    var requestedPermissionsOnce by remember { mutableStateOf(false) }
    var userClickedAllowSms by remember { mutableStateOf(false) }

    val roleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        onRefreshRoleAndPermissions()
    }

    val openAppSettings: () -> Unit = {
        runCatching {
            context.startActivity(PermissionAndRoleHelper.createAppDetailsSettingsIntent(context))
        }.onFailure {
            onShowMessage("Open phone Settings > Apps > Messages to allow SMS access")
        }
    }

    val requestDefaultSms: () -> Unit = {
        val intent = PermissionAndRoleHelper.createRequestDefaultSmsIntent(context)
        if (intent != null) {
            runCatching { roleLauncher.launch(intent) }.onFailure { openAppSettings() }
        } else {
            openAppSettings()
        }
    }

    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        onRefreshRoleAndPermissions()
        val readGranted = results[android.Manifest.permission.READ_SMS] == true ||
            PermissionAndRoleHelper.canReadSms(context)
        if (userClickedAllowSms && !readGranted) {
            userClickedAllowSms = false
            onShowMessage("If SMS permission is restricted, allow Restricted settings in App Info or set as Default SMS.")
            openAppSettings()
        } else {
            userClickedAllowSms = false
        }
    }

    LaunchedEffect(uiState.isLoading, uiState.permissionState.hasCoreSmsPermissions) {
        if (!uiState.isLoading && !uiState.permissionState.hasCoreSmsPermissions && !requestedPermissionsOnce) {
            requestedPermissionsOnce = true
            runCatching {
                permissionsLauncher.launch(PermissionAndRoleHelper.getAllRecommendedPermissions())
            }
        }
    }

    val isMultiSelect = uiState.selectedThreadIds.isNotEmpty()

    Scaffold(
        topBar = {
            if (isMultiSelect) {
                TopAppBar(
                    title = { Text("${uiState.selectedThreadIds.size} selected") },
                    navigationIcon = {
                        IconButton(onClick = onClearSelection) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear selection")
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = onArchiveSelected,
                            modifier = Modifier.testTag("inbox_archive_selected_button")
                        ) {
                            Icon(MessagesIcons.Archive, contentDescription = "Archive selected")
                        }
                        IconButton(
                            onClick = { showDeleteConfirm = true },
                            modifier = Modifier.testTag("inbox_delete_selected_button")
                        ) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete selected")
                        }
                    }
                )
            } else {
                TopAppBar(
                    title = {
                        Surface(
                            onClick = onOpenSearch,
                            shape = RoundedCornerShape(28.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .testTag("inbox_search_bar")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = "Search",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "Search messages & contacts",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    },
                    actions = {
                        Box {
                            IconButton(
                                onClick = { overflowExpanded = true },
                                modifier = Modifier.testTag("inbox_overflow_button")
                            ) {
                                Icon(Icons.Rounded.MoreVert, contentDescription = "More options")
                            }
                            DropdownMenu(
                                expanded = overflowExpanded,
                                onDismissRequest = { overflowExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Settings") },
                                    leadingIcon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
                                    modifier = Modifier.testTag("inbox_menu_settings"),
                                    onClick = {
                                        overflowExpanded = false
                                        onOpenSettings()
                                    }
                                )
                            }
                        }
                    }
                )
            }
        },
        floatingActionButton = {
            if (!isMultiSelect) {
                RgbRotatingStartChatFab(
                    onClick = onNewMessage,
                    buttonTestTag = "inbox_new_message_fab"
                )
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (uiState.activeSims.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = uiState.selectedSimFilterSubId == null,
                        onClick = { onSelectSimFilter(null) },
                        label = { Text("All SIMs") }
                    )
                    uiState.activeSims.forEach { sim ->
                        FilterChip(
                            selected = uiState.selectedSimFilterSubId == sim.subscriptionId,
                            onClick = { onSelectSimFilter(sim.subscriptionId) },
                            label = { Text(sim.fullLabel) }
                        )
                    }
                }
            }

            val safeConversations = remember(uiState.inboxConversations) {
                uiState.inboxConversations.distinctBy { it.threadId }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (!uiState.permissionState.canReadSms) {
                    item(key = "sms_access_required_banner", contentType = "banner") {
                        SmsAccessRequiredBanner(
                            onSetDefaultSmsClick = requestDefaultSms,
                            onGrantOrSettingsClick = {
                                userClickedAllowSms = true
                                runCatching {
                                    permissionsLauncher.launch(PermissionAndRoleHelper.getAllRecommendedPermissions())
                                }.onFailure {
                                    userClickedAllowSms = false
                                    openAppSettings()
                                }
                            },
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                    }
                } else if (!uiState.permissionState.isDefaultSmsApp &&
                    !uiState.bannerDismissedForSession
                ) {
                    item(key = "default_sms_banner", contentType = "banner") {
                        DefaultSmsBanner(
                            onSetDefaultClick = requestDefaultSms,
                            onDismiss = onDismissDefaultBanner,
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                    }
                }

                if (safeConversations.isEmpty()) {
                    item(key = "empty_inbox", contentType = "empty_state") {
                        if (!uiState.permissionState.canReadSms) {
                            EmptyStateView(
                                title = "SMS permission required",
                                subtitle = "Allow SMS access or set Messages as your Default SMS app to see your existing phone messages.",
                                actionLabel = "Set Default SMS",
                                onAction = requestDefaultSms
                            )
                        } else {
                            EmptyStateView(
                                title = "No messages yet",
                                subtitle = "Tap Start chat to begin a conversation.",
                                actionLabel = "Start chat",
                                onAction = onNewMessage
                            )
                        }
                    }
                } else {
                    items(
                        items = safeConversations,
                        key = { it.threadId },
                        contentType = { "conversation_row" }
                    ) { conversation ->
                        val currentConversation by rememberUpdatedState(conversation)
                        val dismissState = rememberSwipeToDismissBoxState(
                            confirmValueChange = { value ->
                                when (value) {
                                    SwipeToDismissBoxValue.StartToEnd -> {
                                        onArchiveConversation(currentConversation)
                                        true
                                    }
                                    SwipeToDismissBoxValue.EndToStart -> {
                                        pendingDeleteConversation = currentConversation
                                        false
                                    }
                                    SwipeToDismissBoxValue.Settled -> false
                                }
                            }
                        )

                        LaunchedEffect(conversation.threadId, conversation.isArchived) {
                            if (dismissState.currentValue != SwipeToDismissBoxValue.Settled) {
                                dismissState.snapTo(SwipeToDismissBoxValue.Settled)
                            }
                        }

                        SwipeToDismissBox(
                            state = dismissState,
                            gesturesEnabled = !isMultiSelect,
                            modifier = Modifier.animateItem(),
                            backgroundContent = {
                                val direction = dismissState.dismissDirection
                                val bgColor by animateColorAsState(
                                    targetValue = when (direction) {
                                        SwipeToDismissBoxValue.StartToEnd -> Color(0xFF0E7C66)
                                        SwipeToDismissBoxValue.EndToStart -> MaterialTheme.colorScheme.errorContainer
                                        SwipeToDismissBoxValue.Settled -> Color.Transparent
                                    },
                                    label = "swipe_bg_color"
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(MaterialTheme.shapes.medium)
                                        .background(bgColor)
                                        .padding(horizontal = 20.dp),
                                    contentAlignment = when (direction) {
                                        SwipeToDismissBoxValue.StartToEnd -> Alignment.CenterStart
                                        SwipeToDismissBoxValue.EndToStart -> Alignment.CenterEnd
                                        SwipeToDismissBoxValue.Settled -> Alignment.Center
                                    }
                                ) {
                                    when (direction) {
                                        SwipeToDismissBoxValue.StartToEnd -> Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = MessagesIcons.Archive,
                                                contentDescription = "Archive",
                                                tint = Color.White
                                            )
                                            Text(
                                                text = "Archive",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = Color.White
                                            )
                                        }
                                        SwipeToDismissBoxValue.EndToStart -> Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = "Delete",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.onErrorContainer
                                            )
                                            Icon(
                                                imageVector = Icons.Rounded.Delete,
                                                contentDescription = "Delete",
                                                tint = MaterialTheme.colorScheme.onErrorContainer
                                            )
                                        }
                                        SwipeToDismissBoxValue.Settled -> Unit
                                    }
                                }
                            }
                        ) {
                            ConversationRowCard(
                                conversation = conversation,
                                sims = uiState.activeSims,
                                isSelected = conversation.threadId in uiState.selectedThreadIds,
                                onClick = {
                                    if (isMultiSelect) {
                                        onToggleThreadSelection(conversation.threadId)
                                    } else {
                                        onOpenConversation(conversation)
                                    }
                                },
                                onLongClick = { onToggleThreadSelection(conversation.threadId) },
                                onCopyOtp = { otp ->
                                    copyToClipboard(context, "OTP Code", otp, isSensitive = true)
                                    onShowMessage("Copied OTP $otp")
                                },
                                onArchive = { onArchiveConversation(conversation) },
                                onPin = { onPinConversation(conversation) },
                                onMarkRead = { onMarkRead(conversation.threadId) },
                                onReportSpam = { onReportSpam(conversation) },
                                onDelete = { pendingDeleteConversation = conversation }
                            )
                        }
                    }
                }

                item(key = "bottom_spacer", contentType = "spacer") {
                    Spacer(modifier = Modifier.height(76.dp))
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete conversations?") },
            text = { Text("This permanently deletes the selected SMS threads from your device.") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    onDeleteSelected()
                }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    pendingDeleteConversation?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteConversation = null },
            title = { Text("Delete conversation?") },
            text = { Text("Permanently delete messages with ${target.displayTitle} from your device?") },
            confirmButton = {
                TextButton(onClick = {
                    val threadId = target.threadId
                    pendingDeleteConversation = null
                    onDeleteConversation(threadId)
                }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteConversation = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ConversationRowCard(
    conversation: Conversation,
    sims: List<SimInfo>,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onCopyOtp: (String) -> Unit,
    onArchive: () -> Unit,
    onPin: () -> Unit,
    onMarkRead: () -> Unit,
    onReportSpam: () -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    var menuExpanded by remember { mutableStateOf(false) }
    val simLabel = remember(conversation.lastSubscriptionId, sims) {
        if (sims.size > 1 && conversation.lastSubscriptionId > 0) {
            sims.firstOrNull { it.subscriptionId == conversation.lastSubscriptionId }?.slotLabel
        } else null
    }
    val hasUnread = conversation.unreadCount > 0
    val formattedTime = remember(conversation.timestamp) {
        DateTimeFormatter.formatConversationTime(context, conversation.timestamp)
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .testTag("conversation_row_${conversation.threadId}"),
        shape = MaterialTheme.shapes.medium,
        color = when {
            isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
            hasUnread -> MaterialTheme.colorScheme.surfaceContainerLow
            else -> MaterialTheme.colorScheme.surface
        }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ContactAvatar(
                nameOrAddress = conversation.displayTitle,
                photoUri = conversation.contactPhotoUri,
                isSelected = isSelected
            )

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = conversation.displayTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = if (hasUnread) FontWeight.Bold else FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (conversation.isPinned) {
                        Icon(
                            imageVector = MessagesIcons.PushPin,
                            contentDescription = "Pinned",
                            modifier = Modifier
                                .size(15.dp)
                                .padding(end = 2.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (simLabel != null) {
                        Spacer(modifier = Modifier.width(4.dp))
                        SimPillBadge(slotLabel = simLabel)
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = formattedTime,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (hasUnread) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.height(3.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = conversation.snippet.ifBlank { "(No text)" },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (hasUnread) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (hasUnread) MaterialTheme.colorScheme.onSurface
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (hasUnread) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Badge(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ) {
                            Text(
                                text = if (conversation.unreadCount > 99) "99+" else conversation.unreadCount.toString(),
                                modifier = Modifier.padding(horizontal = 3.dp)
                            )
                        }
                    }
                }

                if (!conversation.detectedOtp.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    OtpQuickCopyPill(
                        otpCode = conversation.detectedOtp,
                        onClick = { onCopyOtp(conversation.detectedOtp) }
                    )
                }
            }

            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "Conversation actions",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    if (hasUnread) {
                        DropdownMenuItem(
                            text = { Text("Mark as read") },
                            onClick = {
                                menuExpanded = false
                                onMarkRead()
                            }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(if (conversation.isPinned) "Unpin" else "Pin to top") },
                        leadingIcon = { Icon(MessagesIcons.PushPin, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onPin()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Archive") },
                        leadingIcon = { Icon(MessagesIcons.Archive, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onArchive()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Report spam & block") },
                        leadingIcon = { Icon(MessagesIcons.Report, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onReportSpam()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Delete") },
                        leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onDelete()
                        }
                    )
                }
            }
        }
    }
}

private val FabGlowShape = RoundedCornerShape(18.75.dp)
private val FabBorderShape = RoundedCornerShape(17.25.dp)
private val FabInnerShape = RoundedCornerShape(16.dp)
private val RgbBorderColors = listOf(
    Color(0xFFFF1744),
    Color(0xFFFF9100),
    Color(0xFFFFEA00),
    Color(0xFF00E676),
    Color(0xFF00E5FF),
    Color(0xFF2979FF),
    Color(0xFFD500F9),
    Color(0xFFFF1744)
)

@Composable
private fun RgbRotatingStartChatFab(
    onClick: () -> Unit,
    buttonTestTag: String,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "start_chat_rgb_transition")
    val angleState = infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "start_chat_rgb_angle"
    )

    val rgbBrush = remember { Brush.sweepGradient(colors = RgbBorderColors) }

    Box(
        modifier = modifier
            .graphicsLayer { }
            .clip(FabGlowShape)
            .drawWithCache {
                val radius = size.maxDimension
                onDrawBehind {
                    if (radius > 0f) {
                        rotate(degrees = angleState.value) {
                            drawCircle(
                                brush = rgbBrush,
                                radius = radius,
                                alpha = 0.18f
                            )
                        }
                    }
                }
            }
            .padding(1.5.dp)
            .clip(FabBorderShape)
            .drawWithCache {
                val radius = size.maxDimension
                onDrawBehind {
                    if (radius > 0f) {
                        rotate(degrees = angleState.value) {
                            drawCircle(
                                brush = rgbBrush,
                                radius = radius
                            )
                        }
                    }
                }
            }
            .padding(1.25.dp)
    ) {
        ExtendedFloatingActionButton(
            onClick = onClick,
            shape = FabInnerShape,
            elevation = FloatingActionButtonDefaults.elevation(
                defaultElevation = 0.dp,
                pressedElevation = 0.dp,
                focusedElevation = 0.dp,
                hoveredElevation = 0.dp
            ),
            icon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
            text = { Text("Start chat") },
            modifier = Modifier.testTag(buttonTestTag)
        )
    }
}
