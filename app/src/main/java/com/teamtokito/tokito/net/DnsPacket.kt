package com.teamtokito.tokito.net

/** A DNS question seen in an IPv4/UDP packet read from the VPN tunnel. */
class DnsQuery(
    val srcIp: ByteArray, val dstIp: ByteArray, val srcPort: Int, val dstPort: Int,
    val dns: ByteArray, val name: String, val type: Int
)

/** Just enough IPv4 + UDP + DNS to answer or relay name lookups. Pure code, unit tested. */
object DnsPacket {
    private fun u16(b: ByteArray, i: Int) = ((b[i].toInt() and 0xFF) shl 8) or (b[i + 1].toInt() and 0xFF)

    /** The DNS question in [packet], or null when it is not an IPv4 UDP packet to port 53 with a readable question. */
    fun parseQuery(packet: ByteArray, length: Int): DnsQuery? {
        if (length < 28 || (packet[0].toInt() shr 4) != 4) return null
        val ihl = (packet[0].toInt() and 0x0F) * 4
        if (ihl < 20 || packet[9].toInt() != 17 || length < ihl + 8 + 12) return null
        val dstPort = u16(packet, ihl + 2)
        if (dstPort != 53) return null
        val udpLen = u16(packet, ihl + 4)
        val dnsStart = ihl + 8
        val dnsEnd = minOf(length, ihl + udpLen)
        if (dnsEnd - dnsStart < 12) return null
        val dns = packet.copyOfRange(dnsStart, dnsEnd)
        if (u16(dns, 4) < 1) return null // no question
        val sb = StringBuilder()
        var i = 12
        while (true) {
            if (i >= dns.size) return null
            val len = dns[i].toInt() and 0xFF
            if (len == 0) { i++; break }
            if (len and 0xC0 != 0 || i + 1 + len > dns.size) return null // no compression in a question
            if (sb.isNotEmpty()) sb.append('.')
            for (k in 1..len) sb.append((dns[i + k].toInt() and 0xFF).toChar().lowercaseChar())
            i += 1 + len
        }
        if (i + 4 > dns.size) return null
        return DnsQuery(packet.copyOfRange(12, 16), packet.copyOfRange(16, 20), u16(packet, ihl), dstPort, dns, sb.toString(), u16(dns, i))
    }

    /** "I cannot find that name": the answer a blocked domain gets. */
    fun nxdomain(dns: ByteArray): ByteArray {
        val out = dns.copyOf()
        out[2] = (0x81).toByte() // QR, RD
        out[3] = (0x83).toByte() // RA, RCODE 3 (NXDOMAIN)
        out[6] = 0; out[7] = 0; out[8] = 0; out[9] = 0; out[10] = 0; out[11] = 0 // no answers
        return out
    }

    /** An IPv4/UDP packet carrying [dns] back from the address the query was sent to. */
    fun reply(q: DnsQuery, dns: ByteArray): ByteArray {
        val total = 20 + 8 + dns.size
        val p = ByteArray(total)
        p[0] = 0x45; p[2] = (total shr 8).toByte(); p[3] = total.toByte()
        p[6] = 0x40; p[8] = 64; p[9] = 17
        System.arraycopy(q.dstIp, 0, p, 12, 4) // from the "DNS server"
        System.arraycopy(q.srcIp, 0, p, 16, 4) // to the app
        val sum = checksum(p, 0, 20)
        p[10] = (sum shr 8).toByte(); p[11] = sum.toByte()
        p[20] = (q.dstPort shr 8).toByte(); p[21] = q.dstPort.toByte()
        p[22] = (q.srcPort shr 8).toByte(); p[23] = q.srcPort.toByte()
        val udp = 8 + dns.size
        p[24] = (udp shr 8).toByte(); p[25] = udp.toByte()
        System.arraycopy(dns, 0, p, 28, dns.size) // UDP checksum 0 = none, allowed over IPv4
        return p
    }

    fun checksum(b: ByteArray, off: Int, len: Int): Int {
        var sum = 0L
        var i = off
        while (i < off + len) { sum += u16(b, i); i += 2 }
        while (sum shr 16 != 0L) sum = (sum and 0xFFFF) + (sum shr 16)
        return (sum.inv() and 0xFFFF).toInt()
    }

    /** True when [host] or a parent domain is in [blocked] (a set of lower-case domains). */
    fun matches(host: String, blocked: (String) -> Boolean): Boolean =
        generateSequence(host.trimEnd('.')) { it.substringAfter('.', "").takeIf { rest -> rest.contains('.') } }.any(blocked)
}
