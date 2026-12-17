package com.messages.app.presentation

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.fragment.app.FragmentActivity
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.messages.app.core.common.AppLockHelper
import com.messages.app.core.navigation.MessagesRoutes
import com.messages.app.di.MessagesServiceLocator
import com.messages.app.presentation.archive.ArchivedScreen
import com.messages.app.presentation.contacts.ContactPickerScreen
import com.messages.app.presentation.contacts.ContactsViewModel
import com.messages.app.presentation.contacts.NewMessageScreen
import com.messages.app.presentation.conversation.ConversationScreen
import com.messages.app.presentation.conversation.ConversationViewModel
import com.messages.app.presentation.conversation.MessageDetailsScreen
import com.messages.app.presentation.inbox.InboxScreen
import com.messages.app.presentation.lock.AppLockScreen
import com.messages.app.presentation.main.MainViewModel
import com.messages.app.presentation.onboarding.DefaultSmsRoleScreen
import com.messages.app.presentation.onboarding.OnboardingScreen
import com.messages.app.presentation.onboarding.SplashScreen
import com.messages.app.presentation.scheduled.ScheduledMessagesScreen
import com.messages.app.presentation.search.SearchScreen
import com.messages.app.presentation.search.SearchViewModel
import com.messages.app.presentation.settings.AboutScreen
import com.messages.app.presentation.settings.BackupRestoreScreen
import com.messages.app.presentation.settings.BackupViewModel
import com.messages.app.presentation.settings.NotificationSettingsScreen
import com.messages.app.presentation.settings.SettingsScreen
import com.messages.app.presentation.settings.SimSettingsScreen
import com.messages.app.presentation.settings.ThemeSettingsScreen
import com.messages.app.presentation.spam.SpamAndBlockedScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class DeepLinkLaunchTarget(
    val threadId: Long = -1L,
    val address: String? = null,
    val draftBody: String? = null
)

