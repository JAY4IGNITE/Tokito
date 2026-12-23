package com.teamtokito.tokito.sync

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import com.teamtokito.tokito.security.AuditLog
import com.teamtokito.tokito.security.RateLimiter
import com.teamtokito.tokito.security.Vault
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.net.IDN
import java.net.InetSocketAddress
import java.net.Socket
import java.util.Base64
import java.util.UUID

/** A row of the sync history: what moved, which way, whether it took, and how long the laptop needed. */
data class SyncEvent(
    val id: String, val ts: Long, val direction: String, val peerName: String, val kind: String, val value: String,
    val action: String, val status: String, val latencyMs: Long, val reason: String
)

/** One blocked (or unblocked) domain or signature. The newest (lamport, origin) per kind+value wins. */
data class ThreatItem(
    val id: String, val kind: String, val value: String, val action: String, val severity: String, val source: String,
    val createdAt: Long, val lamport: Long, val origin: String
) {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("kind", kind).put("value", value).put("action", action).put("severity", severity)
        .put("source", source).put("created_at", createdAt).put("lamport", lamport).put("origin_device", origin)
    val key get() = "$kind:$value"

    companion object {
        /** Null unless every field is present and the value is valid for its kind (same rules as the agent). */
        fun parse(o: JSONObject): ThreatItem? = runCatching {
            val kind = o.getString("kind")
            val value = when (kind) {
                "domain" -> ThreatSync.cleanDomain(o.getString("value"))
                "signature" -> o.getString("value").lowercase().takeIf { Regex("[0-9a-f]{64}").matches(it) }
                else -> null
            } ?: return null
            val action = o.getString("action").takeIf { it == "add" || it == "remove" } ?: return null
            ThreatItem(UUID.fromString(o.getString("id")).toString(), kind, value, action, o.optString("severity", "high"), o.optString("source", "").take(40),
                o.getLong("created_at"), o.getLong("lamport"), o.getString("origin_device"))
        }.getOrNull()
    }
}

/**
 * Threat sync with the paired laptop agent, with no cloud in between. After a QR pairing (one-time secret, public keys exchanged)
 * every message is an XChaCha20-Poly1305 envelope signed with Ed25519. State lives in the Vault and stays out of backups.
 */
object ThreatSync {
    private const val FILE = "session_sync"
    private const val SERVICE_TYPE = "_tokito._tcp" // what the agent announces over mDNS
    private const val SYNCS_PER_WINDOW = 30
    private const val SYNC_WINDOW_MS = 60_000L
    private const val CONNECT_TIMEOUT_MS = 3_000
    private const val READ_TIMEOUT_MS = 5_000
    private const val DISCOVERY_TIMEOUT_MS = 2_500L
    private const val MAX_HISTORY = 200
    private const val MAX_DEVICE_NAME = 40
    private const val MAX_RESPONSE_BYTES = 1024 * 1024
    private val limiter = RateLimiter(SYNCS_PER_WINDOW, SYNC_WINDOW_MS)

    @Volatile private var loaded = false
    private var me: SyncCrypto.Identity? = null
    private var peer: Peer? = null
    private val items = LinkedHashMap<String, ThreatItem>()
    private val outbox = ArrayList<ThreatItem>() // our changes the laptop has not acknowledged yet
    @Volatile private var history: List<SyncEvent> = emptyList()
    private var lamport = 0L
    private var cursor = 0L
    private var seq = 0L
    private var peerSeq = 0L
    private var lastSyncAt = 0L
    private var lastHost: String? = null
    @Volatile private var blocked: Set<String> = emptySet()

    private fun b64(b: ByteArray) = Base64.getEncoder().encodeToString(b)
    private fun unb64(s: String) = Base64.getDecoder().decode(s)

    // Saved state can come from an older version with other fields. It is read at every app start, so an
    // entry that no longer parses is dropped, never thrown.
    internal fun identityFrom(o: JSONObject?): SyncCrypto.Identity? = o?.let {
        runCatching { SyncCrypto.Identity(it.getString("id"), unb64(it.getString("edPk")), unb64(it.getString("edSk")), unb64(it.getString("xPk")), unb64(it.getString("xSk"))) }.getOrNull()
    }

    internal fun historyFrom(a: JSONArray?): List<SyncEvent> = (0 until (a?.length() ?: 0)).mapNotNull { i ->
        runCatching {
            val o = a!!.getJSONObject(i)
            SyncEvent(o.getString("id"), o.getLong("ts"), o.getString("dir"), o.getString("peer"), o.getString("kind"), o.getString("value"), o.getString("action"), o.getString("status"), o.getLong("ms"), o.getString("reason"))
        }.getOrNull()
    }

