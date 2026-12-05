package io.github.vadimtoptunov.kassitestdata

import io.github.vadimtoptunov.kassitestdata.core.Rng
import io.github.vadimtoptunov.kassitestdata.generators.IdToolkit
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class IdToolkitTest {

    @Test
    fun `name-based UUID v5 and v3 reference values (Python uuid docs)`() {
        // uuid5(NAMESPACE_DNS, 'python.org') and uuid3(NAMESPACE_DNS, 'python.org').
        assertEquals("886313e1-3b8a-5372-9b90-0c9aee199e5d", IdToolkit.uuidV5(IdToolkit.Namespace.DNS, "python.org"))
        assertEquals("6fa459ea-ee8a-3ca4-894e-db77e160355e", IdToolkit.uuidV3(IdToolkit.Namespace.DNS, "python.org"))
        // deterministic + correctly versioned
        assertEquals(IdToolkit.uuidV5(IdToolkit.Namespace.URL, "x"), IdToolkit.uuidV5(IdToolkit.Namespace.URL, "x"))
        assertEquals(5, IdToolkit.inspectUuid(IdToolkit.uuidV5(IdToolkit.Namespace.DNS, "a"))!!.version)
        assertEquals(3, IdToolkit.inspectUuid(IdToolkit.uuidV3(IdToolkit.Namespace.DNS, "a"))!!.version)
    }

    @Test
    fun `UUID reference values (RFC 9562)`() {
        val v7 = IdToolkit.inspectUuid("017F22E2-79B0-7CC3-98C4-DC0C0C07398F")!!
        assertEquals(7, v7.version)
        assertEquals(1645557742000L, v7.timestampMillis) // RFC 9562 v7 example, 2022-02-22 14:22:22 UTC

        val v4 = IdToolkit.inspectUuid("550e8400-e29b-41d4-a716-446655440000")!!
        assertEquals(4, v4.version)
        assertEquals("RFC 4122 (10x)", v4.variant)
        assertNull(v4.timestampMillis)

        assertNull(IdToolkit.inspectUuid("not-a-uuid"))
    }

    @Test
    fun `Nil and Max UUID (RFC 9562 sections 5_9 and 5_10)`() {
        // The two reserved special UUIDs, verbatim from RFC 9562.
        assertEquals("00000000-0000-0000-0000-000000000000", IdToolkit.NIL_UUID)
        assertEquals("ffffffff-ffff-ffff-ffff-ffffffffffff", IdToolkit.MAX_UUID)

        val nil = IdToolkit.inspectUuid(IdToolkit.NIL_UUID)!!
        assertEquals("Nil UUID", nil.special)
        assertNull(nil.timestampMillis)

        // The Max UUID is case-insensitive on input; it is still recognised in uppercase.
        val max = IdToolkit.inspectUuid("FFFFFFFF-FFFF-FFFF-FFFF-FFFFFFFFFFFF")!!
        assertEquals("Max UUID", max.special)

        // An ordinary UUID is not flagged as a special form.
        assertNull(IdToolkit.inspectUuid("550e8400-e29b-41d4-a716-446655440000")!!.special)
    }

    @Test
    fun `UUID v6 reference (RFC 9562)`() {
        val v6 = IdToolkit.inspectUuid("1EC9414C-232A-6B00-B3C8-9E6BDECED846")!!
        assertEquals(6, v6.version)
        assertEquals(1645557742000L, v6.timestampMillis)
    }

    @Test
    fun `UUID v8 reference (RFC 9562 example) and generated is well-formed`() {
        // External anchor: the custom UUIDv8 example from RFC 9562 §5.8.
        val ref = IdToolkit.inspectUuid("2489e9ad-2ee2-8e00-8ec9-32d5f69181c0")!!
        assertEquals(8, ref.version)
        assertEquals("RFC 4122 (10x)", ref.variant)
        // Generated v8s carry the fixed version (8) and variant (10xx) bits.
        val gen = IdToolkit.inspectUuid(IdToolkit.uuidV8(Rng()))!!
        assertEquals(8, gen.version)
        assertEquals("RFC 4122 (10x)", gen.variant)
    }

    @Test
    fun `UUID v1 reference (RFC 4122 example) decodes fields`() {
        // RFC 4122's own worked example UUID. Fields read directly per the v1 layout (external anchor).
        val v1 = IdToolkit.inspectUuid("f81d4fae-7dec-11d0-a765-00a0c91e6bf6")!!
        assertEquals(1, v1.version)
        assertEquals("RFC 4122 (10x)", v1.variant)
        assertEquals(0x00A0C91E6BF6L, v1.node)      // node = last 48 bits
        assertEquals(0x2765, v1.clockSeq)           // clock_seq = (a7 & 3f)<<8 | 65
    }

    @Test
    fun `UUID v1 generated is well-formed and round-trips its timestamp`() {
        val ms = 1_700_000_000_000L
        val id = IdToolkit.uuidV1(Rng(), ms)
        val info = IdToolkit.inspectUuid(id)!!
        assertEquals(1, info.version)
        assertEquals("RFC 4122 (10x)", info.variant)
        assertEquals(ms, info.timestampMillis)      // 60-bit Gregorian clock round-trips to unix ms
        assertTrue((info.node!! and 0x010000000000L) != 0L) // multicast bit set (random node, not a MAC)
    }

    @Test
    fun `ULID timestamp bounds (per spec)`() {
        // The ULID spec documents the max timestamp 7ZZZZZZZZZ = 2^48 - 1, and min = 0.
        assertEquals(281474976710655L, IdToolkit.ulidTimestampMillis("7ZZZZZZZZZ0000000000000000"))
        assertEquals(0L, IdToolkit.ulidTimestampMillis("00000000000000000000000000"))
        assertNull(IdToolkit.ulidTimestampMillis("too-short"))
    }

    @Test
    fun `monotonic ULID increments the random component (ulid spec example)`() {
        // The ulid/spec README's monotonic example, all at timestamp 150000, documents this chain:
        //   000XAL6S41ACTAV9WEVGEMMVR8 -> ...R9 -> ...RA -> ...RB -> ...RC
        // The 10-char timestamp prefix is preserved and the 80-bit random part is incremented by 1.
        val rng = Rng(1L)
        val spec = listOf(
            "000XAL6S41ACTAV9WEVGEMMVR8",
            "000XAL6S41ACTAV9WEVGEMMVR9",
            "000XAL6S41ACTAV9WEVGEMMVRA",
            "000XAL6S41ACTAV9WEVGEMMVRB",
            "000XAL6S41ACTAV9WEVGEMMVRC",
        )
        for (i in 0 until spec.size - 1) {
            // Same millisecond (150000) => keep timestamp, random + 1 => next published value.
            assertEquals(spec[i + 1], IdToolkit.ulidMonotonic(spec[i], rng, 150000L))
        }
        // Carry across a boundary: a trailing 'Z' (31) rolls into the next char, never the timestamp.
        assertEquals("000XAL6S41ACTAV9WEVGEMMVS0", IdToolkit.ulidMonotonic("000XAL6S41ACTAV9WEVGEMMVRZ", rng, 150000L))
        // A newer millisecond emits a fresh ULID stamped with that newer time (not an increment),
        // and it sorts strictly after the earlier one.
        val base = IdToolkit.ulid(rng, 1_000L)
        val newer = IdToolkit.ulidMonotonic(base, rng, 2_000L)
        assertEquals(2_000L, IdToolkit.ulidTimestampMillis(newer))
        assertTrue(newer > base)
    }

    @Test
    fun `TypeID decodes to the spec's published UUIDs (jetify-com typeid valid vectors)`() {
        // github.com/jetify-com/typeid — spec/valid.yml (canonical conformance vectors):
        //   valid-uuidv7:    prefix_01h455vb4pex5vsknk084sn02q -> 01890a5d-ac96-774b-bcce-b302099a8057
        //   valid-alphabet:  prefix_0123456789abcdefghjkmnpqrs -> 0110c853-1d09-52d8-d73e-1194e95b5f19
        //   max-valid:       7zzzzzzzzzzzzzzzzzzzzzzzzz         -> ffffffff-ffff-ffff-ffff-ffffffffffff
        //   nil:             00000000000000000000000000         -> 00000000-0000-0000-0000-000000000000
        //   one:             00000000000000000000000001         -> 00000000-0000-0000-0000-000000000001
        //   ten:             0000000000000000000000000a         -> 00000000-0000-0000-0000-00000000000a
        //   sixteen:         0000000000000000000000000g         -> 00000000-0000-0000-0000-000000000010
        //   thirty-two:      00000000000000000000000010         -> 00000000-0000-0000-0000-000000000020
        //   prefix-underscore: pre_fix_00000000000000000000000000 (prefix "pre_fix")
        val v7 = IdToolkit.parseTypeId("prefix_01h455vb4pex5vsknk084sn02q")!!
        assertEquals("prefix", v7.prefix)
        assertEquals("01890a5d-ac96-774b-bcce-b302099a8057", v7.uuid)

        assertEquals("0110c853-1d09-52d8-d73e-1194e95b5f19",
            IdToolkit.parseTypeId("prefix_0123456789abcdefghjkmnpqrs")!!.uuid)
        assertEquals("ffffffff-ffff-ffff-ffff-ffffffffffff",
            IdToolkit.parseTypeId("7zzzzzzzzzzzzzzzzzzzzzzzzz")!!.uuid)
        assertEquals("00000000-0000-0000-0000-000000000000",
            IdToolkit.parseTypeId("00000000000000000000000000")!!.uuid)
        assertEquals("00000000-0000-0000-0000-000000000001",
            IdToolkit.parseTypeId("00000000000000000000000001")!!.uuid)
        assertEquals("00000000-0000-0000-0000-00000000000a",
            IdToolkit.parseTypeId("0000000000000000000000000a")!!.uuid)
        assertEquals("00000000-0000-0000-0000-000000000010",
            IdToolkit.parseTypeId("0000000000000000000000000g")!!.uuid)
        assertEquals("00000000-0000-0000-0000-000000000020",
            IdToolkit.parseTypeId("00000000000000000000000010")!!.uuid)
        assertEquals("pre_fix", IdToolkit.parseTypeId("pre_fix_00000000000000000000000000")!!.prefix)

        // Encode direction anchored to the same external pair (not a self-computed round-trip):
        assertEquals("prefix_01h455vb4pex5vsknk084sn02q",
            IdToolkit.typeIdFromUuid("prefix", "01890a5d-ac96-774b-bcce-b302099a8057"))
    }

    @Test
    fun `TypeID rejects malformed prefixes and suffixes`() {
        assertNull(IdToolkit.parseTypeId("PREFIX_00000000000000000000000000")) // prefix must be lowercase
        assertNull(IdToolkit.parseTypeId("_00000000000000000000000000"))       // separator implies a prefix
        assertNull(IdToolkit.parseTypeId("prefix_0000000000000000000000000"))  // 25-char suffix (too short)
        assertNull(IdToolkit.parseTypeId("prefix_8zzzzzzzzzzzzzzzzzzzzzzzzz")) // leading char > '7' overflows
        assertNull(IdToolkit.parseTypeId("prefix_0123456789abcdefghijklmnop")) // 'i','l','o' not in the alphabet
        assertTrue(IdToolkit.isValidTypeId("00000000000000000000000000"))
        assertFalse(IdToolkit.isValidTypeId("not a typeid"))
    }

    @Test
    fun `generated TypeID round-trips back to its source UUID v7`() {
        val rng = Rng(7L)
        val ts = 1_700_000_000_000L
        repeat(50) {
            val tid = IdToolkit.typeId("user", rng, ts)
            val info = IdToolkit.parseTypeId(tid)!!
            assertEquals("user", info.prefix)
            assertEquals(7, IdToolkit.inspectUuid(info.uuid)!!.version)
            assertEquals(ts, IdToolkit.inspectUuid(info.uuid)!!.timestampMillis)
        }
    }

    @Test
    fun `KSUID timestamp reference (segmentio ksuid)`() {
        // segmentio/ksuid README inspect example 0ujtsYcgvSTl8PAuAdqWYSMnLOv: raw 0669F7EF...,
        // Timestamp component 107608047 → unix 1507608047 (2017-10-10 UTC).
        assertEquals(1507608047L, IdToolkit.ksuidTimestampSeconds("0ujtsYcgvSTl8PAuAdqWYSMnLOv"))
        assertNull(IdToolkit.ksuidTimestampSeconds("not a ksuid"))
    }

    @Test
    fun `Snowflake decode reference (Discord docs)`() {
        // Discord docs: 175928847299117063 with epoch 1420070400000 → 1462015105796 ms.
        val info = IdToolkit.snowflakeInfo(175928847299117063L, 1420070400000L)
        assertEquals(1462015105796L, info.timestampMillis)
    }

    @Test
    fun `Snowflake compose is the inverse of the Discord-docs decode`() {
        // Re-encoding the fields decoded from Discord's documented ID must reproduce that exact ID.
        val epoch = 1420070400000L
        val id = 175928847299117063L
        val info = IdToolkit.snowflakeInfo(id, epoch)
        assertEquals(
            id,
            IdToolkit.snowflake(epoch, info.datacenterId, info.workerId, info.sequence, info.timestampMillis),
        )
        // And a composed ID decodes back to the fields it was built from.
        val built = IdToolkit.snowflake(epoch, 7, 3, 42, 1_700_000_000_000L)
        val back = IdToolkit.snowflakeInfo(built, epoch)
        assertEquals(1_700_000_000_000L, back.timestampMillis)
        assertEquals(7L, back.datacenterId)
        assertEquals(3L, back.workerId)
        assertEquals(42L, back.sequence)
    }

    @Test
    fun `generators round-trip - embedded structure decodes back`() {
        val rng = Rng(2024L)
        val ts = 1_700_000_000_000L
        repeat(100) {
            val u4 = IdToolkit.uuidV4(rng)
            assertEquals(4, IdToolkit.inspectUuid(u4)!!.version)

            val u7 = IdToolkit.uuidV7(rng, ts)
            val info = IdToolkit.inspectUuid(u7)!!
            assertEquals(7, info.version)
            assertEquals(ts, info.timestampMillis)

            val ulid = IdToolkit.ulid(rng, ts)
            assertTrue(IdToolkit.isValidUlid(ulid))
            assertEquals(ts, IdToolkit.ulidTimestampMillis(ulid))

            val nano = IdToolkit.nanoId(rng)
            assertEquals(21, nano.length)
            assertTrue(IdToolkit.isValidNanoId(nano))
        }
        assertFalse(IdToolkit.isValidNanoId("has spaces"))
    }
}
