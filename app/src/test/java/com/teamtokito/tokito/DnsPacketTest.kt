package com.teamtokito.tokito

import com.teamtokito.tokito.net.DnsPacket
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DnsPacketTest {
    /** An IPv4/UDP packet from 10.77.0.2:41000 to 10.77.0.1:53 asking for the A record of [name]. */
    private fun query(name: String, dstPort: Int = 53): ByteArray {
        val labels = name.split('.').flatMap { l -> listOf(l.length.toByte()) + l.toByteArray().toList() } + listOf(0.toByte())
        val dns = byteArrayOf(0x12, 0x34, 0x01, 0x00, 0, 1, 0, 0, 0, 0, 0, 0) + labels.toByteArray() + byteArrayOf(0, 1, 0, 1)
        val total = 28 + dns.size
        val p = ByteArray(total)
        p[0] = 0x45; p[2] = (total shr 8).toByte(); p[3] = total.toByte(); p[8] = 64; p[9] = 17
        byteArrayOf(10, 77, 0, 2).copyInto(p, 12); byteArrayOf(10, 77, 0, 1).copyInto(p, 16)
        p[20] = (41000 shr 8).toByte(); p[21] = 41000.toByte(); p[22] = (dstPort shr 8).toByte(); p[23] = dstPort.toByte()
        val udp = 8 + dns.size; p[24] = (udp shr 8).toByte(); p[25] = udp.toByte()
        dns.copyInto(p, 28)
        return p
    }

    @Test fun readsTheNameBeingAskedFor() {
        val q = DnsPacket.parseQuery(query("Sbi-KYC-Update.in"), query("x.in").size.let { query("Sbi-KYC-Update.in").size })!!
        assertEquals("sbi-kyc-update.in", q.name)
        assertEquals(1, q.type)
        assertEquals(41000, q.srcPort)
    }

    @Test fun ignoresEverythingThatIsNotADnsQuestion() {
        val notDns = query("a.com", dstPort = 443)
        assertNull(DnsPacket.parseQuery(notDns, notDns.size))
        assertNull(DnsPacket.parseQuery(ByteArray(10), 10))
        val tcp = query("a.com"); tcp[9] = 6
        assertNull(DnsPacket.parseQuery(tcp, tcp.size))
        val ipv6 = query("a.com"); ipv6[0] = 0x65
        assertNull(DnsPacket.parseQuery(ipv6, ipv6.size))
    }

    @Test fun blockedNamesGetNoSuchNameAndTheReplyGoesBackToTheApp() {
        val raw = query("evil-bank.com")
        val q = DnsPacket.parseQuery(raw, raw.size)!!
        val dns = DnsPacket.nxdomain(q.dns)
        assertEquals(0x12.toByte(), dns[0]); assertEquals(0x34.toByte(), dns[1]) // same transaction id
        assertEquals(0x83.toByte(), dns[3]) // NXDOMAIN
        assertEquals(0, dns[7].toInt()) // no answers
        val reply = DnsPacket.reply(q, dns)
        assertArrayEquals(byteArrayOf(10, 77, 0, 1), reply.copyOfRange(12, 16)) // from the "DNS server"
        assertArrayEquals(byteArrayOf(10, 77, 0, 2), reply.copyOfRange(16, 20)) // to the app
        assertEquals(0, DnsPacket.checksum(reply, 0, 20)) // header checksum is valid
        assertEquals(53, ((reply[20].toInt() and 0xFF) shl 8) or (reply[21].toInt() and 0xFF))
        assertEquals(41000, ((reply[22].toInt() and 0xFF) shl 8) or (reply[23].toInt() and 0xFF))
    }

    @Test fun aParentDomainBlocksItsSubdomains() {
        val blocked = setOf("evil.com")
        assertTrue(DnsPacket.matches("login.evil.com") { it in blocked })
        assertTrue(DnsPacket.matches("evil.com.") { it in blocked })
        assertFalse(DnsPacket.matches("notevil.com") { it in blocked })
        assertFalse(DnsPacket.matches("com") { it in blocked })
        assertNotNull(DnsPacket.parseQuery(query("a.b.c.example.org"), query("a.b.c.example.org").size))
    }
}
