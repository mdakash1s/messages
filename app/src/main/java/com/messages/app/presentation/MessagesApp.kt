package com.messages.app.presentation

import android.Manifest
import android.app.Application
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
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
import kotlinx.coroutines.launch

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

    // Refresh permission and default SMS status whenever the app resumes
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                mainViewModel.refreshPermissionsAndSims()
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
            val tid = if (target.threadId > 0) target.threadId else container.smsRepository.getOrCreateThreadId(addr)
            navController.navigate(MessagesRoutes.conversation(tid, addr)) {
                launchSingleTop = true
            }
            onConsumeDeepLink()
        }
    }

    val contactsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        mainViewModel.refreshPermissionsAndSims()
    }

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
                startDestination = MessagesRoutes.SPLASH
            ) {
                // 1. Splash
                composable(MessagesRoutes.SPLASH) {
                    SplashScreen(
                        onboardingCompleted = uiState.preferences.onboardingCompleted,
                        onNavigateNext = { dest ->
                            val route = if (dest == "onboarding") MessagesRoutes.ONBOARDING else MessagesRoutes.INBOX
                            navController.navigate(route) {
                                popUpTo(MessagesRoutes.SPLASH) { inclusive = true }
                            }
                        }
                    )
                }

                // 2. Onboarding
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
                            navController.navigate(MessagesRoutes.conversation(conv.threadId, conv.address))
                        },
                        onNewMessage = { navController.navigate(MessagesRoutes.NEW_MESSAGE) },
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
                        onArchiveConversation = { mainViewModel.archiveConversation(it, true) },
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
                        navArgument("address") { type = NavType.StringType }
                    )
                ) { entry ->
                    val threadId = entry.arguments?.getLong("threadId") ?: -1L
                    val address = Uri.decode(entry.arguments?.getString("address").orEmpty())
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
                        }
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
                                val tid = contactsVm.resolveThreadId(addr)
                                navController.navigate(MessagesRoutes.conversation(tid, addr)) {
                                    popUpTo(MessagesRoutes.NEW_MESSAGE) { inclusive = true }
                                }
                            }
                        },
                        onRequestContactsPermission = {
                            contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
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
                                val tid = contactsVm.resolveThreadId(contact.phoneNumber)
                                navController.navigate(MessagesRoutes.conversation(tid, contact.phoneNumber)) {
                                    popUpTo(MessagesRoutes.NEW_MESSAGE) { inclusive = true }
                                }
                            }
                        },
                        onUnknownNumberPicked = { number ->
                            scope.launch {
                                val tid = contactsVm.resolveThreadId(number)
                                navController.navigate(MessagesRoutes.conversation(tid, number)) {
                                    popUpTo(MessagesRoutes.NEW_MESSAGE) { inclusive = true }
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
                                val resolved = if (tid > 0) tid else searchVm.resolveThreadId(addr)
                                navController.navigate(MessagesRoutes.conversation(resolved, addr))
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
                        onBack = { navController.popBackStack() }
                    )
                }

                // 15. Theme Settings
                composable(MessagesRoutes.SETTINGS_THEME) {
                    ThemeSettingsScreen(
                        preferences = uiState.preferences,
                        onThemeModeChange = mainViewModel::setThemeMode,
                        onDynamicColorChange = mainViewModel::setDynamicColorEnabled,
                        onAccentChange = mainViewModel::setAccentPalette,
                        onBack = { navController.popBackStack() }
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
}
