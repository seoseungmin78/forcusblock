package com.example.service

/**
 * Pure Kotlin IPv4 / UDP / DNS packet parser & response builder for local on-device DNS filtering.
 * Handles DNS query QNAME decoding, NXDOMAIN response synthesis, and IPv4/UDP packet wrapping
 * with valid RFC 791 header checksums.
 */
object DnsPacketCodec {

    private const val PROTO_UDP = 17
    private const val DNS_PORT = 53
    private const val DNS_HEADER_SIZE = 12
    private const val UDP_HEADER_SIZE = 8

    data class ParsedDnsPacket(
        val ipHeaderLength: Int,
        val srcIp: ByteArray,
        val dstIp: ByteArray,
        val srcPort: Int,
        val dstPort: Int,
        val dnsPayload: ByteArray,
        val queryDomain: String
    )

    fun parseIpv4UdpDnsQuery(packet: ByteArray, length: Int): ParsedDnsPacket? {
        if (length < 20 + UDP_HEADER_SIZE + DNS_HEADER_SIZE) return null

        val version = (packet[0].toInt() ushr 4) and 0x0F
        if (version != 4) return null

        val ihl = (packet[0].toInt() and 0x0F) * 4
        if (ihl < 20 || length < ihl + UDP_HEADER_SIZE + DNS_HEADER_SIZE) return null

        val protocol = packet[9].toInt() and 0xFF
        if (protocol != PROTO_UDP) return null

        val srcIp = packet.copyOfRange(12, 16)
        val dstIp = packet.copyOfRange(16, 20)

        val srcPort = readUInt16(packet, ihl)
        val dstPort = readUInt16(packet, ihl + 2)
        if (dstPort != DNS_PORT) return null

        val udpLength = readUInt16(packet, ihl + 4)
        val dnsOffset = ihl + UDP_HEADER_SIZE
        val availableDnsLen = (length - dnsOffset).coerceAtMost((udpLength - UDP_HEADER_SIZE).coerceAtLeast(0))
        if (availableDnsLen < DNS_HEADER_SIZE) return null

        val dnsPayload = packet.copyOfRange(dnsOffset, dnsOffset + availableDnsLen)
        val qname = extractFirstQuestionDomain(dnsPayload) ?: return null

        return ParsedDnsPacket(
            ipHeaderLength = ihl,
            srcIp = srcIp,
            dstIp = dstIp,
            srcPort = srcPort,
            dstPort = dstPort,
            dnsPayload = dnsPayload,
            queryDomain = qname
        )
    }

    /**
     * Decodes the first QNAME from a DNS message payload (RFC 1035 label format).
     */
    fun extractFirstQuestionDomain(dnsPayload: ByteArray): String? {
        if (dnsPayload.size < DNS_HEADER_SIZE + 5) return null
        val qdCount = readUInt16(dnsPayload, 4)
        if (qdCount <= 0) return null

        val labels = mutableListOf<String>()
        var offset = DNS_HEADER_SIZE
        var safety = 0
        while (offset < dnsPayload.size && safety++ < 128) {
            val len = dnsPayload[offset].toInt() and 0xFF
            if (len == 0) break
            // Reject compressed pointer in question section (non-standard / malformed)
            if ((len and 0xC0) != 0) return null
            offset += 1
            if (offset + len > dnsPayload.size) return null
            labels.add(String(dnsPayload, offset, len, Charsets.US_ASCII))
            offset += len
        }
        if (labels.isEmpty()) return null
        return labels.joinToString(".").lowercase()
    }

    /**
     * Synthesizes a valid DNS NXDOMAIN (RCODE=3) response matching the query's transaction ID
     * and question section so browsers immediately reject the blocked domain.
     */
    fun buildNxdomainResponse(dnsQueryPayload: ByteArray): ByteArray {
        val response = dnsQueryPayload.copyOf()
        if (response.size < DNS_HEADER_SIZE) return response

        val reqFlagsHi = response[2].toInt() and 0xFF
        val rdBit = reqFlagsHi and 0x01 // Preserve Recursion Desired (RD)

        // Byte 2: QR=1 (0x80) | Opcode=0 | AA=0 | TC=0 | RD=preserved
        response[2] = (0x80 or rdBit).toByte()
        // Byte 3: RA=1 (0x80) | Z=0 | RCODE=3 (NXDOMAIN)
        response[3] = (0x80 or 0x03).toByte()

        // Zero ANCOUNT, NSCOUNT, ARCOUNT (leave QDCOUNT intact)
        response[6] = 0
        response[7] = 0
        response[8] = 0
        response[9] = 0
        response[10] = 0
        response[11] = 0

        // Trim any trailing EDNS0 additional records after the first question section
        val questionEnd = findFirstQuestionEndOffset(response)
        return if (questionEnd != null && questionEnd <= response.size) {
            response.copyOfRange(0, questionEnd)
        } else {
            response
        }
    }

