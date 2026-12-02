package io.github.vadimtoptunov.kassitestdata.codec

import java.io.ByteArrayOutputStream
import java.security.MessageDigest

/**
 * Offline encoders/decoders for the crypto/fintech representations that general "string manipulation"
 * plugins do not cover: Base58 and Base58Check (Bitcoin), Base32 (RFC 4648) and hex. Pure Kotlin, no
 * dependency, deterministic — so a wallet payload, an address or a key never has to be pasted into a
 * web codec. Anchored in tests to published vectors (RFC 4648 §10 and the Bitcoin wiki Base58Check
 * worked example).
 */
object Codec {

    private const val BASE58 = "123456789ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz"
    private const val BASE32 = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567" // RFC 4648

    private fun sha256(b: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(b)
    private fun doubleSha256(b: ByteArray): ByteArray = sha256(sha256(b))

    // ---- Base58 (Bitcoin alphabet) -------------------------------------------------------------

    fun base58Encode(input: ByteArray): String {
        if (input.isEmpty()) return ""
        val b = input.copyOf()
        var zeros = 0
        while (zeros < b.size && b[zeros].toInt() == 0) zeros++
        val encoded = StringBuilder()
        var start = zeros
        while (start < b.size) {
            var remainder = 0
            for (i in start until b.size) {
                val num = (remainder shl 8) + (b[i].toInt() and 0xff)
                b[i] = (num / 58).toByte()
                remainder = num % 58
            }
            encoded.append(BASE58[remainder])
            if (b[start].toInt() == 0) start++
        }
        repeat(zeros) { encoded.append(BASE58[0]) } // leading zero bytes -> '1'
        return encoded.reverse().toString()
    }

    /** Decode a Base58 string, or null if it contains a non-Base58 character. */
    fun base58Decode(s: String): ByteArray? {
        if (s.isEmpty()) return ByteArray(0)
        val input58 = IntArray(s.length)
        for (i in s.indices) {
            val idx = BASE58.indexOf(s[i])
            if (idx < 0) return null
            input58[i] = idx
        }
        var zeros = 0
        while (zeros < input58.size && input58[zeros] == 0) zeros++
        val decoded = ByteArray(s.length)
        var outputStart = decoded.size
        var start = zeros
        while (start < input58.size) {
            var remainder = 0
            for (i in start until input58.size) {
                val num = remainder * 58 + input58[i]
                input58[i] = num / 256
                remainder = num % 256
            }
            decoded[--outputStart] = remainder.toByte()
            if (input58[start] == 0) start++
        }
        while (outputStart < decoded.size && decoded[outputStart].toInt() == 0) outputStart++
        val result = ByteArray(zeros + (decoded.size - outputStart))
        System.arraycopy(decoded, outputStart, result, zeros, decoded.size - outputStart)
        return result
    }

    // ---- Base58Check (version byte(s) + payload + 4-byte double-SHA-256 checksum) ---------------

    fun base58CheckEncode(payload: ByteArray): String =
        base58Encode(payload + doubleSha256(payload).copyOf(4))

    /** Decode a Base58Check string to its payload (version + data, without the checksum), or null if
     *  the string is not Base58, is too short, or the 4-byte checksum does not verify. */
    fun base58CheckDecode(s: String): ByteArray? {
        val raw = base58Decode(s) ?: return null
        if (raw.size < 4) return null // needs at least the 4-byte checksum (payload may be empty)
        val payload = raw.copyOf(raw.size - 4)
        val checksum = raw.copyOfRange(raw.size - 4, raw.size)
        return if (checksum.contentEquals(doubleSha256(payload).copyOf(4))) payload else null
    }

    // ---- Base32 (RFC 4648 §6) and Base32hex (§7) -----------------------------------------------

    private const val BASE32HEX = "0123456789ABCDEFGHIJKLMNOPQRSTUV" // RFC 4648 §7 "Extended Hex"

    private fun base32EncodeWith(alphabet: String, data: ByteArray): String {
        if (data.isEmpty()) return ""
        val sb = StringBuilder()
        var buffer = 0
        var bits = 0
        for (byte in data) {
            buffer = (buffer shl 8) or (byte.toInt() and 0xff)
            bits += 8
            while (bits >= 5) {
                sb.append(alphabet[(buffer ushr (bits - 5)) and 0x1f])
                bits -= 5
            }
        }
        if (bits > 0) sb.append(alphabet[(buffer shl (5 - bits)) and 0x1f])
        while (sb.length % 8 != 0) sb.append('=')
        return sb.toString()
    }

    private fun base32DecodeWith(alphabet: String, s: String): ByteArray? {
        val clean = s.trimEnd('=').uppercase()
        if (clean.isEmpty()) return ByteArray(0)
        val out = ByteArrayOutputStream()
        var buffer = 0
        var bits = 0
        for (c in clean) {
            val idx = alphabet.indexOf(c)
            if (idx < 0) return null
            buffer = (buffer shl 5) or idx
            bits += 5
            if (bits >= 8) {
                out.write((buffer ushr (bits - 8)) and 0xff)
                bits -= 8
            }
        }
        return out.toByteArray()
    }

    fun base32Encode(data: ByteArray): String = base32EncodeWith(BASE32, data)

    /** Decode a Base32 (RFC 4648 §6) string, padding optional; null on an out-of-alphabet character. */
    fun base32Decode(s: String): ByteArray? = base32DecodeWith(BASE32, s)

    /** Base32hex (RFC 4648 §7): the extended-hex alphabet 0-9 A-V, preserving sort order of the data. */
    fun base32HexEncode(data: ByteArray): String = base32EncodeWith(BASE32HEX, data)
    fun base32HexDecode(s: String): ByteArray? = base32DecodeWith(BASE32HEX, s)

    // ---- Hex -----------------------------------------------------------------------------------

    fun hexEncode(data: ByteArray): String = data.joinToString("") { "%02x".format(it) }

    /** Decode a hex string (spaces/newlines ignored), or null if odd-length or non-hex. */
    fun hexDecode(s: String): ByteArray? {
        val clean = s.filterNot { it == ' ' || it == '\n' || it == '\r' || it == '\t' }
        if (clean.length % 2 != 0) return null
        if (!clean.all { it in "0123456789abcdefABCDEF" }) return null
        return ByteArray(clean.length / 2) {
            ((Character.digit(clean[it * 2], 16) shl 4) + Character.digit(clean[it * 2 + 1], 16)).toByte()
        }
    }

    // ---- Base64 (RFC 4648 §4) and Base64url (§5) -----------------------------------------------

    private const val BASE64 = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
    private const val BASE64URL = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"

    private fun base64EncodeWith(alphabet: String, data: ByteArray): String {
        val sb = StringBuilder()
        var i = 0
        while (i < data.size) {
            val b0 = data[i].toInt() and 0xff
            val b1 = if (i + 1 < data.size) data[i + 1].toInt() and 0xff else 0
            val b2 = if (i + 2 < data.size) data[i + 2].toInt() and 0xff else 0
            val n = (b0 shl 16) or (b1 shl 8) or b2
            sb.append(alphabet[(n ushr 18) and 0x3f])
            sb.append(alphabet[(n ushr 12) and 0x3f])
            sb.append(if (i + 1 < data.size) alphabet[(n ushr 6) and 0x3f] else '=')
            sb.append(if (i + 2 < data.size) alphabet[n and 0x3f] else '=')
            i += 3
        }
        return sb.toString()
    }

    private fun base64DecodeWith(alphabet: String, s: String): ByteArray? {
        val clean = s.filterNot { it == '\n' || it == '\r' || it == ' ' || it == '\t' }.trimEnd('=')
        if (clean.any { alphabet.indexOf(it) < 0 }) return null
        val out = java.io.ByteArrayOutputStream()
        var buffer = 0
        var bits = 0
        for (c in clean) {
            buffer = (buffer shl 6) or alphabet.indexOf(c)
            bits += 6
            if (bits >= 8) {
                bits -= 8
                out.write((buffer ushr bits) and 0xff)
            }
        }
        return out.toByteArray()
    }

    fun base64Encode(data: ByteArray): String = base64EncodeWith(BASE64, data)
    fun base64Decode(s: String): ByteArray? = base64DecodeWith(BASE64, s)

    /** Base64url (RFC 4648 §5): the URL/filename-safe alphabet (`-` and `_` for `+` and `/`). */
    fun base64UrlEncode(data: ByteArray): String = base64EncodeWith(BASE64URL, data)
    fun base64UrlDecode(s: String): ByteArray? = base64DecodeWith(BASE64URL, s)

    // ---- Base45 (RFC 9285) — used by EU Digital COVID certificates and QR payloads --------------

    private const val BASE45 = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ \$%*+-./:"

    /** Encode bytes as Base45 (RFC 9285): each byte pair → 3 chars (little-endian base-45), a lone byte → 2. */
    fun base45Encode(data: ByteArray): String {
        val sb = StringBuilder()
        var i = 0
        while (i + 1 < data.size) {
            val n = ((data[i].toInt() and 0xff) shl 8) or (data[i + 1].toInt() and 0xff)
            sb.append(BASE45[n % 45]).append(BASE45[(n / 45) % 45]).append(BASE45[n / 2025])
            i += 2
        }
        if (i < data.size) {
            val n = data[i].toInt() and 0xff
            sb.append(BASE45[n % 45]).append(BASE45[n / 45])
        }
        return sb.toString()
    }

    /** Decode a Base45 string, or null on an out-of-alphabet char, a length ≡ 1 (mod 3), or an overflowing group. */
    fun base45Decode(s: String): ByteArray? {
        val idx = s.map { BASE45.indexOf(it) }
        if (idx.any { it < 0 }) return null
        val out = ByteArrayOutputStream()
        var i = 0
        while (i + 3 <= s.length) {
            val v = idx[i] + idx[i + 1] * 45 + idx[i + 2] * 2025
            if (v > 0xffff) return null
            out.write((v ushr 8) and 0xff)
            out.write(v and 0xff)
            i += 3
        }
        when (s.length - i) {
            0 -> {}
            2 -> {
                val v = idx[i] + idx[i + 1] * 45
                if (v > 0xff) return null
                out.write(v)
            }
            else -> return null // a trailing single character is not valid Base45
        }
        return out.toByteArray()
    }
}
