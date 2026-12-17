package com.messages.app

import android.Manifest
import android.app.Application
import android.content.Context
import android.provider.Telephony
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.messages.app.core.common.AppLockHelper
import com.messages.app.core.common.BackupDocument
import com.messages.app.core.common.BackupMessageRecord
import com.messages.app.core.common.SmsBackupCrypto
import com.messages.app.core.common.SmsBackupSerializer
import com.messages.app.core.permissions.PermissionAndRoleHelper
import com.messages.app.core.ui.MessageLinkParser
import com.messages.app.core.ui.MessageLinkType
import com.messages.app.core.ui.MessagesTheme
import com.messages.app.data.database.CachedConversationEntity
import com.messages.app.data.database.ConversationStateEntity
import com.messages.app.data.database.MessagesDatabase
import com.messages.app.data.database.ScheduledSmsEntity
import com.messages.app.data.repository.UserPreferencesRepository
import com.messages.app.data.sms.SimInfoProvider
import com.messages.app.data.sms.SystemSmsDataSource
import com.messages.app.di.MessagesServiceLocator
import com.messages.app.domain.model.BlockedNumber
import com.messages.app.domain.model.Conversation
import com.messages.app.domain.model.DeliveryStatus
import com.messages.app.domain.model.MessageBoxType
import com.messages.app.domain.model.ScheduledSms
import com.messages.app.domain.model.ScheduledSmsStatus
import com.messages.app.domain.model.SmsMessage
import com.messages.app.domain.model.SpamRule
import com.messages.app.domain.model.UserPreferences
import com.messages.app.presentation.conversation.ConversationScreen
import com.messages.app.presentation.conversation.ConversationUiState
import com.messages.app.presentation.inbox.InboxScreen
import com.messages.app.presentation.lock.AppLockScreen
import com.messages.app.presentation.main.MainUiState
import com.messages.app.presentation.main.MainViewModel
import com.messages.app.presentation.settings.SettingsScreen
import com.messages.app.presentation.settings.ThemeSettingsScreen
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.fakes.RoboCursor

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MessagesRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `backup serializer roundtrips plain JSON backup document`() {
        val doc = BackupDocument(
            exportedAt = 1_700_000_000_000L,
            messages = listOf(
                BackupMessageRecord("+15551234567", "Hello world", 1_700_000_001_000L, true, true, 1)
            ),
            archivedAddresses = listOf("5551234567"),
            spamAddresses = emptyList(),
            blockedNumbers = listOf(BlockedNumber("+15559990000", "555-999-0000", "Telemarketer", 100L)),
            spamRules = listOf(SpamRule(pattern = "loan", isRegex = false)),
            scheduledMessages = listOf(
                ScheduledSms(
                    recipientAddress = "+15551234567",
                    recipientName = "Alice",
                    body = "Happy birthday!",
                    scheduledAtMillis = 1_800_000_000_000L
                )
            )
        )
        val json = SmsBackupSerializer.toJson(doc)
        val parsed = SmsBackupSerializer.fromJson(json)
        assertEquals(1, parsed.messages.size)
        assertEquals("Hello world", parsed.messages.first().body)
        assertEquals(listOf("5551234567"), parsed.archivedAddresses)
        assertEquals(1, parsed.blockedNumbers.size)
        assertEquals(1, parsed.spamRules.size)
        assertEquals("Happy birthday!", parsed.scheduledMessages.first().body)
    }

    @Test
    fun `backup crypto encrypts and decrypts with passphrase`() {
        val secret = "{\"messages\":[{\"body\":\"hello\"}]}"
        val encrypted = SmsBackupCrypto.encrypt(secret, "MsgSecret#2026")
        assertTrue(SmsBackupCrypto.isEncryptedEnvelope(encrypted))
        val decrypted = SmsBackupCrypto.decrypt(encrypted, "MsgSecret#2026")
        assertEquals(secret, decrypted)
    }

    @Test
    fun `room database persists archive state and scheduled sms`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, MessagesDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        try {
            db.conversationStateDao().upsert(
                ConversationStateEntity(
                    addressKey = "5551234567",
                    threadId = 42L,
                    isArchived = true,
                    isPinned = false,
                    isSpam = false
                )
            )
            val state = db.conversationStateDao().getByKey("5551234567")
            assertEquals(true, state?.isArchived)

            val schedId = db.scheduledSmsDao().insert(
                ScheduledSmsEntity(
                    recipientAddress = "+15551234567",
                    recipientName = "Bob",
                    body = "Meeting at 3pm",
                    scheduledAtMillis = 1_900_000_000_000L,
                    status = ScheduledSmsStatus.PENDING.name
                )
            )
            val pending = db.scheduledSmsDao().getPending()
            assertEquals(1, pending.size)
            assertEquals(schedId, pending.first().id)

            db.scheduledSmsDao().updateStatus(schedId, ScheduledSmsStatus.CANCELLED.name, null)
            assertEquals(0, db.scheduledSmsDao().getPending().size)
        } finally {
            db.close()
        }
    }

    @Test
    fun `permission helper accurately reflects granted runtime permissions`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val shadowApp = Shadows.shadowOf(app)

        assertFalse(PermissionAndRoleHelper.hasCoreSmsPermissions(app))

        shadowApp.grantPermissions(
            Manifest.permission.READ_SMS,
            Manifest.permission.SEND_SMS,
            Manifest.permission.RECEIVE_SMS
        )
        val snap = PermissionAndRoleHelper.snapshot(app)
        assertTrue(snap.hasCoreSmsPermissions)
    }

    @Test
    fun `system sms data source groups conversations from sms content provider`() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.READ_SMS)

        val cursor = RoboCursor().apply {
            setColumnNames(
                listOf(
                    Telephony.Sms._ID,
                    Telephony.Sms.THREAD_ID,
                    Telephony.Sms.ADDRESS,
                    Telephony.Sms.BODY,
                    Telephony.Sms.DATE,
                    Telephony.Sms.READ,
                    Telephony.Sms.TYPE
                )
            )
            setResults(
                arrayOf(
                    arrayOf<Any>(1L, 10L, "+15551112222", "Your OTP is 492817", 2000L, 0, Telephony.Sms.MESSAGE_TYPE_INBOX),
                    arrayOf<Any>(2L, 10L, "+15551112222", "Hi earlier", 1000L, 1, Telephony.Sms.MESSAGE_TYPE_SENT)
                )
            )
        }
        Shadows.shadowOf(app.contentResolver).setCursor(Telephony.Sms.CONTENT_URI, cursor)

        val dataSource = SystemSmsDataSource(app, SimInfoProvider(app))
        val conversations = dataSource.loadRawConversations()

        assertEquals(1, conversations.size)
        assertEquals(10L, conversations.first().threadId)
        assertEquals(2, conversations.first().messageCount)
        assertEquals(1, conversations.first().unreadCount)
        assertEquals("492817", conversations.first().detectedOtp)
    }

    @Test
    fun `system sms data source handles unsorted rows and missing thread ids`() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.READ_SMS)

        val cursor = RoboCursor().apply {
            setColumnNames(
                listOf(
                    Telephony.Sms._ID,
                    Telephony.Sms.THREAD_ID,
                    Telephony.Sms.ADDRESS,
                    Telephony.Sms.BODY,
                    Telephony.Sms.DATE,
                    Telephony.Sms.READ,
                    Telephony.Sms.TYPE
                )
            )
            setResults(
                arrayOf(
                    arrayOf<Any>(1L, 0L, "+8801712345678", "Older SMS", 1000L, 1, Telephony.Sms.MESSAGE_TYPE_INBOX),
                    arrayOf<Any>(2L, 0L, "+8801712345678", "Newest SMS", 3000L, 0, Telephony.Sms.MESSAGE_TYPE_INBOX),
                    arrayOf<Any>(3L, 55L, "+8801812345678", "Another thread", 2000L, 1, Telephony.Sms.MESSAGE_TYPE_SENT)
                )
            )
        }
        Shadows.shadowOf(app.contentResolver).setCursor(Telephony.Sms.CONTENT_URI, cursor)

        val dataSource = SystemSmsDataSource(app, SimInfoProvider(app))
        val conversations = dataSource.loadRawConversations()

        assertEquals(2, conversations.size)
        assertEquals("Newest SMS", conversations.first().latestBody)
        assertEquals(2, conversations.first().messageCount)
        assertEquals(1, conversations.first().unreadCount)
        assertEquals(55L, conversations[1].threadId)
    }

    @Test
    fun `inbox screen displays conversations and otp copy pill`() {
        val conv = Conversation(
            threadId = 7L,
            address = "MSG-AUTH",
            normalizedAddress = "MSG-AUTH",
            contactName = null,
            contactPhotoUri = null,
            snippet = "Your verification code is 654321",
            timestamp = System.currentTimeMillis(),
            unreadCount = 1,
            messageCount = 1,
            detectedOtp = "654321"
        )
        var openedConv: Conversation? = null
        var openedSettings = false
        var startedNewMessage = false

        composeRule.setContent {
            MessagesTheme(dynamicColor = false) {
                InboxScreen(
                    uiState = MainUiState(
                        isLoading = false,
                        inboxConversations = listOf(conv)
                    ),
                    onOpenConversation = { openedConv = it },
                    onNewMessage = { startedNewMessage = true },
                    onOpenSearch = {},
                    onOpenSettings = { openedSettings = true },
                    onRefreshRoleAndPermissions = {},
                    onDismissDefaultBanner = {},
                    onSelectSimFilter = {},
                    onToggleThreadSelection = {},
                    onClearSelection = {},
                    onArchiveSelected = {},
                    onDeleteSelected = {},
                    onArchiveConversation = {},
                    onPinConversation = {},
                    onMarkRead = {},
                    onReportSpam = {},
                    onDeleteConversation = {},
                    onShowMessage = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("MSG-AUTH").assertIsDisplayed()
        composeRule.onNodeWithTag("copy_otp_chip").assertIsDisplayed()
        composeRule.onNodeWithTag("inbox_new_message_fab").assertIsDisplayed().performClick()
        assertTrue(startedNewMessage)
        composeRule.onNodeWithTag("conversation_row_7").performClick()
        assertEquals(7L, openedConv?.threadId)

        composeRule.onNodeWithTag("inbox_overflow_button").performClick()
        composeRule.onNodeWithTag("inbox_menu_settings").performClick()
        assertTrue(openedSettings)
    }

    @Test
    fun `conversation screen renders incoming and outgoing bubbles`() {
        val msgs = listOf(
            SmsMessage(
                id = 1L,
                threadId = 5L,
                address = "+15551234567",
                normalizedAddress = "+15551234567",
                body = "Code: 881204",
                timestamp = 1_700_000_000_000L,
                isIncoming = true,
                isRead = true,
                boxType = MessageBoxType.INBOX,
                deliveryStatus = DeliveryStatus.NONE,
                detectedOtp = "881204"
            ),
            SmsMessage(
                id = 2L,
                threadId = 5L,
                address = "+15551234567",
                normalizedAddress = "+15551234567",
                body = "Got it, thanks!",
                timestamp = 1_700_000_010_000L,
                isIncoming = false,
                isRead = true,
                boxType = MessageBoxType.SENT,
                deliveryStatus = DeliveryStatus.DELIVERED
            )
        )

        composeRule.setContent {
            MessagesTheme(dynamicColor = false) {
                ConversationScreen(
                    uiState = ConversationUiState(
                        threadId = 5L,
                        address = "+15551234567",
                        messages = msgs
                    ),
                    onBack = {},
                    onDraftChange = {},
                    onSend = {},
                    onScheduleDraft = {},
                    onSelectSim = {},
                    onRetryMessage = {},
                    onDeleteMessage = {},
                    onDeleteSelectedMessages = {},
                    onDeleteConversation = {},
                    onArchiveConversation = {},
                    onReportSpamAndBlock = {},
                    onToggleBlock = {},
                    onToggleSearch = {},
                    onSearchQueryChange = {},
                    onToggleSelectMessage = {},
                    onClearMessageSelection = {},
                    onOpenMessageDetails = {},
                    onShowToast = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Code: 881204").assertIsDisplayed()
        composeRule.onNodeWithText("Got it, thanks!").assertIsDisplayed()
        composeRule.onNodeWithTag("copy_otp_chip").assertIsDisplayed()
    }

    @Test
    fun `settings screen shows archived scheduled and spam without permissions row`() {
        composeRule.setContent {
            MessagesTheme(dynamicColor = false) {
                SettingsScreen(
                    uiState = MainUiState(isLoading = false),
                    onOpenArchived = {},
                    onOpenScheduled = {},
                    onOpenSpamBlocked = {},
                    onOpenTheme = {},
                    onOpenNotifications = {},
                    onOpenSimSettings = {},
                    onOpenDefaultSmsRole = {},
                    onOpenBackupRestore = {},
                    onOpenAbout = {},
                    onToggleSpamFilter = {},
                    onToggleOtpHighlight = {},
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("settings_archived").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_scheduled").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_spam_blocked").assertIsDisplayed()
        composeRule.onNodeWithText("Permissions").assertDoesNotExist()
        composeRule.onNodeWithText("About Messages").assertDoesNotExist()
    }

    @Test
    fun `app skips recurring onboarding and launches directly without crash`() {
        assertTrue(com.messages.app.domain.model.UserPreferences().onboardingCompleted)
        val controller = org.robolectric.Robolectric.buildActivity(com.example.MainActivity::class.java)
            .create()
            .start()
            .resume()
        val activity = controller.get()
        assertFalse(activity.isFinishing)
    }

    @Test
    fun `app lock helper hashes and verifies 4 digit pin securely`() {
        val (hash, salt) = AppLockHelper.hashPin("4829")
        assertTrue(AppLockHelper.verifyPin("4829", hash, salt))
        assertFalse(AppLockHelper.verifyPin("0000", hash, salt))
        assertFalse(AppLockHelper.verifyPin("", hash, salt))
    }

    @Test
    fun `message link parser extracts url, email, phone, and otp without matching dates`() {
        val text = "OTP 739104 valid on 2026-12-15. Visit www.example.com/help, mail support@example.com or call +1 555-234-5678."
        val tokens = MessageLinkParser.extractLinks(text, detectedOtp = "739104")

        val otp = tokens.firstOrNull { it.type == MessageLinkType.OTP }
        val url = tokens.firstOrNull { it.type == MessageLinkType.URL }
        val email = tokens.firstOrNull { it.type == MessageLinkType.EMAIL }
        val phone = tokens.firstOrNull { it.type == MessageLinkType.PHONE }

        assertEquals("739104", otp?.resolvedTarget)
        assertEquals("https://www.example.com/help", url?.resolvedTarget)
        assertEquals("mailto:support@example.com", email?.resolvedTarget)
        assertEquals("tel:+15552345678", phone?.resolvedTarget)
        assertFalse(tokens.any { it.value.contains("2026-12-15") })
    }

    @Test
    fun `theme settings screen renders amoled toggle and font size slider`() {
        var amoledToggled = false
        composeRule.setContent {
            MessagesTheme(dynamicColor = false) {
                ThemeSettingsScreen(
                    preferences = UserPreferences(amoledBlackEnabled = false, chatFontScale = 1.0f),
                    onThemeModeChange = {},
                    onDynamicColorChange = {},
                    onAccentChange = {},
                    onBack = {},
                    onAmoledBlackChange = { amoledToggled = it },
                    onChatFontScaleChange = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("amoled_black_switch")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeRule.waitForIdle()
        assertTrue(amoledToggled)
        composeRule.onNodeWithTag("chat_font_size_slider")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun `app lock screen verifies 4 digit pin via keypad`() {
        var unlocked = false
        composeRule.setContent {
            MessagesTheme(dynamicColor = false) {
                AppLockScreen(
                    canUseBiometric = false,
                    hasCustomPin = true,
                    onTriggerBiometric = {},
                    onVerifyPin = { pin ->
                        val ok = pin == "1234"
                        if (ok) unlocked = true
                        ok
                    },
                    onFallbackUnlock = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("pin_key_1").performClick()
        composeRule.onNodeWithTag("pin_key_2").performClick()
        composeRule.onNodeWithTag("pin_key_3").performClick()
        composeRule.onNodeWithTag("pin_key_4").performClick()
        composeRule.waitForIdle()
        assertTrue(unlocked)
    }

    @Test
    fun `conversation quick reply tray opens and inserts template`() {
        var drafted by androidx.compose.runtime.mutableStateOf("")
        composeRule.setContent {
            MessagesTheme(dynamicColor = false) {
                ConversationScreen(
                    uiState = ConversationUiState(
                        threadId = 9L,
                        address = "+15550001111",
                        draftText = drafted
                    ),
                    onBack = {},
                    onDraftChange = { drafted = it },
                    onSend = {},
                    onScheduleDraft = {},
                    onSelectSim = {},
                    onRetryMessage = {},
                    onDeleteMessage = {},
                    onDeleteSelectedMessages = {},
                    onDeleteConversation = {},
                    onArchiveConversation = {},
                    onReportSpamAndBlock = {},
                    onToggleBlock = {},
                    onToggleSearch = {},
                    onSearchQueryChange = {},
                    onToggleSelectMessage = {},
                    onClearMessageSelection = {},
                    onOpenMessageDetails = {},
                    onShowToast = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("composer_quick_replies_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("quick_reply_emoji_tray").assertIsDisplayed()
        composeRule.onNodeWithTag("quick_reply_chip_0")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeRule.waitForIdle()
        assertTrue("Expected drafted to be non-empty but was '$drafted'", drafted.isNotEmpty())
    }

    @Test
    fun `cached conversation dao persists and atomically replaces cached threads`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, MessagesDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val first = CachedConversationEntity(
                threadId = 100L,
                address = "+15550101010",
                normalizedAddress = "+15550101010",
                contactName = "Alice",
                contactPhotoUri = null,
                snippet = "Cached hello",
                timestamp = 2000L,
                unreadCount = 1,
                messageCount = 3,
                isArchived = false,
                isPinned = true,
                isSpam = false,
                isBlocked = false,
                lastSubscriptionId = 1,
                detectedOtp = null
            )
            db.cachedConversationDao().replaceAll(listOf(first))
            assertEquals(1, db.cachedConversationDao().getAll().size)
            assertEquals("Cached hello", db.cachedConversationDao().getAll().first().snippet)

            val replacement = first.copy(threadId = 101L, snippet = "Updated thread")
            db.cachedConversationDao().replaceAll(listOf(replacement))
            val updated = db.cachedConversationDao().getAll()
            assertEquals(1, updated.size)
            assertEquals(101L, updated.first().threadId)
            assertEquals("Updated thread", updated.first().snippet)
        } finally {
            db.close()
        }
    }

    @Test
    fun `startup preferences cache and MainViewModel lock lifecycle handle re-entry without black lock trap`() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val prefsRepo = UserPreferencesRepository(app)
        val (hash, salt) = AppLockHelper.hashPin("2468")
        prefsRepo.setAppPin(hash, salt)
        prefsRepo.setAppLockEnabled(true)
        prefsRepo.setAmoledBlackEnabled(true)

        val cached = prefsRepo.getCachedPreferences()
        assertTrue(cached.appLockEnabled)
        assertTrue(cached.amoledBlackEnabled)
        assertTrue(cached.hasAppPin)

        val container = MessagesServiceLocator.getContainer(app)
        val vm = MainViewModel(app, container.smsRepository, prefsRepo)

        // Starts locked synchronously without blank screen wait
        assertTrue(vm.isPreferencesLoaded.value)
        assertTrue(vm.isAppLocked.value)

        // Simulated system biometric prompt background/foreground cycle must NOT break unlock
        vm.setSystemAuthInProgress(true)
        vm.onAppBackgrounded()
        vm.unlockApp()
        assertFalse(vm.isAppLocked.value)

        // Normal background -> foreground locks again immediately when timeout is 0
        vm.onAppBackgrounded()
        vm.onAppForegrounded()
        assertTrue(vm.isAppLocked.value)

        // Custom PIN unlocks immediately
        assertFalse(vm.unlockWithPin("0000"))
        assertTrue(vm.isAppLocked.value)
        assertTrue(vm.unlockWithPin("2468"))
        assertFalse(vm.isAppLocked.value)

        prefsRepo.setAppLockEnabled(false)
        prefsRepo.setAppPin(null, null)
    }
}
