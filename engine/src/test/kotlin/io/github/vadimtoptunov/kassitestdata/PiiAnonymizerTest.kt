package io.github.vadimtoptunov.kassitestdata

import io.github.vadimtoptunov.kassitestdata.algo.Checksums
import io.github.vadimtoptunov.kassitestdata.algo.CryptoChecksums
import io.github.vadimtoptunov.kassitestdata.generators.BankAccountGenerator
import io.github.vadimtoptunov.kassitestdata.core.Country
import io.github.vadimtoptunov.kassitestdata.core.Rng
import io.github.vadimtoptunov.kassitestdata.inspect.PiiAnonymizer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PiiAnonymizerTest {

    @Test
    fun `replaces card, IBAN, SSN and email with valid-synthetic equivalents`() {
        val iban = BankAccountGenerator.iban(Country.DE, Rng(1L), valid = true)
        val text = "user a.b@corp.com paid with 4111111111111111 to $iban, ssn 123-45-6789."
        val out = PiiAnonymizer.anonymize(text)
        assertEquals(4, out.count)

        // originals gone
        assertFalse(out.text.contains("a.b@corp.com"))
        assertFalse(out.text.contains("4111111111111111"))
        assertFalse(out.text.contains(iban))
        assertFalse(out.text.contains("123-45-6789"))

        // replacements are valid + reserved-shaped
        assertTrue(out.text.contains("@example.com"))
        val newPan = Regex("""\b\d{16}\b""").find(out.text)!!.value
        assertTrue(Checksums.isLuhnValid(newPan), "replacement PAN must be Luhn-valid")
        val newIban = Regex("""\bDE\d{20}\b""").find(out.text)!!.value
        assertTrue(Checksums.isValidIbanMod97(newIban), "replacement IBAN must pass mod-97")
    }

    @Test
    fun `masks crypto wallet addresses with valid-synthetic replacements`() {
        val btc = "1A1zP1eP5QGefi2DMPTfTL5SLmv7DivfNa"             // Bitcoin genesis address (published)
        val eth = "0x5aAeb6053F3E94C9b9A09f33669435E7Ef1BeAed"     // EIP-55 reference example
        val out = PiiAnonymizer.anonymize("send to $btc or $eth please")
        assertEquals(2, out.count)
        assertFalse(out.text.contains(btc))
        assertFalse(out.text.contains(eth))
        val newBtc = Regex("""[13][a-km-zA-HJ-NP-Z1-9]{25,34}""").find(out.text)!!.value
        assertTrue(CryptoChecksums.isValidBase58Check(newBtc), "replacement BTC must pass Base58Check")
        val newEth = Regex("""0x[0-9a-fA-F]{40}""").find(out.text)!!.value
        assertTrue(CryptoChecksums.isValidEip55(newEth), "replacement ETH must be valid EIP-55")
    }

    @Test
    fun `masks IPv4 addresses with an RFC 5737 documentation-range replacement`() {
        val out = PiiAnonymizer.anonymize("client 8.8.8.8 connected, proxy 203.0.113.45")
        assertEquals(2, out.count)
        assertFalse(out.text.contains("8.8.8.8"))
        assertFalse(out.text.contains("203.0.113.45"))
        // every replacement lands in 192.0.2.0/24 (RFC 5737 TEST-NET-1)
        Regex("""\d{1,3}\.\d{1,3}\.\d{1,3}\.\d{1,3}""").findAll(out.text).forEach {
            assertTrue(it.value.startsWith("192.0.2."), "replacement must be in TEST-NET-1: ${it.value}")
        }
    }

    @Test
    fun `does not treat a dotted version number as an IPv4 address`() {
        assertEquals("build v=1.2.3 ok", PiiAnonymizer.anonymize("build v=1.2.3 ok").text)
    }

    @Test
    fun `masks NANP phone numbers with the reserved 555-01xx fictional range`() {
        val out = PiiAnonymizer.anonymize("call +1 (415) 555-2671 or 212-867-5309 today")
        assertEquals(2, out.count)
        assertFalse(out.text.contains("555-2671"))
        assertFalse(out.text.contains("867-5309"))
        // both replacements use the 555-0100..0199 fictional block
        assertEquals(2, Regex("""555-01\d\d""").findAll(out.text).count())
    }

    @Test
    fun `does not misread an SSN as a phone number`() {
        val out = PiiAnonymizer.anonymize("ssn 123-45-6789")
        assertFalse(out.text.contains("123-45-6789"))
        assertEquals(1, out.count) // the SSN only — its 3-2-4 shape is not a 3-3-4 phone
    }

    @Test
    fun `is deterministic and coherent — same original maps to the same replacement`() {
        val text = "primary 4111111111111111 and again 4111111111111111"
        val out = PiiAnonymizer.anonymize(text)
        val pans = Regex("""\b\d{16}\b""").findAll(out.text).map { it.value }.toList()
        assertEquals(2, pans.size)
        assertEquals(pans[0], pans[1], "the same card must anonymize to the same replacement")
        assertEquals(out.text, PiiAnonymizer.anonymize(text).text, "must be deterministic across runs")
    }

    @Test
    fun `leaves clean text untouched, and does not treat an SSN as a card`() {
        val clean = "port=8080 version=1.2.3 name=orders_table"
        assertEquals(clean, PiiAnonymizer.anonymize(clean).text)
        assertEquals(0, PiiAnonymizer.anonymize(clean).count)
        // an SSN (9 digits) must not be Luhn-replaced as a card
        val ssnOut = PiiAnonymizer.anonymize("ssn 123-45-6789")
        assertFalse(ssnOut.text.contains("123-45-6789"))
        assertEquals(1, ssnOut.count) // one replacement (the SSN), not two
    }
}
