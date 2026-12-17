package com.messages.app

import android.Manifest
import android.app.Application
import android.provider.ContactsContract
import android.provider.Telephony
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.MainActivity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.fakes.RoboCursor

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [24, 36])
class MainActivityLaunchRobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `main activity launches and navigates to settings without crashing`() {
        composeRule.waitUntil(timeoutMillis = 5_000) {
            runCatching {
                composeRule.onNodeWithTag("inbox_search_bar").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }
        composeRule.onNodeWithTag("inbox_new_message_fab").assertIsDisplayed()
        composeRule.onNodeWithTag("inbox_overflow_button").performClick()
        composeRule.onNodeWithTag("inbox_menu_settings").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_archived").assertIsDisplayed()
    }

    @Test
    fun `clicking start chat fab opens new message screen without crashing`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).grantPermissions(
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.READ_SMS,
            Manifest.permission.SEND_SMS,
            Manifest.permission.RECEIVE_SMS
        )
        val contactsCursor = RoboCursor().apply {
            setColumnNames(
                listOf(
                    ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
                    ContactsContract.CommonDataKinds.Phone.NUMBER,
                    ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI,
                    ContactsContract.CommonDataKinds.Phone.TYPE
                )
            )
            setResults(
                arrayOf(
                    arrayOf<Any>(1L, "Alice", "+8801711111111", "", ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE),
                    arrayOf<Any>(1L, "Alice", "01711111111", "", ContactsContract.CommonDataKinds.Phone.TYPE_HOME),
                    arrayOf<Any>(2L, "Bob", "+8801822222222", "", ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE)
                )
            )
        }
        Shadows.shadowOf(app.contentResolver).setCursor(ContactsContract.CommonDataKinds.Phone.CONTENT_URI, contactsCursor)

        composeRule.waitUntil(timeoutMillis = 5_000) {
            runCatching {
                composeRule.onNodeWithTag("inbox_new_message_fab").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }

        composeRule.onNodeWithTag("inbox_new_message_fab").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("new_message_recipient_input").assertIsDisplayed()
        composeRule.onNodeWithTag("new_message_recipient_input").performTextInput("+8801933333333")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("new_message_send_to_number").assertIsDisplayed().performClick()

        composeRule.waitUntil(timeoutMillis = 5_000) {
            runCatching {
                composeRule.onNodeWithTag("message_composer_input").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }
    }

    @Test
    fun `clicking contact in start chat opens conversation without crashing`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).grantPermissions(
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.READ_SMS,
            Manifest.permission.SEND_SMS,
            Manifest.permission.RECEIVE_SMS
        )
        val contactsCursor = RoboCursor().apply {
            setColumnNames(
                listOf(
                    ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
                    ContactsContract.CommonDataKinds.Phone.NUMBER,
                    ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI,
                    ContactsContract.CommonDataKinds.Phone.TYPE
                )
            )
            setResults(
                arrayOf(
                    arrayOf<Any>(1L, "Alice", "+8801711111111", "", ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE),
                    arrayOf<Any>(1L, "Alice", "01711111111", "", ContactsContract.CommonDataKinds.Phone.TYPE_HOME),
                    arrayOf<Any>(2L, "Bob", "+8801822222222", "", ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE)
                )
            )
        }
        Shadows.shadowOf(app.contentResolver).setCursor(ContactsContract.CommonDataKinds.Phone.CONTENT_URI, contactsCursor)

        composeRule.waitUntil(timeoutMillis = 5_000) {
            runCatching {
                composeRule.onNodeWithTag("inbox_new_message_fab").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }

        composeRule.onNodeWithTag("inbox_new_message_fab").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            runCatching {
                composeRule.onAllNodesWithText("Alice").fetchSemanticsNodes().isNotEmpty()
            }.getOrDefault(false)
        }

        composeRule.onAllNodesWithText("Alice")[0].performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            runCatching {
                composeRule.onNodeWithTag("message_composer_input").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }
    }

    @Test
    fun `inbox displays sms access banner when sms permission is not granted`() {
        composeRule.waitUntil(timeoutMillis = 5_000) {
            runCatching {
                composeRule.onNodeWithTag("banner_sms_access_set_default_button").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }
        composeRule.onNodeWithTag("banner_sms_access_grant_button").assertIsDisplayed()
    }
}
