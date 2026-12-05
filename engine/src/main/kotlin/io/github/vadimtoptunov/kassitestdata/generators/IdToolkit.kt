package io.github.vadimtoptunov.kassitestdata.generators

import io.github.vadimtoptunov.kassitestdata.core.Rng
import java.security.MessageDigest

/**
 * UUID / ULID / NanoID generation and inspection. Unlike the checksum identifiers, these carry no
 * check digit — their verifiable structure is the version/variant bits (UUID) and the embedded
 * 48-bit millisecond timestamp (UUID v7, ULID). The tests anchor to published reference values
 * (RFC 9562 for UUID v7, the ULID spec's documented min/max timestamps, the TypeID spec's official
 * test vectors) rather than round-tripping our own output.
 */
object IdToolkit {

    // ---------------------------------------------------------------- UUID

    private fun randomBytes(rng: Rng, n: Int) = ByteArray(n) { rng.int(256).toByte() }

    private fun formatUuid(b: ByteArray): String {
        val hex = b.joinToString("") { "%02x".format(it.toInt() and 0xFF) }
        return "${hex.substring(0, 8)}-${hex.substring(8, 12)}-${hex.substring(12, 16)}-" +
            "${hex.substring(16, 20)}-${hex.substring(20, 32)}"
    }

    /** The Nil UUID — all 128 bits zero (RFC 9562 §5.9). */
    const val NIL_UUID = "00000000-0000-0000-0000-000000000000"

    /** The Max UUID — all 128 bits one (RFC 9562 §5.10). */
    const val MAX_UUID = "ffffffff-ffff-ffff-ffff-ffffffffffff"

    /** Random UUID version 4 (RFC 9562), variant 10xx. */
    fun uuidV4(rng: Rng): String {
        val b = randomBytes(rng, 16)
        b[6] = ((b[6].toInt() and 0x0F) or 0x40).toByte() // version 4
        b[8] = ((b[8].toInt() and 0x3F) or 0x80).toByte() // variant 10xx
        return formatUuid(b)
    }

    /** Time-ordered UUID version 7 (RFC 9562): 48-bit big-endian unix-ms prefix + random tail. */
    fun uuidV7(rng: Rng, unixMillis: Long): String {
        val b = randomBytes(rng, 16)
        for (i in 0 until 6) b[i] = ((unixMillis shr (8 * (5 - i))) and 0xFF).toByte()
        b[6] = ((b[6].toInt() and 0x0F) or 0x70).toByte() // version 7
        b[8] = ((b[8].toInt() and 0x3F) or 0x80).toByte() // variant 10xx
        return formatUuid(b)
    }

    /** Custom/vendor UUID version 8 (RFC 9562 §5.8): only the version (8) and variant (10xx) bits are
     *  fixed; the remaining 122 bits are implementation-defined — here filled at random for test data. */
    fun uuidV8(rng: Rng): String {
        val b = randomBytes(rng, 16)
        b[6] = ((b[6].toInt() and 0x0F) or 0x80).toByte() // version 8
        b[8] = ((b[8].toInt() and 0x3F) or 0x80).toByte() // variant 10xx
        return formatUuid(b)
    }

    private const val GREG_UNIX_OFFSET_100NS = 0x01B21DD213814000L // 100-ns intervals from 1582-10-15 to 1970-01-01

    /** Time-ordered UUID version 6 (RFC 9562): reordered 60-bit Gregorian timestamp + random tail. */
    fun uuidV6(rng: Rng, unixMillis: Long): String {
        val greg = unixMillis * 10000L + GREG_UNIX_OFFSET_100NS
        val timeHigh = (greg ushr 28) and 0xFFFFFFFFL
        val timeMid = (greg ushr 12) and 0xFFFFL
        val timeLow = greg and 0xFFFL
        val b = randomBytes(rng, 16)
        b[0] = ((timeHigh ushr 24) and 0xFF).toByte(); b[1] = ((timeHigh ushr 16) and 0xFF).toByte()
        b[2] = ((timeHigh ushr 8) and 0xFF).toByte();  b[3] = (timeHigh and 0xFF).toByte()
        b[4] = ((timeMid ushr 8) and 0xFF).toByte();   b[5] = (timeMid and 0xFF).toByte()
        b[6] = (0x60 or ((timeLow ushr 8).toInt() and 0x0F)).toByte() // version 6 + high nibble of time_low
        b[7] = (timeLow and 0xFF).toByte()
        b[8] = ((b[8].toInt() and 0x3F) or 0x80).toByte() // variant 10xx
        return formatUuid(b)
    }

