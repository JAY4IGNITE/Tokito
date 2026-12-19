package com.teamtokito.tokito.sync

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import com.teamtokito.tokito.R
import com.teamtokito.tokito.ui.T
import com.teamtokito.tokito.security.AuditLog
import com.teamtokito.tokito.security.RateLimiter
import com.teamtokito.tokito.security.Vault
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.net.InetSocketAddress
import java.net.Socket
import java.security.SecureRandom

data class SyncEvent(val ts: Long, val action: String, val domain: String, val source: String)

/**
 * Threat sync with the paired laptop agent, with no cloud in between. The phone and the laptop trade
 * blocked domains over the local network; every message is AES-256-GCM sealed with the key from the pairing QR.
 * State (pairing, blocklist, history) lives in the Vault and stays out of backups.
 */
object ThreatSync {
    private const val FILE = "session_sync"
    private val limiter = RateLimiter(30, 60_000)
    private val random = SecureRandom()

    @Volatile private var pairing: Pairing? = null
    @Volatile private var blocked: Set<String> = emptySet()
    @Volatile private var history: List<SyncEvent> = emptyList()
    @Volatile private var loaded = false

    /** Changes made here that the laptop has not confirmed yet. A reply that predates them must not undo them. */
    private val pendingBlock = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val pendingUnblock = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val pendingSeen = java.util.concurrent.ConcurrentLinkedQueue<JSONObject>()

    /** Tells the laptop dashboard a risky site was met. Only the site name and the level go; never the link or the message. */
    fun noteSeen(context: Context, host: String, danger: Boolean) {
        ensureLoaded(context)
        if (pairing == null || cleanDomain(host) == null) return
        pendingSeen.add(JSONObject().put("ts", System.currentTimeMillis()).put("domain", host).put("level", if (danger) "danger" else "caution"))
        while (pendingSeen.size > 100) pendingSeen.poll()
    }

    @Synchronized
    private fun ensureLoaded(context: Context) {
        if (loaded) return
        loaded = true
        val root = runCatching { JSONObject(String(Vault.read(context, FILE) ?: return)) }.getOrNull() ?: return
        pairing = root.optString("pairing").takeIf { it.isNotEmpty() }?.let(Pairing::parse)
        blocked = root.optJSONArray("blocked")?.let { a -> (0 until a.length()).map { a.getString(it) }.toSet() } ?: emptySet()
        history = root.optJSONArray("history")?.let { a ->
            (0 until a.length()).map { a.getJSONObject(it).let { o -> SyncEvent(o.getLong("ts"), o.getString("action"), o.getString("domain"), o.getString("source")) } }
        } ?: emptyList()
    }

    @Synchronized
    private fun persist(context: Context) {
        val root = JSONObject()
            .put("pairing", pairing?.toJson() ?: "")
            .put("blocked", JSONArray(blocked.sorted()))
            .put("history", JSONArray(history.takeLast(200).map { JSONObject().put("ts", it.ts).put("action", it.action).put("domain", it.domain).put("source", it.source) }))
        Vault.write(context, FILE, root.toString().toByteArray())
    }

    fun pairedWith(context: Context): String? { ensureLoaded(context); return pairing?.name }
    fun blockedDomains(context: Context): List<String> { ensureLoaded(context); return blocked.sorted() }
    fun history(context: Context): List<SyncEvent> { ensureLoaded(context); return history.asReversed() }

    /** True when [host] (or a parent domain) is on the blocklist. Cheap enough for every link check. */
    fun isBlocked(context: Context, host: String): Boolean {
        ensureLoaded(context)
        if (blocked.isEmpty()) return false
        val h = host.lowercase().removePrefix("www.")
        return generateSequence(h) { it.substringAfter('.', "").takeIf { rest -> rest.contains('.') } }.any { it in blocked }
    }

    fun pair(context: Context, code: String): Boolean {
        ensureLoaded(context)
        val p = Pairing.parse(code) ?: return false
        pairing = p
        lastHost = null
        pendingBlock.addAll(blocked) // what you blocked before pairing goes to the laptop; the laptop's list comes back too
        persist(context)
        AuditLog.record(context, "sync.pair", "ok", p.pairId)
        ThreatSyncWorker.refresh(context)
        return true
    }

    fun unpair(context: Context) {
        ensureLoaded(context)
        pairing = null
        persist(context)
        AuditLog.record(context, "sync.unpair", "ok", "")
        ThreatSyncWorker.refresh(context)
    }

    private fun addHistory(action: String, domain: String, source: String) {
        history = (history + SyncEvent(System.currentTimeMillis(), action, domain, source)).takeLast(200)
    }

