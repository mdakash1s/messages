package com.messages.app.domain.repository

import android.net.Uri
import com.messages.app.domain.model.AccentPalette
import com.messages.app.domain.model.BackupRestoreSummary
import com.messages.app.domain.model.BlockedNumber
import com.messages.app.domain.model.ContactInfo
import com.messages.app.domain.model.Conversation
import com.messages.app.domain.model.NotificationPrivacy
import com.messages.app.domain.model.ScheduledSms
import com.messages.app.domain.model.SimInfo
import com.messages.app.domain.model.SmsMessage
import com.messages.app.domain.model.SpamRule
import com.messages.app.domain.model.ThemeMode
import com.messages.app.domain.model.UserPreferences
import kotlinx.coroutines.flow.Flow

interface SmsRepository {
    fun observeConversations(): Flow<List<Conversation>>
    fun observeMessages(threadId: Long, addressFallback: String? = null): Flow<List<SmsMessage>>
    fun observeMessageById(messageId: Long): Flow<SmsMessage?>
    fun observeBlockedNumbers(): Flow<List<BlockedNumber>>
    fun observeSpamRules(): Flow<List<SpamRule>>
    fun observeScheduledMessages(): Flow<List<ScheduledSms>>
    fun getActiveSims(): List<SimInfo>
    fun refreshConversations() {}

    suspend fun searchConversationsAndMessages(query: String): Pair<List<Conversation>, List<SmsMessage>>
    suspend fun sendSms(address: String, body: String, subscriptionId: Int = -1): Result<Long>
    suspend fun retrySendSms(messageId: Long): Result<Unit>
    suspend fun markThreadAsRead(threadId: Long): Result<Unit>
    suspend fun deleteMessage(messageId: Long): Result<Unit>
    suspend fun deleteMessages(messageIds: Set<Long>): Result<Unit>
    suspend fun deleteConversation(threadId: Long): Result<Unit>

    suspend fun setArchived(threadId: Long, address: String, archived: Boolean)
    suspend fun setPinned(threadId: Long, address: String, pinned: Boolean)
    suspend fun setSpam(threadId: Long, address: String, isSpam: Boolean)

    suspend fun blockNumber(address: String, reason: String? = null)
    suspend fun unblockNumber(normalizedNumber: String)

    suspend fun addSpamRule(pattern: String, isRegex: Boolean, matchSender: Boolean, matchBody: Boolean)
    suspend fun toggleSpamRule(ruleId: Long, enabled: Boolean)
    suspend fun deleteSpamRule(ruleId: Long)

    suspend fun scheduleSms(scheduledSms: ScheduledSms): Long
    suspend fun updateScheduledSms(scheduledSms: ScheduledSms)
    suspend fun cancelScheduledSms(id: Long)
    suspend fun deleteScheduledSms(id: Long)
    suspend fun getPendingScheduledSms(): List<ScheduledSms>

    suspend fun getOrCreateThreadId(address: String): Long

    suspend fun exportBackup(destinationUri: Uri, passphrase: String?): Result<BackupRestoreSummary>
    suspend fun importBackup(sourceUri: Uri, passphrase: String?): Result<BackupRestoreSummary>
}

interface ContactsRepository {
    fun observeContacts(): Flow<List<ContactInfo>>
    suspend fun searchContacts(query: String): List<ContactInfo>
    suspend fun lookupContactByAddress(address: String): ContactInfo?
}

interface SettingsRepository {
    val preferences: Flow<UserPreferences>
    fun getCachedPreferences(): UserPreferences = UserPreferences()
    suspend fun setOnboardingCompleted(completed: Boolean)
    suspend fun setThemeMode(mode: ThemeMode)
    suspend fun setDynamicColorEnabled(enabled: Boolean)
    suspend fun setAmoledBlackEnabled(enabled: Boolean)
    suspend fun setAccentPalette(palette: AccentPalette)
    suspend fun setChatFontScale(scale: Float)
    suspend fun setDefaultSimSubscriptionId(subscriptionId: Int)
    suspend fun setNotificationsEnabled(enabled: Boolean)
    suspend fun setNotificationPrivacy(privacy: NotificationPrivacy)
    suspend fun setDeliveryReportsEnabled(enabled: Boolean)
    suspend fun setSpamFilterEnabled(enabled: Boolean)
    suspend fun setOtpAutoHighlightEnabled(enabled: Boolean)
    suspend fun setAppLockEnabled(enabled: Boolean)
    suspend fun setAppLockTimeoutSeconds(seconds: Int)
    suspend fun setAppPin(hash: String?, salt: String?)
    suspend fun setQuickReplyTemplates(templates: List<String>)
}