    /** Gapless UUID version 1 (RFC 4122): 60-bit Gregorian timestamp, 14-bit clock sequence, 48-bit node.
     *  The node is randomized with its multicast bit set (per RFC 4122 §4.5) to mark it as not a real MAC. */
    fun uuidV1(rng: Rng, unixMillis: Long): String {
        val greg = unixMillis * 10000L + GREG_UNIX_OFFSET_100NS
        val timeLow = greg and 0xFFFFFFFFL
        val timeMid = (greg ushr 32) and 0xFFFFL
        val timeHi = (greg ushr 48) and 0x0FFFL
        val b = randomBytes(rng, 16)
        b[0] = ((timeLow ushr 24) and 0xFF).toByte(); b[1] = ((timeLow ushr 16) and 0xFF).toByte()
        b[2] = ((timeLow ushr 8) and 0xFF).toByte();  b[3] = (timeLow and 0xFF).toByte()
        b[4] = ((timeMid ushr 8) and 0xFF).toByte();  b[5] = (timeMid and 0xFF).toByte()
        b[6] = (0x10 or ((timeHi ushr 8).toInt() and 0x0F)).toByte() // version 1 + high nibble of time_hi
        b[7] = (timeHi and 0xFF).toByte()
        b[8] = ((b[8].toInt() and 0x3F) or 0x80).toByte() // variant 10xx (clock_seq_hi)
        b[10] = (b[10].toInt() or 0x01).toByte() // multicast bit: random node, not a MAC
        return formatUuid(b)
    }

    data class UuidInfo(
        val version: Int,
        val variant: String,
        val timestampMillis: Long?,
        val node: Long? = null,
        val clockSeq: Int? = null,
        /** Set for the two reserved special forms: the Nil UUID (§5.9) and the Max UUID (§5.10). */
        val special: String? = null,
    )

    private val UUID_RE =
        Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")

    /** Parse a canonical UUID into version, variant and (for v7) its embedded timestamp — or null. */
    fun inspectUuid(value: String): UuidInfo? {
        val s = value.trim()
        if (!UUID_RE.matches(s)) return null
        val hex = s.replace("-", "")
        // The two reserved special UUIDs (RFC 9562 §5.9/§5.10) — all-zero and all-one — carry no version
        // or variant meaning, so report them as such rather than reading the version/variant nibbles.
        when {
            hex.all { it == '0' } -> return UuidInfo(0, "—", null, special = "Nil UUID")
            hex.all { it.lowercaseChar() == 'f' } -> return UuidInfo(15, "—", null, special = "Max UUID")
        }
        val version = Character.digit(hex[12], 16)
        val variantNibble = Character.digit(hex[16], 16)
        val variant = when {
            variantNibble and 0x8 == 0 -> "NCS (0xx)"
            variantNibble and 0xC == 0x8 -> "RFC 4122 (10x)"
            variantNibble and 0xE == 0xC -> "Microsoft (110x)"
            else -> "reserved (111x)"
        }
        val ts = when (version) {
            7 -> hex.substring(0, 12).toLong(16)
            6 -> {
                val timeHigh = hex.substring(0, 8).toLong(16)
                val timeMid = hex.substring(8, 12).toLong(16)
                val timeLow = hex.substring(13, 16).toLong(16) // skip version nibble at index 12
                val greg = (timeHigh shl 28) or (timeMid shl 12) or timeLow
                (greg - GREG_UNIX_OFFSET_100NS) / 10000
            }
            1 -> {
                val timeLow = hex.substring(0, 8).toLong(16)
                val timeMid = hex.substring(8, 12).toLong(16)
                val timeHi = hex.substring(13, 16).toLong(16) // skip version nibble at index 12
                val greg = (timeHi shl 48) or (timeMid shl 32) or timeLow
                (greg - GREG_UNIX_OFFSET_100NS) / 10000
            }
            else -> null
        }
        // Clock sequence (14 bits) and node (48 bits) are meaningful for the time-MAC layout (v1/v6).
        val clockSeq = if (version == 1 || version == 6) ((hex.substring(16, 18).toInt(16) and 0x3F) shl 8) or hex.substring(18, 20).toInt(16) else null
        val node = if (version == 1 || version == 6) hex.substring(20, 32).toLong(16) else null
        return UuidInfo(version, variant, ts, node, clockSeq)
    }

