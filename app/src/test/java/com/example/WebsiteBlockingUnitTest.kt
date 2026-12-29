package com.example

import com.example.data.local.BlockedWebsiteEntity
import com.example.data.local.WebsiteRuleType
import com.example.service.DnsPacketCodec
import com.example.service.TopWebsitesCatalog
import com.example.service.WebsiteCategory
import com.example.service.WebsiteRuleEvaluator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

class WebsiteBlockingUnitTest {

    @Test
    fun normalizeDomainInput_stripsSchemeWwwPathAndPort() {
        assertEquals("youtube.com", WebsiteRuleEvaluator.normalizeDomainInput("https://www.youtube.com/shorts/123?ab=1"))
        assertEquals("m.youtube.com", WebsiteRuleEvaluator.normalizeDomainInput("http://m.youtube.com:443/watch"))
        assertEquals("instagram.com", WebsiteRuleEvaluator.normalizeDomainInput("  WWW.Instagram.com.  "))
    }

    @Test
    fun domainRule_blocksExactSubdomainAndShortlinkAlias_butAllowsUnrelated() {
        val rules = listOf(
            BlockedWebsiteEntity(
                pattern = "youtube.com",
                ruleType = WebsiteRuleType.DOMAIN.name,
                label = "유튜브",
                isEnabled = true
            )
        )

        assertTrue(WebsiteRuleEvaluator.evaluateDomain("youtube.com", rules, blockDohResolvers = true).isBlocked)
        assertTrue(WebsiteRuleEvaluator.evaluateDomain("m.youtube.com", rules, blockDohResolvers = true).isBlocked)
        assertTrue(WebsiteRuleEvaluator.evaluateDomain("youtu.be", rules, blockDohResolvers = true).isBlocked)
        assertFalse(WebsiteRuleEvaluator.evaluateDomain("notyoutube.com", rules, blockDohResolvers = true).isBlocked)
        assertFalse(WebsiteRuleEvaluator.evaluateDomain("developer.android.com", rules, blockDohResolvers = true).isBlocked)
    }

    @Test
    fun antiBypass_blocksDohResolversAndVpnProxyApps() {
        val rules = listOf(
            BlockedWebsiteEntity(pattern = "instagram.com", ruleType = WebsiteRuleType.DOMAIN.name, isEnabled = true)
        )

        val dohBlocked = WebsiteRuleEvaluator.evaluateDomain("dns.google", rules, blockDohResolvers = true)
        assertTrue("DoH resolver dns.google must be blocked when anti-bypass is on", dohBlocked.isBlocked)
        assertTrue(dohBlocked.isDohBypassAttempt)

        val cfDohBlocked = WebsiteRuleEvaluator.evaluateDomain("mozilla.cloudflare-dns.com", rules, blockDohResolvers = true)
        assertTrue(cfDohBlocked.isBlocked)

        assertTrue(WebsiteRuleEvaluator.isBypassVpnOrProxyPackage("ch.protonvpn.android"))
        assertTrue(WebsiteRuleEvaluator.isBypassVpnOrProxyPackage("org.torproject.torbrowser"))
        assertTrue(WebsiteRuleEvaluator.isBypassVpnOrProxyPackage("com.cloudflare.onedotonedotonedotone"))
        assertFalse(WebsiteRuleEvaluator.isBypassVpnOrProxyPackage("com.android.calculator2"))
    }

    @Test
    fun browserUrlEvaluator_blocksKeywordAndDomainInFullUrl() {
        val rules = listOf(
            BlockedWebsiteEntity(pattern = "shorts", ruleType = WebsiteRuleType.KEYWORD.name, label = "쇼츠", isEnabled = true),
            BlockedWebsiteEntity(pattern = "x.com", ruleType = WebsiteRuleType.DOMAIN.name, label = "X", isEnabled = true)
        )

        assertTrue(WebsiteRuleEvaluator.evaluateBrowserUrl("https://m.youtube.com/shorts/abc123", rules).isBlocked)
        assertTrue(WebsiteRuleEvaluator.evaluateBrowserUrl("https://twitter.com/home", rules).isBlocked)
        assertFalse(WebsiteRuleEvaluator.evaluateBrowserUrl("https://en.wikipedia.org/wiki/Focus", rules).isBlocked)
    }

    @Test
    fun dnsPacketCodec_parsesIpv4UdpQuery_andSynthesizesValidNxdomainResponse() {
        val dnsQuery = buildRawDnsQuery(txId = 0x1A2B, domain = "m.youtube.com")
        val ipUdpPacket = wrapIpv4Udp(
            srcIp = byteArrayOf(10, 215.toByte(), 173.toByte(), 1),
            dstIp = byteArrayOf(10, 215.toByte(), 173.toByte(), 2),
            srcPort = 54321,
            dstPort = 53,
            payload = dnsQuery
        )

        val parsed = DnsPacketCodec.parseIpv4UdpDnsQuery(ipUdpPacket, ipUdpPacket.size)
        assertNotNull("Valid IPv4/UDP DNS query must parse", parsed)
        assertEquals("m.youtube.com", parsed!!.queryDomain)
        assertEquals(54321, parsed.srcPort)
        assertEquals(53, parsed.dstPort)

        val nxDns = DnsPacketCodec.buildNxdomainResponse(parsed.dnsPayload)
        // Verify Transaction ID preserved
        assertEquals(0x1A.toByte(), nxDns[0])
        assertEquals(0x2B.toByte(), nxDns[1])
        // Verify QR=1 (response) and RCODE=3 (NXDOMAIN)
        assertTrue((nxDns[2].toInt() and 0x80) != 0)
        assertEquals(3, nxDns[3].toInt() and 0x0F)

        val responsePacket = DnsPacketCodec.buildIpv4UdpDnsResponse(parsed, nxDns)
        // Verify swapped ports (src=53, dst=54321)
        val respSrcPort = ((responsePacket[20].toInt() and 0xFF) shl 8) or (responsePacket[21].toInt() and 0xFF)
        val respDstPort = ((responsePacket[22].toInt() and 0xFF) shl 8) or (responsePacket[23].toInt() and 0xFF)
        assertEquals(53, respSrcPort)
        assertEquals(54321, respDstPort)

        // Verify RFC 791 IPv4 header checksum validates to 0 when including checksum field
        var verifySum = 0
        for (i in 0 until 20 step 2) {
            verifySum += ((responsePacket[i].toInt() and 0xFF) shl 8) or (responsePacket[i + 1].toInt() and 0xFF)
        }
        while ((verifySum ushr 16) != 0) {
            verifySum = (verifySum and 0xFFFF) + (verifySum ushr 16)
        }
        assertEquals(0xFFFF, verifySum and 0xFFFF)
    }

