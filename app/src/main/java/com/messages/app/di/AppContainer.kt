package com.messages.app.di

import android.content.Context
import com.messages.app.data.contacts.ContactsDataSource
import com.messages.app.data.database.MessagesDatabase
import com.messages.app.data.repository.SmsRepositoryImpl
import com.messages.app.data.repository.UserPreferencesRepository
import com.messages.app.data.sms.ScheduledSmsScheduler
import com.messages.app.data.sms.SimInfoProvider
import com.messages.app.data.sms.SystemSmsDataSource
import com.messages.app.domain.repository.ContactsRepository
import com.messages.app.domain.repository.SettingsRepository

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: MessagesDatabase by lazy { MessagesDatabase.getInstance(appContext) }
    val simInfoProvider: SimInfoProvider by lazy { SimInfoProvider(appContext) }
    val systemSmsDataSource: SystemSmsDataSource by lazy {
        SystemSmsDataSource(appContext, simInfoProvider)
    }
    val contactsDataSource: ContactsDataSource by lazy { ContactsDataSource(appContext) }
    val contactsRepository: ContactsRepository get() = contactsDataSource
    val settingsRepository: SettingsRepository by lazy { UserPreferencesRepository(appContext) }
    val scheduledSmsScheduler: ScheduledSmsScheduler by lazy { ScheduledSmsScheduler(appContext) }
    val smsRepository: SmsRepositoryImpl by lazy {
        SmsRepositoryImpl(
            context = appContext,
            database = database,
            systemSmsDataSource = systemSmsDataSource,
            contactsDataSource = contactsDataSource,
            simInfoProvider = simInfoProvider,
            scheduler = scheduledSmsScheduler,
            settingsRepository = settingsRepository
        )
    }
}

object MessagesServiceLocator {
    @Volatile
    private var container: AppContainer? = null

    fun getContainer(context: Context): AppContainer =
        container ?: synchronized(this) {
            container ?: AppContainer(context).also { container = it }
        }
}