    /** Blocks on this phone at once, then tells the laptop if one is paired. */
    suspend fun block(context: Context, rawDomain: String): Result<Unit> {
        ensureLoaded(context)
        val d = cleanDomain(rawDomain) ?: return Result.failure(IllegalArgumentException("That is not a domain name."))
        blocked = blocked + d
        pendingUnblock.remove(d); pendingBlock.add(d)
        addHistory("block", d, "phone")
        persist(context)
        AuditLog.record(context, "blocklist.add", "ok", d)
        return if (pairing != null) sync(context, listOf(d), emptyList()).map { } else Result.success(Unit)
    }

    suspend fun unblock(context: Context, rawDomain: String): Result<Unit> {
        ensureLoaded(context)
        val d = cleanDomain(rawDomain) ?: return Result.failure(IllegalArgumentException("That is not a domain name."))
        blocked = blocked - d
        pendingBlock.remove(d); pendingUnblock.add(d)
        addHistory("unblock", d, "phone")
        persist(context)
        AuditLog.record(context, "blocklist.remove", "ok", d)
        return if (pairing != null) sync(context, emptyList(), listOf(d)).map { } else Result.success(Unit)
    }

    /** One round trip: send our changes, take the laptop's blocklist and history. Returns the number of domains now blocked. */
    suspend fun sync(context: Context, block: List<String> = emptyList(), unblock: List<String> = emptyList()): Result<Int> = withContext(Dispatchers.IO) {
        ensureLoaded(context)
        val p = pairing ?: return@withContext Result.failure(IllegalStateException("Not paired with a laptop yet."))
        val wait = limiter.check("sync")
        if (wait > 0) return@withContext Result.failure(IllegalStateException("Too many syncs. Try again in $wait seconds."))
        runCatching {
            val sendBlock = (block + pendingBlock).distinct()
            val sendUnblock = (unblock + pendingUnblock).distinct()
            val sendSeen = pendingSeen.toList()
            val msg = JSONObject().put("ts", System.currentTimeMillis()).put("nonce", ByteArray(12).also(random::nextBytes).joinToString("") { "%02x".format(it) })
                .put("block", JSONArray(sendBlock)).put("unblock", JSONArray(sendUnblock)).put("seen", JSONArray(sendSeen)).toString()
            val body = JSONObject().put("pairId", p.pairId).put("data", SyncCrypto.seal(p.key, msg, p.pairId)).toString()
            // Known addresses first, all at once and the one that worked last time in front; the slower
            // network search only runs when none of them answers (the laptop may have a new address).
            val known = (listOf(lastHost).filterNotNull() + p.hosts).distinct()
            var attempt = tryHosts(known, p, body)
            if (attempt.reply == null) {
                val found = discover(context, p.pairId).filter { it !in known }
                if (found.isNotEmpty()) attempt = tryHosts(found, p, body).let { if (it.reply != null) it else attempt }
            }
            val (host, reply) = attempt.host to attempt.reply
            if (reply == null) {
                AuditLog.record(context, "sync", "failed", "")
                throw java.io.IOException(attempt.problem(p.port))
            }
            lastHost = host
            val data = JSONObject(reply).optString("data").takeIf { it.isNotEmpty() } ?: error(T.s(R.string.sy_refused))
            val r = JSONObject(SyncCrypto.open(p.key, data, p.pairId))
            pendingBlock.removeAll(sendBlock.toSet()); pendingUnblock.removeAll(sendUnblock.toSet()); pendingSeen.removeAll(sendSeen.toSet())
            applyReply(context, r)
            AuditLog.record(context, "sync", "ok", host)
            blocked.size
        }
    }

    @Volatile private var lastHost: String? = null

    private class Attempt(val host: String, val reply: String?, val errors: Map<String, Throwable>) {
        /** What to tell the user, in the order of what is most likely wrong. */
        fun problem(port: Int): String {
            val e = errors.values
            val hosts = errors.keys.joinToString(", ")
            return when {
                e.any { it is SyncRefused && it.code == "clock" } -> T.s(R.string.sy_clock)
                e.any { it is SyncRefused && (it.code == "pair" || it.code == "key") } -> T.s(R.string.sy_pair)
                e.any { it is SyncRefused && it.status == 429 } -> T.s(R.string.sy_rate)
                e.any { it is java.net.ConnectException } -> T.s(R.string.sy_refused_port, hosts, port)
                else -> T.s(R.string.sy_unreachable, hosts, port)
            }
        }
    }

    private class SyncRefused(val status: Int, val code: String) : java.io.IOException("refused $status $code")