    @Synchronized
    private fun ensureLoaded(context: Context) {
        if (loaded) return
        loaded = true
        val root = runCatching { JSONObject(String(Vault.read(context, FILE) ?: return)) }.getOrNull() ?: return
        me = identityFrom(root.optJSONObject("me"))
        // A pairing is useless without our own keys, so both go together and the user pairs again.
        peer = root.optJSONObject("peer")?.takeIf { me != null }?.let { runCatching { Peer.fromJson(it) }.getOrNull() }
        root.optJSONArray("items")?.let { a -> for (i in 0 until a.length()) a.optJSONObject(i)?.let { o -> ThreatItem.parse(o) }?.let { items[it.key] = it } }
        root.optJSONArray("outbox")?.let { a -> for (i in 0 until a.length()) a.optJSONObject(i)?.let { o -> ThreatItem.parse(o) }?.let(outbox::add) }
        history = historyFrom(root.optJSONArray("history"))
        lamport = root.optLong("lamport"); cursor = root.optLong("cursor"); seq = root.optLong("seq"); peerSeq = root.optLong("peerSeq")
        lastSyncAt = root.optLong("lastSyncAt"); lastHost = root.optString("lastHost").takeIf { it.isNotBlank() }
        recompute()
    }

    private fun recompute() { blocked = items.values.filter { it.kind == "domain" && it.action == "add" }.map { it.value }.toSet() }

    @Synchronized
    private fun persist(context: Context) {
        val root = JSONObject().put("lamport", lamport).put("cursor", cursor).put("seq", seq).put("peerSeq", peerSeq)
            .put("lastSyncAt", lastSyncAt)
            .put("items", JSONArray(items.values.map { it.toJson() })).put("outbox", JSONArray(outbox.map { it.toJson() }))
            .put("history", JSONArray(history.takeLast(MAX_HISTORY).map { JSONObject().put("id", it.id).put("ts", it.ts).put("dir", it.direction).put("peer", it.peerName).put("kind", it.kind).put("value", it.value).put("action", it.action).put("status", it.status).put("ms", it.latencyMs).put("reason", it.reason) }))
        lastHost?.let { root.put("lastHost", it) }
        me?.let { root.put("me", JSONObject().put("id", it.deviceId).put("edPk", b64(it.edPk)).put("edSk", b64(it.edSk)).put("xPk", b64(it.xPk)).put("xSk", b64(it.xSk))) }
        peer?.let { root.put("peer", it.toJson()) }
        Vault.write(context, FILE, root.toString().toByteArray())
    }

    fun pairedWith(context: Context): String? { ensureLoaded(context); return peer?.name }
    fun lastSyncTime(context: Context): Long { ensureLoaded(context); return lastSyncAt }
    fun lastConnectedHost(context: Context): String? { ensureLoaded(context); return lastHost ?: peer?.hosts?.firstOrNull() }
    fun peerPort(context: Context): Int? { ensureLoaded(context); return peer?.port }
    fun blockedDomains(context: Context): List<String> { ensureLoaded(context); return blocked.sorted() }
    fun history(context: Context): List<SyncEvent> { ensureLoaded(context); return history.asReversed() }
    /** This phone's fingerprint and the laptop's, to compare with the laptop's screen. Null until paired. */
    fun fingerprints(context: Context): Pair<String, String>? { ensureLoaded(context); val m = me ?: return null; val p = peer ?: return null; return SyncCrypto.fingerprint(m.edPk, m.xPk) to p.fingerprint }

    /** True when [host] (or a parent domain) is on the blocklist. Cheap enough for every link check. */
    fun isBlocked(context: Context, host: String): Boolean {
        ensureLoaded(context)
        if (blocked.isEmpty()) return false
        val h = host.lowercase().removePrefix("www.")
        return generateSequence(h) { it.substringAfter('.', "").takeIf { rest -> rest.contains('.') } }.any { it in blocked }
    }

    private fun addHistory(e: SyncEvent) { history = (history + e).takeLast(MAX_HISTORY) }
    private fun row(direction: String, peerName: String, i: ThreatItem?, status: String, ms: Long, reason: String, kind: String = i?.kind ?: "") =
        SyncEvent(UUID.randomUUID().toString().take(8), System.currentTimeMillis(), direction, peerName, kind, i?.value ?: "", i?.action ?: "", status, ms, reason)

