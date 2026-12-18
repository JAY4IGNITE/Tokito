package com.teamtokito.tokito.email

import android.content.Context
import com.teamtokito.tokito.TokitoApp
import com.teamtokito.tokito.db.AppDatabase
import com.teamtokito.tokito.security.ThreatVectorClassifier
import com.teamtokito.tokito.db.entities.CachedEmailEntity
import com.teamtokito.tokito.db.entities.EmailAccountEntity
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

/**
 * Coordinates direct-from-device multi-account Gmail sync, read, draft, send, and delete,
 * backed by Room cache and Tink [EmailTokenStore]. Zero mail data touches any cloud AI.
 */
object EmailRepository {

    private val syncMutex = Mutex()
    private val gmailClient = GmailRestClient()

    fun clientFor(provider: EmailProvider): EmailProviderClient = when (provider) {
        EmailProvider.GMAIL -> gmailClient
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
            com.teamtokito.tokito.security.ThreatHostList.ensureLoaded(context)
            val known = dao.idsInFolder(account.id, folder.name).toHashSet()
            val app = context.applicationContext as? TokitoApp
            val classifier = app?.threatVectorClassifier
            val entities = remote.map { m ->
                // Only mail from other people is judged; drafts and sent mail are the user's own.
                val verdict = if (folder == EmailFolder.INBOX) {
                    val scam = classifier?.evaluate(m.subject + "\n" + m.bodyText.take(1500))
                        ?.takeIf { it.isThreat }?.category?.let(::scamLabel)
                    val injection = app?.promptInjectionGuard?.isDisclosureRisk(m.subject + "\n" + m.bodyText.take(2000))?.isBlocked == true
                    EmailThreatScanner.scan(m.fromAddress, m.subject, m.bodyText, m.links, m.authFailed, scam, injection)
                } else EmailThreatScanner.Verdict(EmailThreatScanner.SAFE, emptyList())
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
                    isUnread = m.isUnread,
                    threatLevel = verdict.level,
                    threatReasons = verdict.reasons.joinToString("\n")
                )
            }
            dao.replaceFolder(account.id, folder.name, entities)
            dao.upsertAccount(account.copy(lastSyncedAt = System.currentTimeMillis(), syncError = null))
            // Alert once per message: only mail this phone had not cached before, and only recent
            // mail, so connecting an account does not replay old phishing as a burst of alerts.
            if (folder == EmailFolder.INBOX) {
                val fresh = System.currentTimeMillis() - 48 * 3_600_000L
                val newUnread = entities.filter { it.id !in known && it.isUnread && it.receivedAt > fresh }
                newUnread.filter { it.threatLevel == EmailThreatScanner.DANGER }
                    .take(5)
                    .forEach { EmailThreatNotifier.alert(context, it) }
                EmailDeadlineExtractor.extractAndScheduleDeadlines(
                    context = context,
                    provider = provider,
                    newSafeUnreadMessages = newUnread.filter { it.threatLevel != EmailThreatScanner.DANGER }
                )
            }
            Result.success(entities.size)
        } catch (e: Exception) {
            dao.upsertAccount(account.copy(syncError = e.message ?: "Sync failed"))
            Result.failure(e)
        }
    }

    private fun isSupported(provider: String) = EmailProvider.entries.any { it.name == provider }

    /**
     * Removes accounts of a provider this build no longer supports (Outlook was dropped), with their
     * tokens and cached mail, so nothing tries to sync them and the stored sign-in is not left behind.
     */
    suspend fun purgeUnsupportedAccounts(context: Context) {
        val dao = AppDatabase.getDatabase(context).emailDao()
        dao.getAccountsSync().filterNot { isSupported(it.provider) }.forEach { acc ->
            EmailTokenStore.deleteTokens(context, acc.id)
            dao.deleteAllEmailsForAccount(acc.id)
            dao.deleteAccountById(acc.id)
        }
    }

    suspend fun syncAllAccounts(context: Context, folder: EmailFolder = EmailFolder.INBOX): Pair<Int, List<String>> {
        val accounts = AppDatabase.getDatabase(context).emailDao().getAccountsSync().filter { isSupported(it.provider) }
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

    private val address = Regex("^[^\\s@<>,;]+@[^\\s@<>,;]+\\.[^\\s@<>,;]{2,}$")

    /** True when every comma or semicolon separated recipient looks like an address. */
    fun recipientsValid(to: String): Boolean {
        val parts = to.split(',', ';').map { it.trim().substringAfter('<').substringBefore('>') }.filter { it.isNotEmpty() }
        return parts.isNotEmpty() && parts.all { address.matches(it) }
    }

    suspend fun sendEmail(context: Context, accountId: String, req: EmailComposeRequest): Result<Unit> = runCatching {
        require(recipientsValid(req.to)) { "\"${req.to}\" doesn't look like an email address." }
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

    /** Moves a flagged message to the provider's spam folder and drops it from the local inbox. */
    suspend fun reportSpam(context: Context, cachedEmail: CachedEmailEntity): Result<Unit> = runCatching {
        val provider = EmailProvider.valueOf(cachedEmail.provider)
        val token = EmailOAuthManager.ensureFreshAccessToken(context, cachedEmail.accountId, provider)
            ?: error("Reconnect the account first.")
        clientFor(provider).markSpam(token, cachedEmail.remoteId)
        AppDatabase.getDatabase(context).emailDao().deleteEmailById(cachedEmail.id)
    }

    private fun scamLabel(category: String): String = when (category) {
        ThreatVectorClassifier.CATEGORY_DIGITAL_ARREST -> "a digital-arrest scam"
        ThreatVectorClassifier.CATEGORY_ELECTRICITY_DISCONNECTION -> "an electricity-disconnection fraud"
        ThreatVectorClassifier.CATEGORY_PART_TIME_JOB_FRAUD -> "a part-time job scam"
        ThreatVectorClassifier.CATEGORY_MALICIOUS_APK_UPDATE -> "a fake banking-app update"
        ThreatVectorClassifier.CATEGORY_PARCEL_FINE -> "a fake parcel or police-fine scam"
        ThreatVectorClassifier.CATEGORY_LOTTERY_PRIZE -> "a lottery or prize scam"
        ThreatVectorClassifier.CATEGORY_UPI_REFUND -> "a fake UPI refund scam"
        else -> "a pressure or threat scam"
    }

    suspend fun disconnectAccount(context: Context, accountId: String) {
        AppDatabase.getDatabase(context).emailDao().getAccountById(accountId)?.let { EmailOAuthManager.revoke(context, accountId, EmailProvider.valueOf(it.provider)) }
        EmailTokenStore.deleteTokens(context, accountId)
        val dao = AppDatabase.getDatabase(context).emailDao()
        dao.deleteAllEmailsForAccount(accountId)
        dao.deleteAccountById(accountId)
        runCatching { EmailSyncWorker.refresh(context) }
    }
}