    // ---------------------------------------------------------------- ULID

    // Crockford's base32 — the digits/letters, excluding I, L, O and U.
    private const val CROCKFORD = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"

    /** A 26-char ULID: 48-bit ms timestamp (10 chars) + 80 bits of randomness (16 chars). */
    fun ulid(rng: Rng, unixMillis: Long): String = buildString {
        var ts = unixMillis and 0xFFFFFFFFFFFFL // 48 bits
        val tchars = CharArray(10)
        for (i in 9 downTo 0) {
            tchars[i] = CROCKFORD[(ts and 0x1F).toInt()]
            ts = ts shr 5
        }
        append(tchars)
        repeat(16) { append(CROCKFORD[rng.int(32)]) }
    }

    /**
     * Monotonic ULID (ulid/spec): when [unixMillis] is not newer than the millisecond embedded in
     * [previous], keep that 48-bit timestamp and increment the 80-bit random component by one in its
     * least-significant position (with carry) — guaranteeing a strictly greater, correctly sorting
     * ULID for the same instant. When [unixMillis] is newer (or [previous] is not a ULID), emit a
     * fresh random ULID at [unixMillis]. Throws if the random component overflows (per the spec,
     * generation fails after >2^80 ULIDs in one millisecond).
     */
    fun ulidMonotonic(previous: String, rng: Rng, unixMillis: Long): String {
        val prevTs = ulidTimestampMillis(previous)
        if (prevTs == null || unixMillis > prevTs) return ulid(rng, unixMillis)
        val s = previous.trim()
        return s.substring(0, 10) + incrementCrockford(s.substring(10)) // same timestamp, random + 1
    }

    // +1 over a Crockford base32 string (least-significant char first), carrying across 'Z'→'0'.
    private fun incrementCrockford(chars: String): String {
        val vals = IntArray(chars.length) { crockfordValue(chars[it]) }
        var i = vals.size - 1
        while (i >= 0) {
            if (vals[i] < 31) { vals[i]++; break }
            vals[i] = 0; i--
        }
        if (i < 0) error("ULID random component overflow")
        return String(CharArray(vals.size) { CROCKFORD[vals[it]] })
    }

    // Crockford decode is case-insensitive and forgives the I/L→1, O→0 look-alikes.
    private fun crockfordValue(c: Char): Int = when (val u = c.uppercaseChar()) {
        'I', 'L' -> 1
        'O' -> 0
        else -> CROCKFORD.indexOf(u)
    }

    fun isValidUlid(value: String): Boolean {
        val s = value.trim()
        return s.length == 26 && s.all { crockfordValue(it) >= 0 }
    }

    /** Decode a ULID's 48-bit timestamp (ms since the epoch), or null if it isn't a valid ULID. */
    fun ulidTimestampMillis(value: String): Long? {
        if (!isValidUlid(value)) return null
        val s = value.trim()
        var ts = 0L
        for (i in 0 until 10) ts = (ts shl 5) or crockfordValue(s[i]).toLong()
        return ts
    }

    // --------------------------------------------------------------- TypeID

    // TypeID (github.com/jetify-com/typeid) = a type prefix + '_' + a 26-char suffix that is the
    // 128-bit UUID encoded in *lowercase* Crockford base32. Two zero bits are prepended to the
    // 128 bits, giving 130 = 26 * 5, so the leading suffix character never exceeds '7'.
    private const val CROCKFORD_LOWER = "0123456789abcdefghjkmnpqrstvwxyz"
    private val TYPEID_PREFIX_RE = Regex("^[a-z]([a-z_]{0,61}[a-z])?$")

