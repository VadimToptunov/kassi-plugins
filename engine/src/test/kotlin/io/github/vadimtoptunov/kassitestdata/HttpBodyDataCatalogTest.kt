package io.github.vadimtoptunov.kassitestdata

import io.github.vadimtoptunov.kassitestdata.algo.Checksums
import io.github.vadimtoptunov.kassitestdata.core.Country
import io.github.vadimtoptunov.kassitestdata.generators.BicGenerator
import io.github.vadimtoptunov.kassitestdata.generators.HttpBodyDataCatalog
import io.github.vadimtoptunov.kassitestdata.generators.IdToolkit
import io.github.vadimtoptunov.kassitestdata.generators.NationalIdGenerator
import io.github.vadimtoptunov.kassitestdata.nacha.Nacha
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class HttpBodyDataCatalogTest {

    private val allowedGroups = setOf("IBAN", "Card", "BIC", "National ID", "VAT / Tax ID", "Persona", "Routing number", "Identifier", "ISIN", "EAN-13", "NPI")

    private fun jsonField(json: String, key: String): String {
        val match = Regex("\"$key\":\\s*\"([^\"]*)\"").find(json)
            ?: error("field \"$key\" not found in:\n$json")
        return match.groupValues[1]
    }

    @Test
    fun `every item belongs to an allowed group and produces non-blank output`() {
        val items = HttpBodyDataCatalog.items()
        assertTrue(items.size > 50, "expected broad coverage, got ${items.size} items")
        for (item in items) {
            assertTrue(item.group in allowedGroups, "unexpected group ${item.group} for ${item.label}")
            assertFalse(item.produce(42L).isBlank(), "blank output for ${item.label}")
        }
    }

    @Test
    fun `Identifier items are well-formed UUIDs, ULIDs or NanoIDs`() {
        val ids = HttpBodyDataCatalog.items().filter { it.group == "Identifier" }
        assertEquals(4, ids.size, "expected UUID v4/v7, ULID and NanoID")
        for (item in ids) {
            val value = item.produce(7L)
            when {
                item.label.contains("UUID v4") ->
                    assertEquals(4, IdToolkit.inspectUuid(value)!!.version)
                item.label.contains("UUID v7") ->
                    assertEquals(7, IdToolkit.inspectUuid(value)!!.version)
                item.label.contains("ULID") -> {
                    assertEquals(26, value.length)                       // Crockford base32, 26 chars
                    assertTrue(IdToolkit.ulidTimestampMillis(value) != null, "ULID timestamp parses: $value")
                }
                item.label.contains("NanoID") ->
                    assertEquals(21, value.length)                       // default NanoID size
            }
        }
    }

    @Test
    fun `IBAN items pass or fail mod-97 exactly as labelled`() {
        for (item in HttpBodyDataCatalog.items().filter { it.group == "IBAN" }) {
            val iban = item.produce(1L)
            if ("invalid" in item.label) {
                assertFalse(Checksums.isValidIbanMod97(iban), "expected invalid IBAN to fail mod-97: ${item.label} -> $iban")
            } else {
                assertTrue(Checksums.isValidIbanMod97(iban), "expected valid IBAN to pass mod-97: ${item.label} -> $iban")
            }
        }
    }

    @Test
    fun `Card items pass or fail Luhn exactly as labelled`() {
        for (item in HttpBodyDataCatalog.items().filter { it.group == "Card" }) {
            val pan = item.produce(1L)
            if ("invalid" in item.label) {
                assertFalse(Checksums.isLuhnValid(pan), "expected invalid PAN to fail Luhn: ${item.label} -> $pan")
            } else {
                assertTrue(Checksums.isLuhnValid(pan), "expected valid PAN to pass Luhn: ${item.label} -> $pan")
            }
        }
    }

    @Test
    fun `BIC items are structurally valid`() {
        for (item in HttpBodyDataCatalog.items().filter { it.group == "BIC" }) {
            val bic = item.produce(1L)
            assertTrue(BicGenerator.isStructurallyValid(bic), "expected structurally valid BIC: ${item.label} -> $bic")
        }
    }

    @Test
    fun `Persona items are valid JSON objects with a structurally valid BIC`() {
        for (item in HttpBodyDataCatalog.items().filter { it.group == "Persona" }) {
            val json = item.produce(1L)
            assertTrue(json.trim().startsWith("{") && json.trim().endsWith("}"), "not an object: ${item.label} -> $json")
            assertTrue(json.contains("\"fullName\""), "missing fullName: ${item.label}")
            assertTrue(json.contains("\"dateOfBirth\""), "missing dateOfBirth: ${item.label}")
            val bic = jsonField(json, "bic")
            assertTrue(BicGenerator.isStructurallyValid(bic), "embedded BIC not structurally valid: ${item.label} -> $bic")
        }
    }

    @Test
    fun `National ID items pass or fail their scheme check exactly as labelled`() {
        val items = HttpBodyDataCatalog.items().filter { it.group == "National ID" }
        assertTrue(items.isNotEmpty(), "expected National ID items")
        for (item in items) {
            val code = Regex("\\((\\w{2})\\)").find(item.label)!!.groupValues[1]
            val country = Country.entries.first { it.code == code }
            val value = item.produce(1L)
            if ("invalid" in item.label) {
                assertFalse(NationalIdGenerator.isValid(country, value), "expected invalid: ${item.label} -> $value")
            } else {
                assertTrue(NationalIdGenerator.isValid(country, value), "expected valid: ${item.label} -> $value")
            }
        }
    }

    @Test
    fun `ISIN items pass or fail ISO 6166 exactly as labelled`() {
        val items = HttpBodyDataCatalog.items().filter { it.group == "ISIN" }
        assertTrue(items.isNotEmpty(), "expected ISIN items")
        for (item in items) {
            val value = item.produce(1L)
            if ("invalid" in item.label) assertFalse(Checksums.isValidIsin(value), "expected invalid ISIN: ${item.label} -> $value")
            else assertTrue(Checksums.isValidIsin(value), "expected valid ISIN: ${item.label} -> $value")
        }
    }

    @Test
    fun `EAN-13 items pass or fail GS1 mod-10 exactly as labelled`() {
        val items = HttpBodyDataCatalog.items().filter { it.group == "EAN-13" }
        assertTrue(items.isNotEmpty(), "expected EAN-13 items")
        for (item in items) {
            val value = item.produce(1L)
            if ("invalid" in item.label) assertFalse(Checksums.isValidEan13(value), "expected invalid EAN-13: ${item.label} -> $value")
            else assertTrue(Checksums.isValidEan13(value), "expected valid EAN-13: ${item.label} -> $value")
        }
    }

    @Test
    fun `NPI items pass or fail the 80840-prefixed Luhn exactly as labelled`() {
        val items = HttpBodyDataCatalog.items().filter { it.group == "NPI" }
        assertTrue(items.isNotEmpty(), "expected NPI items")
        for (item in items) {
            val value = item.produce(1L)
            if ("invalid" in item.label) assertFalse(Checksums.isValidNpi(value), "expected invalid NPI: ${item.label} -> $value")
            else assertTrue(Checksums.isValidNpi(value), "expected valid NPI: ${item.label} -> $value")
        }
    }

    @Test
    fun `Routing number items pass or fail the ABA check exactly as labelled`() {
        val items = HttpBodyDataCatalog.items().filter { it.group == "Routing number" }
        assertTrue(items.isNotEmpty(), "expected Routing number items")
        for (item in items) {
            val routing = item.produce(1L)
            if ("invalid" in item.label) {
                assertFalse(Nacha.isValidRoutingNumber(routing), "expected invalid: ${item.label} -> $routing")
            } else {
                assertTrue(Nacha.isValidRoutingNumber(routing), "expected valid: ${item.label} -> $routing")
            }
        }
    }

    @Test
    fun `seeded output is reproducible`() {
        for (item in HttpBodyDataCatalog.items()) {
            assertEquals(item.produce(7L), item.produce(7L), "not reproducible: ${item.label}")
        }
    }
}
