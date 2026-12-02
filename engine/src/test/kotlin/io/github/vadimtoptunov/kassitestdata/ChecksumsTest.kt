package io.github.vadimtoptunov.kassitestdata

import io.github.vadimtoptunov.kassitestdata.algo.Checksums
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Anchors each algorithm to published reference values, so the checksum code is verified
 * against the real world and not just against itself.
 */
class ChecksumsTest {

    @Test
    fun `GTIN-8 and GTIN-14 (GS1 published examples)`() {
        assertTrue(Checksums.isValidGtin8("96385074"))       // Wikipedia EAN-8 worked example
        assertFalse(Checksums.isValidGtin8("96385075"))      // wrong check digit
        assertTrue(Checksums.isValidGtin14("00036000291452")) // Wikipedia UPC-A 036000291452, GTIN-14 form
        assertFalse(Checksums.isValidGtin14("00036000291453"))
    }

    @Test
    fun `FR SIREN and SIRET (Luhn, published examples)`() {
        assertTrue(Checksums.isValidSiren("732829320"))        // French Wikipedia "Luhn" worked example
        assertFalse(Checksums.isValidSiren("732829321"))
        assertTrue(Checksums.isValidSiret("73282932000074"))   // establishment SIRET of the same example
        assertFalse(Checksums.isValidSiret("73282932000075"))
    }

    @Test
    fun `UK NHS number (weighted mod-11, published test number)`() {
        assertTrue(Checksums.isValidNhsNumber("9434765919"))   // NHS Digital sample valid number
        assertFalse(Checksums.isValidNhsNumber("9434765918"))  // wrong check digit
        assertFalse(Checksums.isValidNhsNumber("123456789"))   // wrong length
    }

    @Test
    fun `ORCID and ISNI (ISO 7064 MOD 11-2, published identifiers)`() {
        // External anchors: ORCID's own documented example iDs. 0000-0002-1825-0097 is the
        // canonical ORCID sample; 0000-0002-1694-233X exercises the 'X' (value 10) check path.
        assertTrue(Checksums.isValidOrcidIsni("0000-0002-1825-0097"))
        assertTrue(Checksums.isValidOrcidIsni("0000000218250097"))    // same, compact form
        assertTrue(Checksums.isValidOrcidIsni("0000-0002-1694-233X"))  // check character is 'X'
        assertFalse(Checksums.isValidOrcidIsni("0000-0002-1825-0098")) // wrong check digit
        assertFalse(Checksums.isValidOrcidIsni("0000-0002-1825-009"))  // wrong length
    }

    @Test
    fun `Spanish DNI and NIE (mod-23 control letter, published sequence)`() {
        // External anchor: the published control-letter sequence "TRWAGMYFPDXBNJZSQVHLCKE".
        // 12345678 mod 23 = 14 → 'Z' (the ubiquitous worked DNI example); index 0 → 'T'.
        assertTrue(Checksums.isValidSpanishDni("12345678Z"))
        assertFalse(Checksums.isValidSpanishDni("12345678A")) // any other letter is wrong
        assertFalse(Checksums.isValidSpanishDni("1234567Z"))  // wrong length
        // NIE reuses the same table after mapping X→0 / Y→1 / Z→2: X0000000 → number 0 → 'T'.
        assertTrue(Checksums.isValidSpanishNie("X0000000T"))
        assertFalse(Checksums.isValidSpanishNie("X0000000A"))
        assertFalse(Checksums.isValidSpanishNie("A0000000T")) // bad prefix
    }

    @Test
    fun `IMO ship number (weighted mod-10, published examples)`() {
        // External anchors: Wikipedia's IMO-number worked example 9074729, and the
        // RMS Queen Mary 2 (IMO 9241061).
        assertTrue(Checksums.isValidImoNumber("9074729"))
        assertTrue(Checksums.isValidImoNumber("IMO 9074729")) // prefix/space tolerated
        assertTrue(Checksums.isValidImoNumber("9241061"))
        assertFalse(Checksums.isValidImoNumber("9074728")) // wrong check digit
        assertFalse(Checksums.isValidImoNumber("907472"))  // wrong length
    }

    @Test
    fun `CUSIP reference (published securities)`() {
        // External anchor: Wikipedia's worked CUSIP list — Apple 037833100, Microsoft 594918104,
        // Cisco 17275R102 (letter in the base).
        assertTrue(Checksums.isValidCusip("037833100"))
        assertTrue(Checksums.isValidCusip("594918104"))
        assertTrue(Checksums.isValidCusip("17275R102"))
        assertFalse(Checksums.isValidCusip("037833101")) // check digit off by one
    }