    private fun typeIdEncodeSuffix(uuidBytes: ByteArray): String {
        var v = java.math.BigInteger(1, uuidBytes) // unsigned 128-bit big-endian
        val mask = java.math.BigInteger.valueOf(31)
        val out = CharArray(26)
        for (i in 25 downTo 0) {
            out[i] = CROCKFORD_LOWER[v.and(mask).toInt()]
            v = v.shiftRight(5)
        }
        return String(out)
    }

    /** Decode a 26-char TypeID suffix to the canonical UUID string, or null if it isn't valid. */
    private fun typeIdDecodeSuffix(suffix: String): String? {
        if (suffix.length != 26 || suffix[0] !in '0'..'7') return null // >'7' would overflow 128 bits
        var v = java.math.BigInteger.ZERO
        for (c in suffix) {
            val d = CROCKFORD_LOWER.indexOf(c) // strict: TypeIDs are canonically lowercase
            if (d < 0) return null
            v = v.shiftLeft(5).or(java.math.BigInteger.valueOf(d.toLong()))
        }
        val raw = v.toByteArray()
        val bytes = ByteArray(16)
        val src = if (raw.size > 16) raw.copyOfRange(raw.size - 16, raw.size) else raw
        System.arraycopy(src, 0, bytes, 16 - src.size, src.size)
        return formatUuid(bytes)
    }

    private fun isValidTypeIdPrefix(prefix: String) = prefix.isEmpty() || TYPEID_PREFIX_RE.matches(prefix)

    /** Encode an existing UUID as a TypeID with the given (possibly empty) type prefix. */
    fun typeIdFromUuid(prefix: String, uuid: String): String {
        require(isValidTypeIdPrefix(prefix)) { "Invalid TypeID prefix: $prefix" }
        val suffix = typeIdEncodeSuffix(uuidBytes(uuid))
        return if (prefix.isEmpty()) suffix else "${prefix}_$suffix"
    }

    /** Generate a fresh TypeID: a UUID v7 for the given time, encoded under [prefix]. */
    fun typeId(prefix: String, rng: Rng, unixMillis: Long): String =
        typeIdFromUuid(prefix, uuidV7(rng, unixMillis))

    data class TypeIdInfo(val prefix: String, val uuid: String)

    /** Parse a TypeID into its prefix and decoded UUID, or null if prefix/suffix is malformed. */
    fun parseTypeId(value: String): TypeIdInfo? {
        val s = value.trim()
        val sep = s.lastIndexOf('_') // the suffix has no '_', so the last one is the separator
        val prefix = if (sep < 0) "" else s.substring(0, sep)
        val suffix = if (sep < 0) s else s.substring(sep + 1)
        if (sep >= 0 && prefix.isEmpty()) return null // a separator implies a non-empty prefix
        if (!isValidTypeIdPrefix(prefix)) return null
        val uuid = typeIdDecodeSuffix(suffix) ?: return null
        return TypeIdInfo(prefix, uuid)
    }

    fun isValidTypeId(value: String): Boolean = parseTypeId(value) != null

    // -------------------------------------------------------------- NanoID

    private const val NANOID_ALPHABET =
        "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789_-"

    /** A NanoID of [size] characters from the default URL-safe alphabet (21 is the library default). */
    fun nanoId(rng: Rng, size: Int = 21): String =
        buildString { repeat(size) { append(NANOID_ALPHABET[rng.int(NANOID_ALPHABET.length)]) } }

    /** NanoID has no checksum; validity here is: non-empty and drawn from the URL-safe alphabet. */
    fun isValidNanoId(value: String): Boolean = value.isNotEmpty() && value.all { it in NANOID_ALPHABET }

    // --------------------------------------------------------------- KSUID

    private const val KSUID_B62 = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz"
    private const val KSUID_EPOCH_SECONDS = 1_400_000_000L // KSUID epoch: 2014-05-13T16:53:20 UTC