    @Test
    fun top300Catalog_hasExact300UniqueValidDomains_and30Essentials() {
        val all = TopWebsitesCatalog.ALL_TOP_300
        assertEquals("Catalog must contain exactly 300 websites", 300, all.size)

        val uniqueDomains = all.map { it.domain.lowercase() }.toSet()
        assertEquals("All 300 domains must be unique", 300, uniqueDomains.size)

        all.forEachIndexed { idx, item ->
            assertEquals("Ranks must be sequential 1..300", idx + 1, item.rank)
            assertTrue("Domain ${item.domain} must contain a dot", item.domain.contains("."))
            assertTrue("Label for ${item.domain} must not be blank", item.label.isNotBlank())
        }

        assertEquals("TOP_30_ESSENTIALS must contain 30 high-impact sites", 30, TopWebsitesCatalog.TOP_30_ESSENTIALS.size)
        WebsiteCategory.entries.forEach { cat ->
            assertTrue("Category ${cat.displayName} must not be empty", TopWebsitesCatalog.byCategory(cat).isNotEmpty())
        }
    }

    @Test
    fun compiledRuleSet_matchesAll300DomainsAndSubdomainsInConstantTime() {
        val entities = TopWebsitesCatalog.ALL_TOP_300.mapIndexed { idx, item ->
            BlockedWebsiteEntity(
                id = idx.toLong() + 1L,
                pattern = item.domain,
                ruleType = WebsiteRuleType.DOMAIN.name,
                label = item.label,
                isEnabled = true
            )
        }
        val compiled = WebsiteRuleEvaluator.compileRules(entities)

        for (item in TopWebsitesCatalog.ALL_TOP_300) {
            assertTrue(
                "Compiled rule set must block ${item.domain}",
                compiled.evaluateDomain(item.domain, blockDohResolvers = true).isBlocked
            )
            assertTrue(
                "Compiled rule set must block subdomain m.${item.domain}",
                compiled.evaluateDomain("m.${item.domain}", blockDohResolvers = true).isBlocked
            )
        }

        assertTrue(compiled.evaluateDomain("youtu.be", blockDohResolvers = true).isBlocked)
        assertTrue(compiled.evaluateDomain("dns.google", blockDohResolvers = true).isDohBypassAttempt)
        assertFalse(compiled.evaluateDomain("developer.android.com", blockDohResolvers = true).isBlocked)
        assertFalse(compiled.evaluateDomain("kotlinlang.org", blockDohResolvers = true).isBlocked)
    }

    private fun buildRawDnsQuery(txId: Int, domain: String): ByteArray {
        val out = ByteArrayOutputStream()
        out.write((txId ushr 8) and 0xFF)
        out.write(txId and 0xFF)
        out.write(0x01) // RD=1
        out.write(0x00)
        out.write(0x00); out.write(0x01) // QDCOUNT=1
        out.write(0x00); out.write(0x00) // ANCOUNT=0
        out.write(0x00); out.write(0x00) // NSCOUNT=0
        out.write(0x00); out.write(0x00) // ARCOUNT=0
        for (label in domain.split(".")) {
            val bytes = label.toByteArray(Charsets.US_ASCII)
            out.write(bytes.size)
            out.write(bytes)
        }
        out.write(0x00)
        out.write(0x00); out.write(0x01) // QTYPE=A
        out.write(0x00); out.write(0x01) // QCLASS=IN
        return out.toByteArray()
    }

    private fun wrapIpv4Udp(
        srcIp: ByteArray,
        dstIp: ByteArray,
        srcPort: Int,
        dstPort: Int,
        payload: ByteArray
    ): ByteArray {
        val udpLen = 8 + payload.size
        val totalLen = 20 + udpLen
        val pkt = ByteArray(totalLen)
        pkt[0] = 0x45.toByte()
        pkt[2] = ((totalLen ushr 8) and 0xFF).toByte()
        pkt[3] = (totalLen and 0xFF).toByte()
        pkt[8] = 64
        pkt[9] = 17
        System.arraycopy(srcIp, 0, pkt, 12, 4)
        System.arraycopy(dstIp, 0, pkt, 16, 4)
        pkt[20] = ((srcPort ushr 8) and 0xFF).toByte()
        pkt[21] = (srcPort and 0xFF).toByte()
        pkt[22] = ((dstPort ushr 8) and 0xFF).toByte()
        pkt[23] = (dstPort and 0xFF).toByte()
        pkt[24] = ((udpLen ushr 8) and 0xFF).toByte()
        pkt[25] = (udpLen and 0xFF).toByte()
        System.arraycopy(payload, 0, pkt, 28, payload.size)
        return pkt
    }
}
