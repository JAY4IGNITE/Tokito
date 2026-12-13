package com.teamtokito.tokito.email

import android.content.Context
import com.teamtokito.tokito.db.AppDatabase
import com.teamtokito.tokito.db.entities.CachedEmailEntity
import com.teamtokito.tokito.db.entities.EmailAccountEntity
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

/**
 * Coordinates direct-from-device multi-account Gmail & Outlook sync, read, draft, send, and delete,
 * backed by Room cache and Tink [EmailTokenStore]. Zero mail data touches any cloud AI.
 */
object EmailRepository {

    private val syncMutex = Mutex()
    private val gmailClient = GmailRestClient()
    private val outlookClient = OutlookGraphClient()

    fun clientFor(provider: EmailProvider): EmailProviderClient = when (provider) {
        EmailProvider.GMAIL -> gmailClient
        EmailProvider.OUTLOOK -> outlookClient
    }

    suspend fun completeAccountConnection(
        context: Context,
        provider: EmailProvider,
        tokens: EmailTokens
    ): Result<String> = runCatching {
        val client = clientFor(provider)
        val profile = client.fetchProfile(tokens.accessToken)
        val dao = AppDatabase.getDatabase(context).emailDao()
        val existing = dao.getAccountsSync().firstOrNull {
            it.provider == provider.name && it.emailAddress.equals(profile.emailAddress, ignoreCase = true)
        }
        val accountId = existing?.id ?: UUID.randomUUID().toString()
        EmailTokenStore.saveTokens(context, accountId, tokens)
        dao.upsertAccount(
            EmailAccountEntity(
                id = accountId,
                provider = provider.name,
                emailAddress = profile.emailAddress,
                displayName = profile.displayName,
                addedAt = existing?.addedAt ?: System.currentTimeMillis(),
                lastSyncedAt = 0L,
                syncError = null
            )
        )
        syncAccountFolder(context, accountId, EmailFolder.INBOX)
        profile.emailAddress
    }

    suspend fun syncAccountFolder(
        context: Context,
        accountId: String,
        folder: EmailFolder = EmailFolder.INBOX,
        maxResults: Int = 20
    ): Result<Int> = syncMutex.withLock {
        val dao = AppDatabase.getDatabase(context).emailDao()
        val account = dao.getAccountById(accountId)
            ?: return@withLock Result.failure(IllegalArgumentException("Email account not found."))
        val provider = EmailProvider.valueOf(account.provider)
        val token = EmailOAuthManager.ensureFreshAccessToken(context, accountId, provider)
            ?: run {
                val msg = "Session expired — reconnect ${account.emailAddress}."
                dao.upsertAccount(account.copy(syncError = msg))
                return@withLock Result.failure(IllegalStateException(msg))
            }

        return@withLock try {
            val remote = clientFor(provider).listMessages(token, folder, maxResults)
            val entities = remote.map { m ->
                CachedEmailEntity(
                    id = "${account.id}:${m.remoteId}",
                    accountId = account.id,
                    provider = provider.name,
                    remoteId = m.remoteId,
                    threadId = m.threadId,
                    folder = m.folder.name,
                    fromAddress = m.fromAddress,
                    toAddresses = m.toAddresses,
                    subject = m.subject,
                    snippet = m.snippet,
                    bodyText = m.bodyText,
                    receivedAt = m.receivedAt,
                    isUnread = m.isUnread
                )
            }
            dao.deleteFolderForAccount(account.id, folder.name)
            dao.upsertEmails(entities)
            dao.upsertAccount(account.copy(lastSyncedAt = System.currentTimeMillis(), syncError = null))
            Result.success(entities.size)
        } catch (e: Exception) {
            dao.upsertAccount(account.copy(syncError = e.message ?: "Sync failed"))
            Result.failure(e)
        }
    }

    suspend fun syncAllAccounts(context: Context, folder: EmailFolder = EmailFolder.INBOX): Pair<Int, List<String>> {
        val accounts = AppDatabase.getDatabase(context).emailDao().getAccountsSync()
        var total = 0
        val errors = mutableListOf<String>()
        for (acc in accounts) {
            val res = syncAccountFolder(context, acc.id, folder)
            res.onSuccess { total += it }.onFailure { errors += "${acc.emailAddress}: ${it.message}" }
        }
        return total to errors
    }

    suspend fun createDraft(context: Context, accountId: String, req: EmailComposeRequest): Result<Unit> = runCatching {
        val dao = AppDatabase.getDatabase(context).emailDao()
        val account = dao.getAccountById(accountId) ?: error("Email account not found.")
        val provider = EmailProvider.valueOf(account.provider)
        val token = EmailOAuthManager.ensureFreshAccessToken(context, accountId, provider)
            ?: error("Reconnect ${account.emailAddress} to save draft.")
        clientFor(provider).createDraft(token, req)
        syncAccountFolder(context, accountId, EmailFolder.DRAFTS)
    }

    suspend fun sendEmail(context: Context, accountId: String, req: EmailComposeRequest): Result<Unit> = runCatching {
        val dao = AppDatabase.getDatabase(context).emailDao()
        val account = dao.getAccountById(accountId) ?: error("Email account not found.")
        val provider = EmailProvider.valueOf(account.provider)
        val token = EmailOAuthManager.ensureFreshAccessToken(context, accountId, provider)
            ?: error("Reconnect ${account.emailAddress} to send mail.")
        clientFor(provider).sendMessage(token, req)
        syncAccountFolder(context, accountId, EmailFolder.SENT)
    }

    suspend fun deleteEmail(context: Context, cachedEmail: CachedEmailEntity): Result<Unit> = runCatching {
        val dao = AppDatabase.getDatabase(context).emailDao()
        val provider = EmailProvider.valueOf(cachedEmail.provider)
        val token = EmailOAuthManager.ensureFreshAccessToken(context, cachedEmail.accountId, provider)
            ?: error("Reconnect account before deleting.")
        clientFor(provider).deleteMessage(token, cachedEmail.remoteId)
        dao.deleteEmailById(cachedEmail.id)
    }

    suspend fun disconnectAccount(context: Context, accountId: String) {
        EmailTokenStore.deleteTokens(context, accountId)
        val dao = AppDatabase.getDatabase(context).emailDao()
        dao.deleteAllEmailsForAccount(accountId)
        dao.deleteAccountById(accountId)
    }
}