    /** Records a flagged host encountered locally in sync history (domain and risk level only; never URL paths or message text). */
    fun noteSeen(context: Context, host: String, danger: Boolean) {
        ensureLoaded(context)
        val clean = cleanDomain(host) ?: return
        val level = if (danger) "danger" else "caution"
        synchronized(this) {
            addHistory(SyncEvent(UUID.randomUUID().toString().take(8), System.currentTimeMillis(), "local", peer?.name ?: "this phone", "seen", clean, level, "observed", 0L, ""))
        }
        persist(context)
    }

    private class AgentRejected(message: String) : IllegalStateException(message)

    /** Pairs with the laptop whose QR [code] was scanned: proves we hold its one-time secret, checks it holds it too. Returns the laptop's fingerprint. */
    suspend fun pair(context: Context, code: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            ensureLoaded(context)
            val q = Pairing.parse(code) ?: error("That is not a Tokito pairing code.")
            val id = synchronized(this@ThreatSync) { me ?: SyncCrypto.newIdentity().also { me = it } }
            val body = JSONObject().put("device_id", id.deviceId).put("name", Build.MODEL.orEmpty().ifBlank { Build.DEVICE }.take(MAX_DEVICE_NAME))
                .put("ed25519_pubkey", b64(id.edPk)).put("x25519_pubkey", b64(id.xPk))
                .put("proof", SyncCrypto.proof(q.secret, "pair", id.deviceId, b64(id.edPk), b64(id.xPk), q.deviceId)).toString()
            var last: Exception? = null
            // Try advertised Wi-Fi addresses first; fall back to mDNS only if none respond.
            val attempt: suspend (String) -> String? = { host ->
                try {
                    val (status, text) = post(host, q.port, "/pair", body)
                    when (status) {
                        429 -> throw AgentRejected("Too many pairing attempts. Wait a minute and try again.")
                        403 -> throw AgentRejected("Pairing code expired or already used. Generate a new code on the laptop and try again within 2 minutes.")
                        !in 200..299 -> throw AgentRejected("The laptop refused to pair (HTTP $status). Start pairing again on the laptop.")
                    }
                    if (status != 201) throw AgentRejected("The laptop refused to pair. Start pairing again on the laptop and scan within two minutes.")
                    if (JSONObject(text).optString("ack") != SyncCrypto.proof(q.secret, "ack", q.deviceId, id.deviceId)) {
                        throw AgentRejected("The laptop could not prove it is the one that showed the code.")
                    }
                    val promoted = (listOf(host) + q.hosts).distinct()
                    val newPeer = Peer(q.deviceId, q.name, q.edPk, q.xPk, promoted, q.port)
                    synchronized(this@ThreatSync) {
                        peer = newPeer
                        peerSeq = 0
                        cursor = 0
                        lastHost = host
                        persist(context)
                    }
                    ThreatSyncWorker.refresh(context)
                    AuditLog.record(context, "sync.pair", "ok", q.deviceId)
                    q.fingerprint
                } catch (e: AgentRejected) {
                    throw e
                } catch (e: Exception) {
                    last = e
                    null
                }
            }
            for (host in q.hosts.distinct()) {
                attempt(host)?.let { return@runCatching it }
            }
            for (host in discover(context, q.deviceId).filterNot { it in q.hosts }) {
                attempt(host)?.let { return@runCatching it }
            }
            AuditLog.record(context, "sync.pair", "failed", "")
            val reason = last?.message?.takeIf { it.isNotBlank() }
            throw IllegalStateException(
                if (reason != null) "Could not reach the laptop on this Wi-Fi ($reason). Check both devices are on the same network and port ${q.port} is allowed in the firewall."
                else "No reachable laptop address found on this Wi-Fi."
            )
        }
    }

    fun unpair(context: Context) {
        ensureLoaded(context)
        peer = null; outbox.clear(); lastSyncAt = 0L; lastHost = null
        persist(context)
        ThreatSyncWorker.refresh(context)
        AuditLog.record(context, "sync.unpair", "ok", "")
    }

    /** Blocks on this phone at once, then tells the laptop if one is paired. */
    suspend fun block(context: Context, rawDomain: String): Result<Unit> = change(context, rawDomain, "add")
    suspend fun unblock(context: Context, rawDomain: String): Result<Unit> = change(context, rawDomain, "remove")

    private suspend fun change(context: Context, rawDomain: String, action: String): Result<Unit> {
        ensureLoaded(context)
        val d = cleanDomain(rawDomain) ?: return Result.failure(IllegalArgumentException("That is not a domain name."))
        synchronized(this) {
            val id = me ?: SyncCrypto.newIdentity().also { me = it }
            val item = ThreatItem(UUID.randomUUID().toString(), "domain", d, action, "high", "phone", System.currentTimeMillis(), ++lamport, id.deviceId)
            merge(items, item); recompute(); outbox.add(item); persist(context)
        }
        AuditLog.record(context, if (action == "add") "blocklist.add" else "blocklist.remove", "ok", d)
        return if (peer != null) sync(context).map { } else Result.success(Unit)
    }

    /** One round trip: send what the laptop has not acknowledged, take what it has that we have not seen. Returns the number of domains now blocked. */
    suspend fun sync(context: Context): Result<Int> = withContext(Dispatchers.IO) {
        ensureLoaded(context)
        val p = peer ?: return@withContext Result.failure(IllegalStateException("Not paired with a laptop yet."))
        val id = me ?: return@withContext Result.failure(IllegalStateException("Not paired with a laptop yet."))
        val wait = limiter.check("sync")
        if (wait > 0) return@withContext Result.failure(IllegalStateException("Too many syncs. Try again in $wait seconds."))
        val sending = synchronized(this@ThreatSync) { outbox.toList() }
        runCatching {
            val keys = SyncCrypto.clientKeys(id, p.xPk)
            val mySeq = synchronized(this@ThreatSync) { ++seq }
            val t0 = System.currentTimeMillis()
            val env = SyncCrypto.seal(id, keys.tx, mySeq, JSONObject().put("cursor", cursor).put("items", JSONArray(sending.map { it.toJson() })))
            var lastError: Exception? = null
            val tryHost: (String) -> Int? = { host ->
                try {
                    val (status, text) = post(host, p.port, "/sync", env.toString())
                    when (status) {
                        429 -> throw AgentRejected("The laptop says too many requests. Wait a minute.")
                        400 -> throw AgentRejected("The laptop refused the sync (400). Make sure phone and laptop clocks match within 60 s, or unpair and pair again.")
                        !in 200..299 -> throw AgentRejected("The laptop refused the request ($status). Pair again if it keeps happening.")
                    }
                    val replyObj = JSONObject(text)
                    val reply = SyncCrypto.open(replyObj, p.edPk, keys.rx)
                    val theirSeq = replyObj.optLong("seq", -1L)
                    if (theirSeq <= peerSeq) throw SyncCrypto.Refused("replayed")
                    // Remember working host first so future syncs avoid dead DHCP addresses.
                    synchronized(this@ThreatSync) {
                        lastSyncAt = System.currentTimeMillis()
                        lastHost = host
                        if (p.hosts.firstOrNull() != host) {
                            peer = Peer(p.deviceId, p.name, p.edPk, p.xPk, (listOf(host) + p.hosts).distinct(), p.port)
                        }
                    }
                    applyReply(context, p, sending, reply, theirSeq, System.currentTimeMillis() - t0)
                    AuditLog.record(context, "sync", "ok", host)
                    blocked.size
                } catch (e: AgentRejected) {
                    throw e
                } catch (e: SyncCrypto.Refused) {
                    throw e
                } catch (e: Exception) {
                    lastError = e
                    null
                }
            }
            for (host in p.hosts.distinct()) {
                tryHost(host)?.let { return@runCatching it }
            }
            // Only wait for mDNS when none of the known addresses responded.
            for (host in discover(context, p.deviceId).filterNot { it in p.hosts }) {
                tryHost(host)?.let { return@runCatching it }
            }
            val msg = lastError?.message?.takeIf { it.isNotBlank() } ?: "No reachable laptop address."
            synchronized(this@ThreatSync) { sending.forEach { addHistory(row("out", p.name, it, "failed", 0, msg.take(120))) }; persist(context) }
            AuditLog.record(context, "sync", "failed", "")
            throw IllegalStateException("Could not reach ${p.name} on port ${p.port} ($msg). Check both devices share the same Wi-Fi and firewall rules.")
        }
    }

    @Synchronized
    private fun applyReply(context: Context, p: Peer, sent: List<ThreatItem>, r: JSONObject, theirSeq: Long, roundTripMs: Long) {
        peerSeq = theirSeq
        val results = r.optJSONArray("results") ?: JSONArray()
        val byId = (0 until results.length()).associate { results.getJSONObject(it).let { o -> o.getString("id") to o } }
        for (item in sent) {
            val res = byId[item.id]
            addHistory(row("out", p.name, item, res?.optString("status") ?: "failed", roundTripMs, res?.optString("reason") ?: "no answer from the laptop"))
            if (res != null) outbox.removeAll { it.id == item.id } // acknowledged, applied or refused
        }
        val incoming = r.optJSONArray("items") ?: JSONArray()
        for (i in 0 until incoming.length()) {
            val raw = incoming.getJSONObject(i)
            val item = ThreatItem.parse(raw)
            if (item == null) { addHistory(row("in", p.name, null, "rejected", 0, "invalid item", raw.optString("kind").take(12))); continue }
            val (status, reason) = merge(items, item)
            lamport = maxOf(lamport, item.lamport)
            addHistory(row("in", p.name, item, status, maxOf(0, System.currentTimeMillis() - item.createdAt), reason))
        }
        cursor = r.optLong("cursor", cursor)
        recompute(); persist(context)
    }

    /** Last writer wins by (lamport, origin). Returns ("applied" | "rejected", reason). The same item twice is a no-op. */
    internal fun merge(into: MutableMap<String, ThreatItem>, item: ThreatItem): Pair<String, String> {
        val cur = into[item.key]
        if (cur != null) {
            if (cur.id == item.id) return "applied" to "duplicate"
            val c = compareValuesBy(item, cur, { it.lamport }, { it.origin })
            if (c <= 0) return "rejected" to "older than the current entry"
        }
        into[item.key] = item
        return "applied" to ""
    }

    /** Plain HTTP/1.1 over a socket: the body is already encrypted and signed, so cleartext HTTP policy isn't needed. Returns status and body. */
    private fun post(host: String, port: Int, path: String, body: String): Pair<Int, String> {
        Socket().use { s ->
            s.connect(InetSocketAddress(host, port), CONNECT_TIMEOUT_MS)
            s.soTimeout = READ_TIMEOUT_MS
            val bytes = body.toByteArray()
            s.getOutputStream().apply {
                write("POST $path HTTP/1.1\r\nHost: $host\r\nContent-Type: application/json\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray())
                write(bytes); flush()
            }
            val input = s.getInputStream()
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(8192)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                if (out.size() + n > MAX_RESPONSE_BYTES) error("Laptop response too large.")
                out.write(buf, 0, n)
            }
            val raw = out.toString(Charsets.UTF_8.name())
            val status = raw.substringBefore("\r\n").split(' ').getOrNull(1)?.toIntOrNull() ?: 0
            val headers = raw.substringBefore("\r\n\r\n").lowercase()
            var payload = raw.substringAfter("\r\n\r\n", "")
            if ("transfer-encoding: chunked" in headers) payload = dechunk(payload)
            return status to payload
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

    /** Finds the agent on the local network by its mDNS name (_tokito._tcp, txt id = its device id), in case the laptop's address changed. */
    private suspend fun discover(context: Context, deviceId: String): List<String> = withContext(Dispatchers.Main) {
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
                        // The address only says where to knock; what proves it is the right laptop is its signature on every reply.
                        if (id == deviceId && ip != null && !ip.contains(':')) found.complete(listOf(ip))
                    }
                })
            }
        }
        val result = runCatching {
            nsd.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
            withTimeoutOrNull(DISCOVERY_TIMEOUT_MS) { found.await() } ?: emptyList()
        }.getOrDefault(emptyList())
        runCatching { nsd.stopServiceDiscovery(listener) }
        result
    }

    private val DOMAIN = Regex("""^(?=.{1,253}$)(?!-)([a-z0-9-]{1,63}(?<!-)\.)+[a-z]{2,63}$""")

    /** A clean lower-case punycode domain from a domain or URL, or null for anything else: IPs, wildcards, ports and junk (same rule as the agent). */
    fun cleanDomain(input: String): String? {
        var d = input.trim().lowercase().removePrefix("https://").removePrefix("http://").split('/', '?', '#')[0].trimEnd('.')
        if (d.any { it == '@' || it == ':' || it == '*' }) return null
        if (d.startsWith("www.")) d = d.removePrefix("www.")
        d = runCatching { IDN.toASCII(d) }.getOrNull() ?: return null
        return d.takeIf { DOMAIN.matches(it) && it != "localhost" }
    }
}
