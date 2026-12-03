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
        PersonalDocument::class
    ],
    // 5: documents table removed with the file finder feature
    // 6: personal_documents (encrypted ID document vault)
    version = 6,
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

    companion object {
        const val NAME = "tokito_database"
        const val VERSION = 6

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

        fun replaceDatabaseFiles(context: Context, dbBytes: ByteArray) {
            closeForRestore()
            val dbFile = context.getDatabasePath(NAME)
            java.io.File(dbFile.path + "-wal").delete()
            java.io.File(dbFile.path + "-shm").delete()
            dbFile.writeBytes(dbBytes)
        }

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    NAME
                )
                .addMigrations(MIGRATION_5_6)
                // Only for schema jumps with no migration path (development builds).
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