@Composable
fun MessagesApp(
    mainViewModel: MainViewModel,
    deepLinkTarget: DeepLinkLaunchTarget? = null,
    onConsumeDeepLink: () -> Unit = {}
) {
    val context = LocalContext.current
    val application = context.applicationContext as Application
    val container = remember(context) { MessagesServiceLocator.getContainer(context) }

    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val uiState by mainViewModel.uiState.collectAsStateWithLifecycle()
    val isAppLocked by mainViewModel.isAppLocked.collectAsStateWithLifecycle()

    // Refresh permission/SIM status and enforce App Lock foreground/background timeout
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mainViewModel.refreshPermissionsAndSims()
                Lifecycle.Event.ON_START -> mainViewModel.onAppForegrounded()
                Lifecycle.Event.ON_STOP -> mainViewModel.onAppBackgrounded()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        mainViewModel.events.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(deepLinkTarget) {
        val target = deepLinkTarget ?: return@LaunchedEffect
        val addr = target.address
        if (!addr.isNullOrBlank()) {
            val tid = if (target.threadId > 0) target.threadId else runCatching {
                container.smsRepository.getOrCreateThreadId(addr)
            }.getOrDefault(-1L)
            withContext(Dispatchers.Main.immediate) {
                runCatching {
                    navController.navigate(MessagesRoutes.conversation(tid, addr)) {
                        launchSingleTop = true
                    }
                }
            }
            onConsumeDeepLink()
        }
    }

    val contactsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        mainViewModel.refreshPermissionsAndSims()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets(0, 0, 0, 0)
        ) { outerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(outerPadding)
            ) {
                NavHost(
                    navController = navController,
                    startDestination = MessagesRoutes.INBOX,
                    enterTransition = {
                        slideInHorizontally(animationSpec = tween(220)) { it / 4 } +
                            fadeIn(animationSpec = tween(220))
                    },
                    exitTransition = {
                        slideOutHorizontally(animationSpec = tween(220)) { -it / 8 } +
                            fadeOut(animationSpec = tween(180))
                    },
                    popEnterTransition = {
                        slideInHorizontally(animationSpec = tween(220)) { -it / 8 } +
                            fadeIn(animationSpec = tween(220))
                    },
                    popExitTransition = {
                        slideOutHorizontally(animationSpec = tween(220)) { it / 4 } +
                            fadeOut(animationSpec = tween(180))
                    }
                ) {
                // 1. Splash
                composable(MessagesRoutes.SPLASH) {
                    SplashScreen(
                        onboardingCompleted = true,
                        onNavigateNext = {
                            navController.navigate(MessagesRoutes.INBOX) {
                                popUpTo(MessagesRoutes.SPLASH) { inclusive = true }
                            }
                        }
                    )
                }

                // 2. Onboarding (kept only for explicit route compatibility; never auto-shown)
                composable(MessagesRoutes.ONBOARDING) {
                    OnboardingScreen(
                        onContinue = {
                            mainViewModel.completeOnboarding()
                            navController.navigate(MessagesRoutes.INBOX) {
                                popUpTo(MessagesRoutes.ONBOARDING) { inclusive = true }
                            }
                        },
                        onSkipOnboarding = {
                            mainViewModel.completeOnboarding()
                            navController.navigate(MessagesRoutes.INBOX) {
                                popUpTo(MessagesRoutes.ONBOARDING) { inclusive = true }
                            }
                        }
                    )
                }

                // 3. Default SMS Role Setup
                composable(MessagesRoutes.DEFAULT_SMS_ROLE) {
                    DefaultSmsRoleScreen(
                        isDefaultSmsApp = uiState.permissionState.isDefaultSmsApp,
                        onRefreshRoleState = { mainViewModel.refreshPermissionsAndSims() },
                        onFinish = {
                            navController.navigate(MessagesRoutes.INBOX) {
                                popUpTo(navController.graph.findStartDestination().id) { inclusive = true }
                            }
                        },
                        onBack = { navController.popBackStack() }
                    )
                }

                // 4. Main Inbox
                composable(MessagesRoutes.INBOX) {
                    InboxScreen(
                        uiState = uiState,
                        onOpenConversation = { conv ->
                            runCatching {
                                navController.navigate(MessagesRoutes.conversation(conv.threadId, conv.address)) {
                                    launchSingleTop = true
                                }
                            }
                        },
                        onNewMessage = {
                            runCatching {
                                navController.navigate(MessagesRoutes.NEW_MESSAGE) {
                                    launchSingleTop = true
                                }
                            }
                        },
                        onOpenSearch = { navController.navigate(MessagesRoutes.SEARCH) },
                        onOpenSettings = { navController.navigate(MessagesRoutes.SETTINGS) },
                        onRefreshRoleAndPermissions = { mainViewModel.refreshPermissionsAndSims() },
                        onDismissDefaultBanner = { mainViewModel.dismissDefaultBannerForSession() },
                        onSelectSimFilter = { mainViewModel.setSimFilter(it) },
                        onToggleThreadSelection = { mainViewModel.toggleThreadSelection(it) },
                        onClearSelection = { mainViewModel.clearThreadSelection() },
                        onArchiveSelected = {
                            mainViewModel.archiveSelected(uiState.inboxConversations, true)
                        },
                        onDeleteSelected = { mainViewModel.deleteSelectedConversations() },
                        onArchiveConversation = { conv ->
                            mainViewModel.archiveConversation(conv, archived = true, emitEvent = false)
                            scope.launch {
                                snackbarHostState.currentSnackbarData?.dismiss()
                                val result = snackbarHostState.showSnackbar(
                                    message = "Archived conversation",
                                    actionLabel = "Undo",
                                    duration = SnackbarDuration.Short
                                )
                                if (result == SnackbarResult.ActionPerformed) {
                                    mainViewModel.archiveConversation(conv, archived = false, emitEvent = false)
                                }
                            }
                        },
                        onPinConversation = { mainViewModel.pinConversation(it, !it.isPinned) },
                        onMarkRead = { mainViewModel.markConversationAsRead(it) },
                        onReportSpam = {
                            mainViewModel.markSpam(it, true)
                            mainViewModel.blockNumber(it.address, "Reported from inbox")
                        },
                        onDeleteConversation = { mainViewModel.deleteConversation(it) },
                        onShowMessage = { msg ->
                            scope.launch { snackbarHostState.showSnackbar(msg) }
                        }
                    )
                }

                // 6. Conversation Screen
                composable(
                    route = MessagesRoutes.CONVERSATION,
                    arguments = listOf(
                        navArgument("threadId") { type = NavType.LongType },
                        navArgument("address") {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = ""
                        }
                    )
                ) { entry ->
                    val threadId = entry.arguments?.getLong("threadId") ?: -1L
                    val rawAddress = Uri.decode(entry.arguments?.getString("address").orEmpty())
                    val address = if (rawAddress == "unknown") "" else rawAddress
                    val convViewModel: ConversationViewModel = viewModel(
                        key = "conv_${threadId}_$address",
                        factory = ConversationViewModel.Factory(application, threadId, address, container)
                    )
                    val convState by convViewModel.uiState.collectAsStateWithLifecycle()

                    LaunchedEffect(Unit) {
                        convViewModel.events.collect { msg ->
                            snackbarHostState.showSnackbar(msg)
                        }
                    }

                    ConversationScreen(
                        uiState = convState,
                        onBack = { navController.popBackStack() },
                        onDraftChange = convViewModel::updateDraft,
                        onSend = convViewModel::sendMessage,
                        onScheduleDraft = convViewModel::scheduleDraftMessage,
                        onSelectSim = convViewModel::selectSim,
                        onRetryMessage = convViewModel::retryMessage,
                        onDeleteMessage = convViewModel::deleteMessage,
                        onDeleteSelectedMessages = convViewModel::deleteSelectedMessages,
                        onDeleteConversation = {
                            convViewModel.deleteEntireConversation { navController.popBackStack() }
                        },
                        onArchiveConversation = {
                            convViewModel.archiveConversation { navController.popBackStack() }
                        },
                        onReportSpamAndBlock = {
                            convViewModel.reportSpamAndBlock { navController.popBackStack() }
                        },
                        onToggleBlock = convViewModel::toggleBlock,
                        onToggleSearch = convViewModel::setSearchActive,
                        onSearchQueryChange = convViewModel::updateSearchQuery,
                        onToggleSelectMessage = convViewModel::toggleMessageSelection,
                        onClearMessageSelection = convViewModel::clearMessageSelection,
                        onOpenMessageDetails = { msgId ->
                            navController.navigate(MessagesRoutes.messageDetails(msgId))
                        },
                        onShowToast = { msg ->
                            scope.launch { snackbarHostState.showSnackbar(msg) }
                        },
                        onAppendDraft = convViewModel::appendToDraft,
                        onAddQuickReply = convViewModel::addQuickReplyTemplate,
                        onRemoveQuickReply = convViewModel::removeQuickReplyTemplate
                    )
                }

                // 7. New Message Screen
                composable(MessagesRoutes.NEW_MESSAGE) {
                    val contactsVm: ContactsViewModel = viewModel(
                        factory = ContactsViewModel.Factory(container)
                    )
                    val contactsState by contactsVm.uiState.collectAsStateWithLifecycle()
                    NewMessageScreen(
                        uiState = contactsState,
                        hasContactsPermission = uiState.permissionState.hasReadContacts,
                        onQueryChange = contactsVm::updateQuery,
                        onOpenContactPicker = { navController.navigate(MessagesRoutes.CONTACT_PICKER) },
                        onSelectRecipient = { addr ->
                            scope.launch {
                                val tid = runCatching { contactsVm.resolveThreadId(addr) }.getOrDefault(-1L)
                                withContext(Dispatchers.Main.immediate) {
                                    runCatching {
                                        navController.navigate(MessagesRoutes.conversation(tid, addr)) {
                                            popUpTo(MessagesRoutes.NEW_MESSAGE) { inclusive = true }
                                            launchSingleTop = true
                                        }
                                    }
                                }
                            }
                        },
                        onRequestContactsPermission = {
                            runCatching {
                                contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                            }
                        },
                        onBack = { navController.popBackStack() }
                    )
                }

                // 8. Contact Picker
                composable(MessagesRoutes.CONTACT_PICKER) {
                    val contactsVm: ContactsViewModel = viewModel(
                        factory = ContactsViewModel.Factory(container)
                    )
                    val contactsState by contactsVm.uiState.collectAsStateWithLifecycle()
                    ContactPickerScreen(
                        uiState = contactsState,
                        onQueryChange = contactsVm::updateQuery,
                        onContactPicked = { contact ->
                            scope.launch {
                                val tid = runCatching { contactsVm.resolveThreadId(contact.phoneNumber) }.getOrDefault(-1L)
                                withContext(Dispatchers.Main.immediate) {
                                    runCatching {
                                        navController.navigate(MessagesRoutes.conversation(tid, contact.phoneNumber)) {
                                            popUpTo(MessagesRoutes.NEW_MESSAGE) { inclusive = true }
                                            launchSingleTop = true
                                        }
                                    }
                                }
                            }
                        },
                        onUnknownNumberPicked = { number ->
                            scope.launch {
                                val tid = runCatching { contactsVm.resolveThreadId(number) }.getOrDefault(-1L)
                                withContext(Dispatchers.Main.immediate) {
                                    runCatching {
                                        navController.navigate(MessagesRoutes.conversation(tid, number)) {
                                            popUpTo(MessagesRoutes.NEW_MESSAGE) { inclusive = true }
                                            launchSingleTop = true
                                        }
                                    }
                                }
                            }
                        },
                        onBack = { navController.popBackStack() }
                    )
                }

                // 9. Search Screen
                composable(MessagesRoutes.SEARCH) {
                    val searchVm: SearchViewModel = viewModel(
                        factory = SearchViewModel.Factory(container)
                    )
                    val searchState by searchVm.uiState.collectAsStateWithLifecycle()
                    SearchScreen(
                        uiState = searchState,
                        onQueryChange = searchVm::updateQuery,
                        onOpenConversation = { tid, addr ->
                            scope.launch {
                                val resolved = if (tid > 0) {
                                    tid
                                } else {
                                    runCatching { searchVm.resolveThreadId(addr) }.getOrDefault(-1L)
                                }
                                withContext(Dispatchers.Main.immediate) {
                                    runCatching {
                                        navController.navigate(MessagesRoutes.conversation(resolved, addr)) {
                                            launchSingleTop = true
                                        }
                                    }
                                }
                            }
                        },
                        onBack = { navController.popBackStack() }
                    )
                }

                // 10. Archived Conversations
                composable(MessagesRoutes.ARCHIVED) {
                    ArchivedScreen(
                        archivedConversations = uiState.archivedConversations,
                        onOpenConversation = { conv ->
                            navController.navigate(MessagesRoutes.conversation(conv.threadId, conv.address))
                        },
                        onUnarchive = { mainViewModel.archiveConversation(it, false) },
                        onDelete = { mainViewModel.deleteConversation(it) },
                        onBack = { navController.popBackStack() }
                    )
                }

                // 11. Spam & Blocked Conversations
                composable(MessagesRoutes.SPAM_BLOCKED) {
                    SpamAndBlockedScreen(
                        spamConversations = uiState.spamConversations,
                        blockedNumbers = uiState.blockedNumbers,
                        spamRules = uiState.spamRules,
                        onOpenConversation = { conv ->
                            navController.navigate(MessagesRoutes.conversation(conv.threadId, conv.address))
                        },
                        onMarkNotSpam = { mainViewModel.markSpam(it, false) },
                        onDeleteConversation = { mainViewModel.deleteConversation(it) },
                        onBlockNumber = mainViewModel::blockNumber,
                        onUnblockNumber = mainViewModel::unblockNumber,
                        onAddRule = mainViewModel::addSpamRule,
                        onToggleRule = mainViewModel::toggleSpamRule,
                        onDeleteRule = mainViewModel::deleteSpamRule,
                        onBack = { navController.popBackStack() }
                    )
                }

                // 12. Scheduled Messages
                composable(MessagesRoutes.SCHEDULED) {
                    ScheduledMessagesScreen(
                        scheduledMessages = uiState.scheduledMessages,
                        activeSims = uiState.activeSims,
                        canScheduleExactAlarms = uiState.permissionState.canScheduleExactAlarms,
                        hasSmsPermission = uiState.permissionState.hasSendSms,
                        onSaveScheduled = mainViewModel::scheduleSms,
                        onCancelScheduled = mainViewModel::cancelScheduledSms,
                        onDeleteScheduled = mainViewModel::deleteScheduledSms,
                        onSendNow = mainViewModel::sendScheduledNow,
                        onBack = { navController.popBackStack() }
                    )
                }

                // 13. Message Details
                composable(
                    route = MessagesRoutes.MESSAGE_DETAILS,
                    arguments = listOf(navArgument("messageId") { type = NavType.LongType })
                ) { entry ->
                    val messageId = entry.arguments?.getLong("messageId") ?: -1L
                    val msg by remember(messageId) {
                        container.smsRepository.observeMessageById(messageId)
                    }.collectAsStateWithLifecycle(initialValue = null)
                    MessageDetailsScreen(
                        message = msg,
                        sims = uiState.activeSims,
                        onBack = { navController.popBackStack() }
                    )
                }

                // 14. Settings
                composable(MessagesRoutes.SETTINGS) {
                    SettingsScreen(
                        uiState = uiState,
                        onOpenArchived = { navController.navigate(MessagesRoutes.ARCHIVED) },
                        onOpenScheduled = { navController.navigate(MessagesRoutes.SCHEDULED) },
                        onOpenSpamBlocked = { navController.navigate(MessagesRoutes.SPAM_BLOCKED) },
                        onOpenTheme = { navController.navigate(MessagesRoutes.SETTINGS_THEME) },
                        onOpenNotifications = { navController.navigate(MessagesRoutes.SETTINGS_NOTIFICATIONS) },
                        onOpenSimSettings = { navController.navigate(MessagesRoutes.SETTINGS_SIM) },
                        onOpenDefaultSmsRole = { navController.navigate(MessagesRoutes.DEFAULT_SMS_ROLE) },
                        onOpenBackupRestore = { navController.navigate(MessagesRoutes.SETTINGS_BACKUP) },
                        onOpenAbout = { navController.navigate(MessagesRoutes.SETTINGS_ABOUT) },
                        onToggleSpamFilter = mainViewModel::setSpamFilterEnabled,
                        onToggleOtpHighlight = mainViewModel::setOtpAutoHighlightEnabled,
                        onBack = { navController.popBackStack() },
                        onToggleAppLock = mainViewModel::setAppLockEnabled,
                        onAppLockTimeoutChange = mainViewModel::setAppLockTimeoutSeconds,
                        onSetAppPin = mainViewModel::setCustomPin,
                        onClearAppPin = mainViewModel::clearCustomPin,
                        onShowMessage = { msg ->
                            scope.launch { snackbarHostState.showSnackbar(msg) }
                        }
                    )
                }

                // 15. Theme Settings
                composable(MessagesRoutes.SETTINGS_THEME) {
                    ThemeSettingsScreen(
                        preferences = uiState.preferences,
                        onThemeModeChange = mainViewModel::setThemeMode,
                        onDynamicColorChange = mainViewModel::setDynamicColorEnabled,
                        onAccentChange = mainViewModel::setAccentPalette,
                        onBack = { navController.popBackStack() },
                        onAmoledBlackChange = mainViewModel::setAmoledBlackEnabled,
                        onChatFontScaleChange = mainViewModel::setChatFontScale
                    )
                }

                // 16. Notification Settings
                composable(MessagesRoutes.SETTINGS_NOTIFICATIONS) {
                    NotificationSettingsScreen(
                        preferences = uiState.preferences,
                        onNotificationsEnabledChange = mainViewModel::setNotificationsEnabled,
                        onPrivacyChange = mainViewModel::setNotificationPrivacy,
                        onBack = { navController.popBackStack() }
                    )
                }

                // 17. SIM Settings
                composable(MessagesRoutes.SETTINGS_SIM) {
                    SimSettingsScreen(
                        preferences = uiState.preferences,
                        activeSims = uiState.activeSims,
                        onDefaultSimChange = mainViewModel::setDefaultSimSubscriptionId,
                        onDeliveryReportsChange = mainViewModel::setDeliveryReportsEnabled,
                        onBack = { navController.popBackStack() }
                    )
                }

                // 18. Backup & Restore
                composable(MessagesRoutes.SETTINGS_BACKUP) {
                    val backupVm: BackupViewModel = viewModel(
                        factory = BackupViewModel.Factory(container)
                    )
                    val backupState by backupVm.uiState.collectAsStateWithLifecycle()
                    BackupRestoreScreen(
                        uiState = backupState,
                        isDefaultSmsApp = uiState.permissionState.isDefaultSmsApp,
                        onExport = backupVm::exportBackup,
                        onImport = backupVm::importBackup,
                        onBack = { navController.popBackStack() }
                    )
                }

                    // 19. About Screen
                    composable(MessagesRoutes.SETTINGS_ABOUT) {
                        AboutScreen(onBack = { navController.popBackStack() })
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = isAppLocked,
            enter = EnterTransition.None,
            exit = fadeOut(tween(150))
        ) {
            val fragmentActivity = remember(context) { context.findFragmentActivity() }
            BackHandler(enabled = isAppLocked) {
                (fragmentActivity ?: (context as? Activity))?.moveTaskToBack(true)
            }
            val hasCustomPin = uiState.preferences.hasAppPin
            val canBiometric = remember(context, hasCustomPin) {
                if (hasCustomPin) {
                    AppLockHelper.canUseBiometric(context)
                } else {
                    AppLockHelper.canUseDeviceBiometricOrCredential(context)
                }
            }
            AppLockScreen(
                canUseBiometric = canBiometric && fragmentActivity != null,
                hasCustomPin = hasCustomPin,
                onTriggerBiometric = {
                    if (fragmentActivity != null) {
                        mainViewModel.setSystemAuthInProgress(true)
                        AppLockHelper.authenticate(
                            activity = fragmentActivity,
                            allowDeviceCredential = !hasCustomPin,
                            onSuccess = { mainViewModel.unlockApp() },
                            onCancel = { mainViewModel.setSystemAuthInProgress(false) },
                            onError = { msg ->
                                mainViewModel.setSystemAuthInProgress(false)
                                scope.launch { snackbarHostState.showSnackbar(msg) }
                            }
                        )
                    }
                },
                onVerifyPin = { pin -> mainViewModel.unlockWithPin(pin) },
                onFallbackUnlock = { mainViewModel.unlockApp() }
            )
        }
    }
}

private tailrec fun Context.findFragmentActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findFragmentActivity()
    else -> null
}
