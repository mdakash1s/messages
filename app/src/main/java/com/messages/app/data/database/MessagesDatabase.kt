package com.messages.app.data.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ConversationStateEntity::class,
        BlockedNumberEntity::class,
        SpamRuleEntity::class,
        ScheduledSmsEntity::class,
        MessageStatusOverlayEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class MessagesDatabase : RoomDatabase() {
    abstract fun conversationStateDao(): ConversationStateDao
    abstract fun blockedNumberDao(): BlockedNumberDao
    abstract fun spamRuleDao(): SpamRuleDao
    abstract fun scheduledSmsDao(): ScheduledSmsDao
    abstract fun messageStatusOverlayDao(): MessageStatusOverlayDao

    companion object {
        @Volatile
        private var instance: MessagesDatabase? = null

        fun getInstance(context: Context): MessagesDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    MessagesDatabase::class.java,
                    "messages.db"
                ).build().also { instance = it }
            }
    }
}
