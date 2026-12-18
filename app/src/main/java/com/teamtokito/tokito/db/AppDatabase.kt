package com.teamtokito.tokito.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.teamtokito.tokito.db.dao.*
import com.teamtokito.tokito.db.entities.*

@Database(
    entities = [
        CapturedEvent::class,
        Task::class,
        Reminder::class,
        NotificationEntity::class,
        Memory::class,
        AutomationHistory::class,
        ChatHistoryEntity::class,
        UserProfile::class,
        PersonalDocument::class,
        EmailAccountEntity::class,
        CachedEmailEntity::class
    ],
    // 5: documents table removed with the file finder feature
    // 6: personal_documents (encrypted ID document vault)
    // 7: multi-thread chat history + context token & model metadata
    // 8: reconcile prior v7 chat_history column sets idempotently
    // 9: email_accounts and cached_emails for multi-account on-device email
    // 10: spam / phishing verdict columns on cached_emails
    version = 10,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    // Legacy DAO (kept for backward compatibility)
    abstract fun eventDao(): CapturedEventDao

    // Everything else Tokito stores: tasks, memory, captured notifications, the action
    // log, chat, the profile, reminders and ID documents
    abstract fun taskDao(): TaskDao
    abstract fun memoryDao(): MemoryDao
    abstract fun notificationDao(): NotificationDao
    abstract fun automationHistoryDao(): AutomationHistoryDao
    abstract fun chatHistoryDao(): ChatHistoryDao
    abstract fun userProfileDao(): UserProfileDao
    abstract fun reminderDao(): ReminderDao
    abstract fun personalDocumentDao(): PersonalDocumentDao
    abstract fun emailDao(): EmailDao

    companion object {
        const val NAME = "tokito_database"
        const val VERSION = 10

        @Volatile
        private var INSTANCE: AppDatabase? = null

        /** Adds the document vault table without touching anyone's existing data. */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `personal_documents` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `kind` TEXT NOT NULL, " +
                        "`title` TEXT NOT NULL, `mimeType` TEXT NOT NULL, `fileName` TEXT NOT NULL, " +
                        "`pageCount` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `fieldsSealed` BLOB)"
                )
            }
        }

        /** Adds multi-thread and context-window columns to chat_history without losing saved chats. */
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `chat_history` ADD COLUMN `threadId` TEXT NOT NULL DEFAULT 'default-thread'")
                db.execSQL("ALTER TABLE `chat_history` ADD COLUMN `threadTitle` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `chat_history` ADD COLUMN `actionLabel` TEXT")
                db.execSQL("ALTER TABLE `chat_history` ADD COLUMN `routedModelBadge` TEXT")
                db.execSQL("ALTER TABLE `chat_history` ADD COLUMN `failed` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `chat_history` ADD COLUMN `promptTokens` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `chat_history` ADD COLUMN `contextMaxTokens` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `chat_history` ADD COLUMN `attachmentLabel` TEXT")
            }
        }

        /** Reconciles any missing chat_history columns when upgrading from either v7 schema. */
        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val existing = HashSet<String>()
                db.query("PRAGMA table_info(`chat_history`)").use { cursor ->
                    val nameIdx = cursor.getColumnIndex("name")
                    while (cursor.moveToNext()) {
                        if (nameIdx >= 0) existing += cursor.getString(nameIdx)
                    }
                }
                val columns = listOf(
                    "threadId" to "`threadId` TEXT NOT NULL DEFAULT 'default-thread'",
                    "threadTitle" to "`threadTitle` TEXT NOT NULL DEFAULT ''",
                    "actionLabel" to "`actionLabel` TEXT",
                    "routedModelBadge" to "`routedModelBadge` TEXT",
                    "failed" to "`failed` INTEGER NOT NULL DEFAULT 0",
                    "promptTokens" to "`promptTokens` INTEGER NOT NULL DEFAULT 0",
                    "contextMaxTokens" to "`contextMaxTokens` INTEGER NOT NULL DEFAULT 0",
                    "attachmentLabel" to "`attachmentLabel` TEXT"
                )
                for ((name, def) in columns) {
                    if (name !in existing) {
                        db.execSQL("ALTER TABLE `chat_history` ADD COLUMN $def")
                    }
                }
            }
        }

        /** Adds on-device email accounts and message cache tables (v8 -> v9). */
        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `email_accounts` (" +
                        "`id` TEXT NOT NULL PRIMARY KEY, " +
                        "`provider` TEXT NOT NULL, " +
                        "`emailAddress` TEXT NOT NULL, " +
                        "`displayName` TEXT NOT NULL, " +
                        "`addedAt` INTEGER NOT NULL, " +
                        "`lastSyncedAt` INTEGER NOT NULL, " +
                        "`syncError` TEXT)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `cached_emails` (" +
                        "`id` TEXT NOT NULL PRIMARY KEY, " +
                        "`accountId` TEXT NOT NULL, " +
                        "`provider` TEXT NOT NULL, " +
                        "`remoteId` TEXT NOT NULL, " +
                        "`threadId` TEXT NOT NULL, " +
                        "`folder` TEXT NOT NULL, " +
                        "`fromAddress` TEXT NOT NULL, " +
                        "`toAddresses` TEXT NOT NULL, " +
                        "`subject` TEXT NOT NULL, " +
                        "`snippet` TEXT NOT NULL, " +
                        "`bodyText` TEXT NOT NULL, " +
                        "`receivedAt` INTEGER NOT NULL, " +
                        "`isUnread` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_cached_emails_accountId_folder_receivedAt` " +
                        "ON `cached_emails` (`accountId`, `folder`, `receivedAt`)"
                )
            }
        }

        /** Adds the spam / phishing verdict to cached mail. */
        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `cached_emails` ADD COLUMN `threatLevel` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `cached_emails` ADD COLUMN `threatReasons` TEXT NOT NULL DEFAULT ''")
            }
        }

        /** Closes the open database, so a restore can replace its file. */
        fun closeForRestore() {
            synchronized(this) {
                INSTANCE?.close()
                INSTANCE = null
            }
        }

        /** Folds the write-ahead log into the main file so one file is the whole database. */
        fun checkpointWal(context: Context): java.io.File {
            val db = getDatabase(context)
            db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").use { it.moveToFirst() }
            return context.getDatabasePath(NAME)
        }

        /**
         * Swaps in the restored database in one rename, under the same lock as [getDatabase] so no
         * other thread can reopen the old file halfway. A failure leaves the old database in place.
         */
        fun replaceDatabaseFiles(context: Context, restored: java.io.File) = synchronized(this) {
            closeForRestore()
            val dbFile = context.getDatabasePath(NAME)
            val tmp = java.io.File(dbFile.path + ".restore.tmp") // same folder, so the rename is atomic
            try {
                restored.copyTo(tmp, overwrite = true)
                java.io.File(dbFile.path + "-wal").delete()
                java.io.File(dbFile.path + "-shm").delete()
                check(tmp.renameTo(dbFile)) { "Could not move the restored database into place" }
            } finally {
                tmp.delete()
            }
        }

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val app = context.applicationContext
                setAsideAncientDatabase(app)
                val builder = Room.databaseBuilder(app, AppDatabase::class.java, NAME)
                    .addMigrations(MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10)
                // false means the plain-to-encrypted conversion failed and the data is still plain:
                // open it as it is rather than lose it; the conversion is retried on the next start.
                if (DbEncryption.prepare(app)) {
                    builder.openHelperFactory(net.zetetic.database.sqlcipher.SupportOpenHelperFactory(DbEncryption.passphrase(app)))
                }
                val instance = builder.build()
                INSTANCE = instance
                instance
            }
        }

        /**
         * Versions 1-4 have no migration path. Rather than wipe them (what Room's fallback did), the
         * file is renamed beside the new database, so nothing is destroyed and a developer can still
         * recover it; Tokito then starts clean.
         */
        private fun setAsideAncientDatabase(context: Context) {
            val file = context.getDatabasePath(NAME)
            if (!file.exists() || !DbEncryption.isPlain(file)) return
            val version = runCatching { DbEncryption.plainUserVersion(file) }.getOrDefault(VERSION)
            if (version in 1..4) {
                file.renameTo(java.io.File(file.path + ".legacy-v$version"))
                java.io.File(file.path + "-wal").delete()
                java.io.File(file.path + "-shm").delete()
            }
        }
    }
}
