package com.messages.app

import android.Manifest
import android.app.Application
import android.content.Context
import android.provider.Telephony
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.messages.app.core.common.BackupDocument
import com.messages.app.core.common.BackupMessageRecord
import com.messages.app.core.common.SmsBackupCrypto
import com.messages.app.core.common.SmsBackupSerializer
import com.messages.app.core.permissions.PermissionAndRoleHelper
import com.messages.app.core.ui.MessagesTheme
import com.messages.app.data.database.ConversationStateEntity
import com.messages.app.data.database.MessagesDatabase
import com.messages.app.data.database.ScheduledSmsEntity
import com.messages.app.data.sms.SimInfoProvider
import com.messages.app.data.sms.SystemSmsDataSource
import com.messages.app.domain.model.BlockedNumber
import com.messages.app.domain.model.Conversation
import com.messages.app.domain.model.DeliveryStatus
import com.messages.app.domain.model.MessageBoxType
import com.messages.app.domain.model.ScheduledSms
import com.messages.app.domain.model.ScheduledSmsStatus
import com.messages.app.domain.model.SmsMessage
import com.messages.app.domain.model.SpamRule
import com.messages.app.presentation.conversation.ConversationScreen
import com.messages.app.presentation.conversation.ConversationUiState
import com.messages.app.presentation.inbox.InboxScreen
import com.messages.app.presentation.main.MainUiState
import com.messages.app.presentation.settings.SettingsScreen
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
}