    /** Asks every address at once and takes the first that answers. */
    private fun tryHosts(hosts: List<String>, p: Pairing, body: String): Attempt {
        if (hosts.isEmpty()) return Attempt("", null, emptyMap())
        val pool = java.util.concurrent.Executors.newFixedThreadPool(hosts.size)
        val done = java.util.concurrent.ExecutorCompletionService<Pair<String, Result<String>>>(pool)
        try {
            hosts.forEach { h -> done.submit { h to runCatching { post(h, p.port, body) } } }
            val errors = LinkedHashMap<String, Throwable>()
            repeat(hosts.size) {
                val (h, r) = done.take().get()
                r.onSuccess { return Attempt(h, it, errors) }.onFailure { errors[h] = it }
            }
            return Attempt("", null, errors)
        } finally { pool.shutdownNow() }
    }

    private fun applyReply(context: Context, r: JSONObject) {
        val list = r.getJSONArray("blocklist")
        // The laptop's list, plus what we changed since that request went out.
        val remote = ((0 until list.length()).mapNotNull { cleanDomain(list.getString(it)) }.toSet() + pendingBlock) - pendingUnblock
        for (d in remote - blocked) addHistory("block", d, "laptop")
        for (d in blocked - remote) addHistory("unblock", d, "laptop")
        blocked = remote
        persist(context)
    }

    /** Plain HTTP/1.1 over a socket: the body is already end-to-end encrypted, so cleartext HTTP policy isn't needed. */
    private fun post(host: String, port: Int, body: String): String {
        Socket().use { s ->
            s.connect(InetSocketAddress(host, port), 2500)
            s.soTimeout = 5000
            val bytes = body.toByteArray()
            s.getOutputStream().apply {
                write("POST /sync HTTP/1.1\r\nHost: $host\r\nContent-Type: application/json\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray())
                write(bytes); flush()
            }
            val raw = s.getInputStream().readBytes().toString(Charsets.UTF_8)
            val status = raw.substringBefore("\r\n").split(' ').getOrNull(1)?.toIntOrNull() ?: 0
            val headers = raw.substringBefore("\r\n\r\n").lowercase()
            var payload = raw.substringAfter("\r\n\r\n", "")
            if ("transfer-encoding: chunked" in headers) payload = dechunk(payload)
            if (status !in 200..299) throw SyncRefused(status, runCatching { JSONObject(payload).optString("code") }.getOrDefault(""))
            return payload
        }
    }

    /** Joins an HTTP chunked body back into plain text (a proxy or another agent build may send one). */
    internal fun dechunk(body: String): String {
        val out = StringBuilder()
        var i = 0
        while (i < body.length) {
            val eol = body.indexOf("\r\n", i).takeIf { it >= 0 } ?: break
            val size = body.substring(i, eol).substringBefore(";").trim().toIntOrNull(16) ?: break
            if (size == 0) break
            out.append(body, eol + 2, minOf(body.length, eol + 2 + size))
            i = eol + 2 + size + 2
        }
        return out.toString()
    }

    /** Finds the agent on the local network by its mDNS name, in case the laptop's address changed. */
    private suspend fun discover(context: Context, pairId: String): List<String> = withContext(Dispatchers.Main) {
        val nsd = context.applicationContext.getSystemService(Context.NSD_SERVICE) as? NsdManager ?: return@withContext emptyList()
        val found = CompletableDeferred<List<String>>()
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(t: String) {}
            override fun onStartDiscoveryFailed(t: String, c: Int) { found.complete(emptyList()) }
            override fun onStopDiscoveryFailed(t: String, c: Int) {}
            override fun onDiscoveryStopped(t: String) {}
            override fun onServiceLost(s: NsdServiceInfo) {}
            @Suppress("DEPRECATION")
            override fun onServiceFound(s: NsdServiceInfo) {
                nsd.resolveService(s, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(i: NsdServiceInfo, c: Int) {}
                    override fun onServiceResolved(i: NsdServiceInfo) {
                        val id = i.attributes["id"]?.toString(Charsets.UTF_8)
                        val ip = i.host?.hostAddress
                        if (id == pairId && ip != null && !ip.contains(':')) found.complete(listOf(ip))
                    }
                })
            }
        }
        val result = runCatching {
            nsd.discoverServices("_tokito._tcp", NsdManager.PROTOCOL_DNS_SD, listener)
            withTimeoutOrNull(2500) { found.await() } ?: emptyList()
        }.getOrDefault(emptyList())
        runCatching { nsd.stopServiceDiscovery(listener) }
        result
    }

    private val DOMAIN = Regex("""^(?=.{1,253}$)(?!-)([a-z0-9-]{1,63}(?<!-)\.)+[a-z]{2,63}$""")

    /** A clean lower-case domain from a domain or URL, or null for anything else (same rule as the agent). */
    fun cleanDomain(input: String): String? {
        var d = input.trim().lowercase().removePrefix("https://").removePrefix("http://").split('/', '?', '#')[0].trimEnd('.')
        if (d.startsWith("www.")) d = d.removePrefix("www.")
        return d.takeIf { DOMAIN.matches(it) && it != "localhost" }
    }
}
