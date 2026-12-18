package com.teamtokito.tokito.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.teamtokito.tokito.db.entities.CachedEmailEntity
import com.teamtokito.tokito.db.entities.EmailAccountEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface EmailDao {

    @Query("SELECT * FROM email_accounts ORDER BY addedAt ASC")
    fun observeAccounts(): Flow<List<EmailAccountEntity>>

    @Query("SELECT * FROM email_accounts ORDER BY addedAt ASC")
    suspend fun getAccountsSync(): List<EmailAccountEntity>

    @Query("SELECT * FROM email_accounts WHERE id = :accountId LIMIT 1")
    suspend fun getAccountById(accountId: String): EmailAccountEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAccount(account: EmailAccountEntity)

    @Query("DELETE FROM email_accounts WHERE id = :accountId")
    suspend fun deleteAccountById(accountId: String)

    @Query("SELECT * FROM cached_emails WHERE folder = :folder ORDER BY receivedAt DESC")
    fun observeEmailsAllAccounts(folder: String): Flow<List<CachedEmailEntity>>

    @Query("SELECT * FROM cached_emails WHERE accountId = :accountId AND folder = :folder ORDER BY receivedAt DESC")
    fun observeEmailsByAccount(accountId: String, folder: String): Flow<List<CachedEmailEntity>>

    @Query("SELECT * FROM cached_emails WHERE folder = :folder ORDER BY receivedAt DESC LIMIT :limit")
    suspend fun getRecentEmailsSync(folder: String = "INBOX", limit: Int = 50): List<CachedEmailEntity>

    @Query("SELECT * FROM cached_emails WHERE accountId = :accountId AND folder = :folder ORDER BY receivedAt DESC LIMIT :limit")
    suspend fun getRecentEmailsForAccountSync(accountId: String, folder: String = "INBOX", limit: Int = 50): List<CachedEmailEntity>

    @Query("SELECT * FROM cached_emails WHERE id = :id LIMIT 1")
    suspend fun getEmailById(id: String): CachedEmailEntity?

    @Query("SELECT COUNT(*) FROM cached_emails WHERE folder = 'INBOX' AND isUnread = 1")
    fun observeUnreadCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM email_accounts")
    fun observeAccountCount(): Flow<Int>

    @Query("SELECT id FROM cached_emails WHERE accountId = :accountId AND folder = :folder")
    suspend fun idsInFolder(accountId: String, folder: String): List<String>

    /** One transaction, so observers never see the folder empty between the delete and the insert. */
    @Transaction
    suspend fun replaceFolder(accountId: String, folder: String, emails: List<CachedEmailEntity>) {
        deleteFolderForAccount(accountId, folder)
        upsertEmails(emails)
    }

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEmails(emails: List<CachedEmailEntity>)

    @Query("DELETE FROM cached_emails WHERE id = :id")
    suspend fun deleteEmailById(id: String)

    @Query("DELETE FROM cached_emails WHERE accountId = :accountId AND folder = :folder")
    suspend fun deleteFolderForAccount(accountId: String, folder: String)

    @Query("DELETE FROM cached_emails WHERE accountId = :accountId")
    suspend fun deleteAllEmailsForAccount(accountId: String)
}
