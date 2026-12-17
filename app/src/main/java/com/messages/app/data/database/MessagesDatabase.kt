package com.messages.app.data.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ConversationStateEntity::class,
        BlockedNumberEntity::class,
        SpamRuleEntity::class,
        ScheduledSmsEntity::class,
        MessageStatusOverlayEntity::class,
        CachedConversationEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class MessagesDatabase : RoomDatabase() {
    abstract fun conversationStateDao(): ConversationStateDao
    abstract fun blockedNumberDao(): BlockedNumberDao
    abstract fun spamRuleDao(): SpamRuleDao
    abstract fun scheduledSmsDao(): ScheduledSmsDao
    abstract fun messageStatusOverlayDao(): MessageStatusOverlayDao
    abstract fun cachedConversationDao(): CachedConversationDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `cached_conversations` (
                        `threadId` INTEGER NOT NULL,
                        `address` TEXT NOT NULL,
                        `normalizedAddress` TEXT NOT NULL,
                        `contactName` TEXT,
                        `contactPhotoUri` TEXT,
                        `snippet` TEXT NOT NULL,
                        `timestamp` INTEGER NOT NULL,
                        `unreadCount` INTEGER NOT NULL,
                        `messageCount` INTEGER NOT NULL,
                        `isArchived` INTEGER NOT NULL,
                        `isPinned` INTEGER NOT NULL,
                        `isSpam` INTEGER NOT NULL,
                        `isBlocked` INTEGER NOT NULL,
                        `lastSubscriptionId` INTEGER NOT NULL,
                        `detectedOtp` TEXT,
                        PRIMARY KEY(`threadId`)
                    )
                    """.trimIndent()
                )
            }
        }

        @Volatile
        private var instance: MessagesDatabase? = null

        fun getInstance(context: Context): MessagesDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    MessagesDatabase::class.java,
                    "messages.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { instance = it }
            }
    }
}
