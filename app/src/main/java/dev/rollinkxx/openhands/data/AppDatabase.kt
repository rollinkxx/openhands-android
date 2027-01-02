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

/**
 * v3 -> v4: scopes the cached conversation list to an account. The old cache is dropped instead
 * of guessed into an account: it is rebuilt from the server on the next load, and no text the
 * user typed lives in this table. Queued and pending messages keep their conversation id keys;
 * conversation ids are unique across accounts, so they never mix.
 */
private val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("DROP TABLE IF EXISTS `cached_conversations`")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `cached_conversations` (" +
                "`id` TEXT NOT NULL, " +
                "`accountId` TEXT NOT NULL, " +
                "`title` TEXT, " +
                "`repository` TEXT, " +
                "`branch` TEXT, " +
                "`sandboxStatus` TEXT NOT NULL, " +
                "`executionStatus` TEXT, " +
                "`updatedAt` TEXT NOT NULL, " +
                "`cachedAt` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`, `accountId`))",
        )
    }
}

/** v4 -> v5: adds agent-network missions and their worker rows; old data is kept. */
private val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `missions` (" +
                "`id` TEXT NOT NULL, `accountId` TEXT NOT NULL, " +
                "`sourceConversationId` TEXT NOT NULL, `sourceTitle` TEXT, `sandboxId` TEXT, " +
                "`goal` TEXT NOT NULL, `status` TEXT NOT NULL, `mergeConversationId` TEXT, " +
                "`createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`, `accountId`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `mission_workers` (" +
                "`id` TEXT NOT NULL, `accountId` TEXT NOT NULL, `missionId` TEXT NOT NULL, " +
                "`position` INTEGER NOT NULL, `role` TEXT NOT NULL, `title` TEXT NOT NULL, " +
                "`prompt` TEXT NOT NULL, `conversationId` TEXT, `stage` TEXT NOT NULL, " +
                "`detail` TEXT, `updatedAt` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`, `accountId`))",
        )
    }
}

/** v5 -> v6: adds the verification conversation and its verdict to missions; old data is kept. */
private val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `missions` ADD COLUMN `verifyConversationId` TEXT")
        db.execSQL("ALTER TABLE `missions` ADD COLUMN `verifyVerdict` TEXT")
    }
}

/** v6 -> v7: adds the per-worker workspace choice; old rows default to a new workspace. */
private val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `mission_workers` ADD COLUMN `workspace` TEXT NOT NULL DEFAULT 'new'")
    }
}

@Database(
    entities = [CachedConversation::class, QueuedMessage::class, PendingQueueRow::class, Mission::class, MissionWorker::class],
    version = 7,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun conversationDao(): ConversationDao
    abstract fun queuedMessageDao(): QueuedMessageDao
    abstract fun pendingQueueRowDao(): PendingQueueRowDao
    abstract fun missionDao(): MissionDao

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
                    .addMigrations(MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7)
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { instance = it }
            }
    }
}
