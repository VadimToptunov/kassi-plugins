package io.github.vadimtoptunov.kassitestdata

import io.github.vadimtoptunov.kassitestdata.inspect.DataInspector
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DataInspectorTest {

    private fun passed(input: String, checkContains: String): Boolean =
        DataInspector.inspect(input).firstOrNull { it.name.contains(checkContains) }?.passed
            ?: error("no '$checkContains' check for '$input': ${DataInspector.inspect(input)}")

    @Test
    fun `recognises and validates a correct IBAN, ignoring spaces`() {
        assertTrue(passed("GB82 WEST 1234 5698 7654 32", "IBAN"))
        assertFalse(passed("GB82 WEST 1234 5698 7654 33", "IBAN"))
    }

    @Test
    fun `validates a Luhn card number`() {
        assertTrue(passed("4242 4242 4242 4242", "Luhn"))
        assertFalse(passed("4242 4242 4242 4241", "Luhn"))
    }

    @Test
    fun `validates 9-digit schemes`() {
        assertTrue(passed("123456782", "BSN"))
        assertTrue(passed("123456782", "TFN"))
    }

    @Test
    fun `validates an ISSN against published serials`() {
        // External anchor: Nature (0028-0836) and the Wikipedia worked example (0317-8471).
        assertTrue(passed("0317-8471", "ISSN"))
        assertTrue(passed("0028-0836", "ISSN"))
        assertFalse(passed("0028-0837", "ISSN")) // check digit off by one
    }

    @Test
    fun `recognises and validates an ORCID, ignoring hyphens`() {
        // External anchor: the canonical ORCID example id.
        assertTrue(passed("0000-0002-1825-0097", "ORCID"))
        assertTrue(passed("0000-0002-1694-233X", "ORCID")) // 'X' check character
        assertFalse(passed("0000-0002-1825-0098", "ORCID"))
    }

    @Test
    fun `recognises Spanish DNI and NIE control letters`() {
        assertTrue(passed("12345678Z", "ES DNI"))
        assertFalse(passed("12345678A", "ES DNI"))
        assertTrue(passed("X0000000T", "ES NIE"))
        assertFalse(passed("X0000000A", "ES NIE"))
    }

    @Test
    fun `recognises an IMO ship number`() {
        assertTrue(passed("9074729", "IMO number"))
        assertFalse(passed("9074728", "IMO number"))
    }

    @Test
    fun `validates a US ABA routing number against published routing numbers`() {
        // External anchor: real published Federal Reserve routing numbers (Chase, FRB Boston, Wells Fargo).
        assertTrue(passed("021000021", "ABA routing"))
        assertTrue(passed("011000015", "ABA routing"))
        assertTrue(passed("121000248", "ABA routing"))
        assertFalse(passed("021000022", "ABA routing")) // check digit off by one
    }

    @Test
    fun `validates ABN and VAT with country prefix`() {
        assertTrue(passed("51824753556", "ABN"))
        assertTrue(passed("DE136695976", "DE VAT"))
        assertTrue(passed("CY10259033P", "CY VAT"))
        assertFalse(passed("DE136695975", "DE VAT"))
    }

    @Test
    fun `validates the newly-covered identifiers`() {
        assertTrue(passed("US0378331005", "ISIN")) // Apple
        assertFalse(passed("US0378331004", "ISIN"))
        assertTrue(passed("5493001KJTIIGC8Y1R12", "LEI")) // real published LEI
        assertTrue(passed("5901234123457", "EAN-13"))
        assertFalse(passed("5901234123450", "EAN-13"))
        assertTrue(passed("490154203237518", "IMEI")) // classic valid test IMEI
        assertTrue(passed("7830002293", "ИНН (юр")) // INN, legal entity
        assertTrue(passed("500100732259", "ИНН (физ")) // INN, individual
        assertTrue(passed("11223344595", "СНИЛС"))
        assertTrue(passed("1027700132195", "ОГРН")) // Sberbank
    }

    @Test
    fun `validates an ICCID SIM number by Luhn`() {
        // 18-digit base 898824700000000000 + Luhn check digit 1 → 19-digit ICCID.
        assertTrue(passed("8988247000000000001", "ICCID"))
        assertFalse(passed("8988247000000000002", "ICCID"))
    }

    @Test
    fun `empty or junk input yields no applicable checks`() {
        assertTrue(DataInspector.inspect("").isEmpty())
        assertTrue(DataInspector.inspect("!!!").isEmpty())
    }
}