    /**
     * Wraps a raw DNS response payload in a complete IPv4 + UDP packet addressed back to the
     * original querying client IP and ephemeral port.
     */
    fun buildIpv4UdpDnsResponse(
        query: ParsedDnsPacket,
        dnsResponsePayload: ByteArray
    ): ByteArray {
        val ipHeaderLen = 20
        val udpLen = UDP_HEADER_SIZE + dnsResponsePayload.size
        val totalLen = ipHeaderLen + udpLen
        val out = ByteArray(totalLen)

        // IPv4 Header
        out[0] = 0x45.toByte() // Version 4, IHL 5 (20 bytes)
        out[1] = 0x00 // DSCP/ECN
        writeUInt16(out, 2, totalLen)
        writeUInt16(out, 4, (System.nanoTime() and 0xFFFF).toInt()) // Identification
        writeUInt16(out, 6, 0x4000) // Don't Fragment
        out[8] = 64 // TTL
        out[9] = PROTO_UDP.toByte()
        // Header checksum placeholder at 10..11
        System.arraycopy(query.dstIp, 0, out, 12, 4) // Src IP = original Dst IP (10.215.173.2)
        System.arraycopy(query.srcIp, 0, out, 16, 4) // Dst IP = original Src IP (10.215.173.1)

        val ipChecksum = computeIpv4HeaderChecksum(out, 0, ipHeaderLen)
        writeUInt16(out, 10, ipChecksum)

        // UDP Header
        writeUInt16(out, ipHeaderLen, query.dstPort) // Src port = 53
        writeUInt16(out, ipHeaderLen + 2, query.srcPort) // Dst port = client ephemeral port
        writeUInt16(out, ipHeaderLen + 4, udpLen)
        writeUInt16(out, ipHeaderLen + 6, 0) // Checksum 0 is valid for UDP over IPv4 (RFC 768)

        // DNS Payload
        System.arraycopy(dnsResponsePayload, 0, out, ipHeaderLen + UDP_HEADER_SIZE, dnsResponsePayload.size)

        return out
    }

    internal fun computeIpv4HeaderChecksum(buf: ByteArray, offset: Int, length: Int): Int {
        var sum = 0
        var i = offset
        while (i < offset + length) {
            if (i == offset + 10) {
                i += 2
                continue
            }
            val word = ((buf[i].toInt() and 0xFF) shl 8) or (buf[i + 1].toInt() and 0xFF)
            sum += word
            i += 2
        }
        while ((sum ushr 16) != 0) {
            sum = (sum and 0xFFFF) + (sum ushr 16)
        }
        return sum.inv() and 0xFFFF
    }

    private fun findFirstQuestionEndOffset(dnsPayload: ByteArray): Int? {
        var offset = DNS_HEADER_SIZE
        var safety = 0
        while (offset < dnsPayload.size && safety++ < 128) {
            val len = dnsPayload[offset].toInt() and 0xFF
            offset += 1
            if (len == 0) {
                // QTYPE (2 bytes) + QCLASS (2 bytes)
                return if (offset + 4 <= dnsPayload.size) offset + 4 else null
            }
            if ((len and 0xC0) != 0) return null
            offset += len
        }
        return null
    }

    private fun readUInt16(buf: ByteArray, offset: Int): Int {
        return ((buf[offset].toInt() and 0xFF) shl 8) or (buf[offset + 1].toInt() and 0xFF)
    }

    private fun writeUInt16(buf: ByteArray, offset: Int, value: Int) {
        buf[offset] = ((value ushr 8) and 0xFF).toByte()
        buf[offset + 1] = (value and 0xFF).toByte()
    }
}