    @Test
    fun `SEDOL reference (published examples)`() {
        // External anchor: Wikipedia's SEDOL examples — B0YBKJ7, 0263494, 0540528.
        assertTrue(Checksums.isValidSedol("B0YBKJ7"))
        assertTrue(Checksums.isValidSedol("0263494"))
        assertTrue(Checksums.isValidSedol("0540528"))
        assertFalse(Checksums.isValidSedol("B0YBKJ8")) // check digit off by one
        assertFalse(Checksums.isValidSedol("A0YBKJ7")) // vowel 'A' is not a legal SEDOL character
    }

    @Test
    fun `NPI reference (CMS published example)`() {
        // External anchor: the CMS NPI check-digit worked example — 1234567893.
        assertTrue(Checksums.isValidNpi("1234567893"))
        assertFalse(Checksums.isValidNpi("1234567890")) // check digit off by one
        assertFalse(Checksums.isValidNpi("123456789"))  // too short
    }

    @Test
    fun `IBAN mod-97 accepts known-valid and rejects corrupted`() {
        assertTrue(Checksums.isValidIbanMod97("GB82 WEST 1234 5698 7654 32"))
        assertTrue(Checksums.isValidIbanMod97("DE89370400440532013000"))
        assertTrue(Checksums.isValidIbanMod97("NL91ABNA0417164300"))
        assertFalse(Checksums.isValidIbanMod97("GB82WEST12345698765433")) // last digit changed
        assertFalse(Checksums.isValidIbanMod97("DE90370400440532013000")) // check digits changed
    }

    @Test
    fun `Luhn accepts known test PANs and rejects off-by-one`() {
        assertTrue(Checksums.isLuhnValid("4242424242424242"))
        assertTrue(Checksums.isLuhnValid("378282246310005"))
        assertFalse(Checksums.isLuhnValid("4242424242424241"))
    }

    @Test
    fun `Dutch 11-proef reference`() {
        assertTrue(Checksums.isValidElevenProof("123456782"))
        assertFalse(Checksums.isValidElevenProof("123456789"))
        assertFalse(Checksums.isValidElevenProof("000000000"))
    }

    @Test
    fun `Australian TFN reference`() {
        assertTrue(Checksums.isValidTfn("123456782"))
        assertFalse(Checksums.isValidTfn("123456781"))
    }

    @Test
    fun `Australian ABN reference (ABR sample)`() {
        assertTrue(Checksums.isValidAbn("51824753556"))
        assertFalse(Checksums.isValidAbn("51824753557"))
    }

    @Test
    fun `German VAT (USt-IdNr) reference`() {
        assertTrue(Checksums.isValidGermanVat("136695976"))
        assertFalse(Checksums.isValidGermanVat("136695975"))
        assertEquals(6, Checksums.mod1110CheckDigit("13669597"))
    }

    @Test
    fun `UK VAT modulo-97 reference`() {
        assertTrue(Checksums.isValidUkVat("980780684"))
        assertFalse(Checksums.isValidUkVat("980780685"))
    }

    @Test
    fun `Cyprus VAT check-letter reference`() {
        assertEquals('P', Checksums.cyprusVatCheckLetter("10259033"))
        assertTrue(Checksums.isValidCyprusVat("10259033P"))
        assertFalse(Checksums.isValidCyprusVat("10259033Q"))
    }

    @Test
    fun `ICAO 7-3-1 check digit reference`() {
        // Classic ICAO 9303 passport-number example: "L898902C" → check digit 3.
        assertEquals(3, Checksums.icao731CheckDigit("L898902C"))
    }

    @Test
    fun `ISO 6346 container reference`() {
        // Canonical ISO 6346 example CSQU3054383 → check digit 3.
        assertTrue(Checksums.isValidIso6346("CSQU3054383"))
        assertFalse(Checksums.isValidIso6346("CSQU3054384"))
    }

    @Test
    fun `Finnish ALV VAT reference`() {
        // python-stdnum reference: 20774740 is a valid Finnish VAT.
        assertTrue(Checksums.isValidFinnishVat("20774740"))
        assertFalse(Checksums.isValidFinnishVat("20774741"))
    }

    @Test
    fun `Danish CVR VAT reference`() {
        // python-stdnum reference: 13585628 is a valid Danish CVR.
        assertTrue(Checksums.isValidDanishVat("13585628"))
        assertFalse(Checksums.isValidDanishVat("13585629"))
    }

    @Test
    fun `Norwegian MVA orgnr reference`() {
        // python-stdnum reference: 988077917 is a valid Norwegian orgnr.
        assertTrue(Checksums.isValidNorwegianVat("988077917"))
        assertFalse(Checksums.isValidNorwegianVat("988077918"))
    }

    @Test
    fun `Spanish IBAN national BBAN control reference`() {
        // Well-known valid ES IBAN example.
        assertTrue(Checksums.isValidSpanishIbanBban("ES9121000418450200051332"))
        assertFalse(Checksums.isValidSpanishIbanBban("ES9121000418440200051332"))
    }
}
