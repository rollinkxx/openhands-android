package dev.rollinkxx.openhands.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** v2 -> v3: adds the queue of messages the server accepted but has not delivered yet. */
private val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `pending_messages` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`conversationId` TEXT NOT NULL, " +
                "`text` TEXT NOT NULL, " +
                "`baselineUserCount` INTEGER NOT NULL, " +
                "`createdAt` INTEGER NOT NULL)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_pending_messages_conversationId_createdAt` " +
                "ON `pending_messages` (`conversationId`, `createdAt`)",
        )
    }
}

@Database(
    entities = [CachedConversation::class, QueuedMessage::class, PendingQueueRow::class],
    version = 3,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun conversationDao(): ConversationDao
    abstract fun queuedMessageDao(): QueuedMessageDao
    abstract fun pendingQueueRowDao(): PendingQueueRowDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "openhands.db",
                )
                    // Adding a table must not wipe the queue that has not been sent yet.
                    .addMigrations(MIGRATION_2_3)
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { instance = it }
            }
    }
}
