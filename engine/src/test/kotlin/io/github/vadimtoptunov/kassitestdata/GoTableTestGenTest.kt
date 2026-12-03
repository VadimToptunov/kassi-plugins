package io.github.vadimtoptunov.kassitestdata

import io.github.vadimtoptunov.kassitestdata.algo.Checksums
import io.github.vadimtoptunov.kassitestdata.codegen.GoTableTestGen
import io.github.vadimtoptunov.kassitestdata.core.Country
import io.github.vadimtoptunov.kassitestdata.generators.NationalIdGenerator
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class GoTableTestGenTest {

    @Test
    fun `IBAN cases are exactly as labelled (valid pass mod-97, invalid fail)`() {
        val cases = GoTableTestGen.cases(GoTableTestGen.Kind.IBAN)
        assertTrue(cases.size >= 8, "expected several countries")
        for (c in cases) {
            if (c.valid) assertTrue(Checksums.isValidIbanMod97(c.input), "valid case must pass mod-97: ${c.name} -> ${c.input}")
            else assertFalse(Checksums.isValidIbanMod97(c.input), "invalid case must fail mod-97: ${c.name} -> ${c.input}")
        }
    }

    @Test
    fun `CARD cases are exactly as labelled (valid pass Luhn, invalid fail)`() {
        for (c in GoTableTestGen.cases(GoTableTestGen.Kind.CARD)) {
            if (c.valid) assertTrue(Checksums.isLuhnValid(c.input), "valid card must pass Luhn: ${c.name}")
            else assertFalse(Checksums.isLuhnValid(c.input), "invalid card must fail Luhn: ${c.name}")
        }
    }

    @Test
    fun `NATIONAL_ID cases are exactly as labelled (round-trip through the scheme validator)`() {
        val cases = GoTableTestGen.cases(GoTableTestGen.Kind.NATIONAL_ID)
        assertTrue(cases.size >= 10, "expected several countries (NL/DE/AU/GB/CY)")
        for (c in cases) {
            val code = c.name.substringBefore(' ')
            val country = Country.entries.first { it.code == code }
            if (c.valid) assertTrue(NationalIdGenerator.isValid(country, c.input), "valid: ${c.name} -> ${c.input}")
            else assertFalse(NationalIdGenerator.isValid(country, c.input), "invalid: ${c.name} -> ${c.input}")
        }
    }

    @Test
    fun `VIN cases are exactly as labelled (valid pass the position-9 check, invalid fail)`() {
        val cases = GoTableTestGen.cases(GoTableTestGen.Kind.VIN)
        assertTrue(cases.size >= 8, "expected several VIN samples")
        for (c in cases) {
            if (c.valid) assertTrue(Checksums.isValidVin(c.input), "valid VIN must pass isValidVin: ${c.name} -> ${c.input}")
            else assertFalse(Checksums.isValidVin(c.input), "invalid VIN must fail isValidVin: ${c.name} -> ${c.input}")
        }
    }

    @Test
    fun `ISBN-10 cases are exactly as labelled (valid pass mod-11, invalid fail)`() {
        val cases = GoTableTestGen.cases(GoTableTestGen.Kind.ISBN10)
        assertTrue(cases.size >= 8, "expected several ISBN-10 samples")
        for (c in cases) {
            if (c.valid) assertTrue(Checksums.isValidIsbn10(c.input), "valid ISBN-10 must pass isValidIsbn10: ${c.name} -> ${c.input}")
            else assertFalse(Checksums.isValidIsbn10(c.input), "invalid ISBN-10 must fail isValidIsbn10: ${c.name} -> ${c.input}")
        }
    }

    @Test
    fun `ISSN cases are exactly as labelled (valid pass mod-11, invalid fail)`() {
        val cases = GoTableTestGen.cases(GoTableTestGen.Kind.ISSN)
        assertTrue(cases.size >= 8, "expected several ISSN samples")
        for (c in cases) {
            if (c.valid) assertTrue(Checksums.isValidIssn(c.input), "valid ISSN must pass isValidIssn: ${c.name} -> ${c.input}")
            else assertFalse(Checksums.isValidIssn(c.input), "invalid ISSN must fail isValidIssn: ${c.name} -> ${c.input}")
        }
    }

    @Test
    fun `ISIN cases are exactly as labelled (valid pass the Luhn check, invalid fail)`() {
        val cases = GoTableTestGen.cases(GoTableTestGen.Kind.ISIN)
        assertTrue(cases.size >= 8, "expected several ISIN samples")
        for (c in cases) {
            if (c.valid) assertTrue(Checksums.isValidIsin(c.input), "valid ISIN must pass isValidIsin: ${c.name} -> ${c.input}")
            else assertFalse(Checksums.isValidIsin(c.input), "invalid ISIN must fail isValidIsin: ${c.name} -> ${c.input}")
        }
    }

    @Test
    fun `EAN-13 cases are exactly as labelled (valid pass GS1 mod-10, invalid fail)`() {
        val cases = GoTableTestGen.cases(GoTableTestGen.Kind.EAN13)
        assertTrue(cases.size >= 8, "expected several EAN-13 samples")
        for (c in cases) {
            if (c.valid) assertTrue(Checksums.isValidEan13(c.input), "valid EAN-13 must pass isValidEan13: ${c.name} -> ${c.input}")
            else assertFalse(Checksums.isValidEan13(c.input), "invalid EAN-13 must fail isValidEan13: ${c.name} -> ${c.input}")
        }
    }

    @Test
    fun `NPI cases are exactly as labelled (valid pass the 80840-prefixed Luhn, invalid fail)`() {
        val cases = GoTableTestGen.cases(GoTableTestGen.Kind.NPI)
        assertTrue(cases.size >= 8, "expected several NPI samples")
        for (c in cases) {
            if (c.valid) assertTrue(Checksums.isValidNpi(c.input), "valid NPI must pass isValidNpi: ${c.name} -> ${c.input}")
            else assertFalse(Checksums.isValidNpi(c.input), "invalid NPI must fail isValidNpi: ${c.name} -> ${c.input}")
        }
    }

    @Test
    fun `emits a compilable-looking Go table test`() {
        val go = GoTableTestGen.generate(GoTableTestGen.Kind.IBAN)
        assertTrue(go.startsWith("package validation_test"), go)
        assertTrue(go.contains("func TestValidateIBAN(t *testing.T)"))
        assertTrue(go.contains("tests := []struct {"))
        assertTrue(go.contains("t.Run(tt.name, func(t *testing.T) {"))
        // every emitted string literal is balanced (even number of unescaped quotes per case line)
        assertTrue(go.lines().none { it.trimStart().startsWith("{") && it.count { ch -> ch == '"' } % 2 != 0 })
    }

    @Test
    fun `is deterministic under a seed`() {
        assertEquals(GoTableTestGen.generate(GoTableTestGen.Kind.CARD, 7L), GoTableTestGen.generate(GoTableTestGen.Kind.CARD, 7L))
    }
}