    /** Decode a 27-char KSUID's embedded unix timestamp (seconds), or null if not a valid KSUID. */
    fun ksuidTimestampSeconds(value: String): Long? {
        val s = value.trim()
        if (s.length != 27 || s.any { KSUID_B62.indexOf(it) < 0 }) return null
        var acc = java.math.BigInteger.ZERO
        val base = java.math.BigInteger.valueOf(62)
        for (c in s) acc = acc.multiply(base).add(java.math.BigInteger.valueOf(KSUID_B62.indexOf(c).toLong()))
        val raw = acc.toByteArray()
        val bytes = ByteArray(20)
        val src = if (raw.size > 20) raw.copyOfRange(raw.size - 20, raw.size) else raw
        System.arraycopy(src, 0, bytes, 20 - src.size, src.size)
        var tsEpoch = 0L
        for (i in 0 until 4) tsEpoch = (tsEpoch shl 8) or (bytes[i].toLong() and 0xFF)
        return tsEpoch + KSUID_EPOCH_SECONDS
    }

    // ----------------------------------------------------------- Snowflake

    data class SnowflakeInfo(val timestampMillis: Long, val datacenterId: Long, val workerId: Long, val sequence: Long)

    /**
     * Compose a 64-bit Snowflake ID from its fields against a given epoch — the exact inverse of
     * [snowflakeInfo]. Layout (Twitter/Discord): 41-bit ms-since-epoch << 22 | 5-bit datacenter << 17 |
     * 5-bit worker << 12 | 12-bit sequence. The datacenter/worker (5 bits) and sequence (12 bits) are
     * masked to their field widths.
     */
    fun snowflake(epochMillis: Long, datacenterId: Long, workerId: Long, sequence: Long, unixMillis: Long): Long =
        ((unixMillis - epochMillis) shl 22) or
            ((datacenterId and 0x1F) shl 17) or
            ((workerId and 0x1F) shl 12) or
            (sequence and 0xFFF)

    /** Decode a 64-bit Snowflake ID against a given epoch (Twitter 1288834974657, Discord 1420070400000, …). */
    fun snowflakeInfo(id: Long, epochMillis: Long): SnowflakeInfo =
        SnowflakeInfo(
            timestampMillis = (id ushr 22) + epochMillis,
            datacenterId = (id ushr 17) and 0x1F,
            workerId = (id ushr 12) and 0x1F,
            sequence = id and 0xFFF,
        )

    // ------------------------------------------------- Namespace UUID (v5 SHA-1, v3 MD5)

    /** The predefined RFC 4122 / 9562 namespaces for name-based UUIDs. */
    enum class Namespace(val uuid: String) {
        DNS("6ba7b810-9dad-11d1-80b4-00c04fd430c8"),
        URL("6ba7b811-9dad-11d1-80b4-00c04fd430c8"),
        OID("6ba7b812-9dad-11d1-80b4-00c04fd430c8"),
        X500("6ba7b814-9dad-11d1-80b4-00c04fd430c8"),
    }

    private fun uuidBytes(uuid: String): ByteArray {
        val hex = uuid.replace("-", "")
        return ByteArray(16) { ((Character.digit(hex[it * 2], 16) shl 4) or Character.digit(hex[it * 2 + 1], 16)).toByte() }
    }

    private fun nameBased(namespace: Namespace, name: String, algorithm: String, version: Int): String {
        val digest = MessageDigest.getInstance(algorithm)
            .digest(uuidBytes(namespace.uuid) + name.toByteArray(Charsets.UTF_8))
        val b = digest.copyOf(16)
        b[6] = ((b[6].toInt() and 0x0F) or (version shl 4)).toByte()
        b[8] = ((b[8].toInt() and 0x3F) or 0x80).toByte() // RFC 4122 variant
        val hex = b.joinToString("") { "%02x".format(it.toInt() and 0xFF) }
        return "${hex.substring(0, 8)}-${hex.substring(8, 12)}-${hex.substring(12, 16)}-" +
            "${hex.substring(16, 20)}-${hex.substring(20, 32)}"
    }

    /** Deterministic name-based UUID version 5 (SHA-1 of namespace + name). */
    fun uuidV5(namespace: Namespace, name: String): String = nameBased(namespace, name, "SHA-1", 5)

    /** Deterministic name-based UUID version 3 (MD5 of namespace + name). */
    fun uuidV3(namespace: Namespace, name: String): String = nameBased(namespace, name, "MD5", 3)
}
