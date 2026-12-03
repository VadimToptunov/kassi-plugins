package io.github.vadimtoptunov.kassitestdata.codegen

import io.github.vadimtoptunov.kassitestdata.algo.Checksums
import io.github.vadimtoptunov.kassitestdata.core.Country
import io.github.vadimtoptunov.kassitestdata.core.Rng
import io.github.vadimtoptunov.kassitestdata.data.IbanRegistry
import io.github.vadimtoptunov.kassitestdata.generators.BankAccountGenerator
import io.github.vadimtoptunov.kassitestdata.generators.CardGenerator
import io.github.vadimtoptunov.kassitestdata.generators.NationalIdGenerator

/**
 * Emits an idiomatic Go table-driven test whose cases are spec-valid values (and their invalid
 * variants) from the shared engine — the fixtures a hand-rolled faker can't give you, because ours pass
 * the real checksum. Pure string in/out (deterministic under a seed), so it is unit-testable and the
 * IDE module only has to drop the text at the caret. A sibling of the pytest/TS emitters.
 */
object GoTableTestGen {

    enum class Kind(val funcName: String, val field: String) {
        IBAN("ValidateIBAN", "iban"),
        CARD("ValidateCard", "card"),
        NATIONAL_ID("ValidateNationalID", "id"),
        VIN("ValidateVIN", "vin"),
        ISBN10("ValidateISBN10", "isbn"),
        ISSN("ValidateISSN", "issn"),
        ISIN("ValidateISIN", "isin"),
        EAN13("ValidateEAN13", "ean"),
        NPI("ValidateNPI", "npi"),
    }

    // Countries whose national-ID scheme the engine validates (checksum-backed).
    private val NATIONAL_ID_COUNTRIES = listOf(Country.NL, Country.DE, Country.AU, Country.GB, Country.CY)

    // ISO 3779 VIN alphabet: digits + A–Z excluding I, O and Q (never used, to avoid 1/0 confusion).
    private const val VIN_ALPHABET = "0123456789ABCDEFGHJKLMNPRSTUVWXYZ"

    // ISIN body alphabet (positions 3–11): digits + all 26 letters.
    private const val ALNUM = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ"

    /** Build a 12-char ISIN (2-letter prefix + 9 alnum + Luhn check over the letter-expanded body); flips the check when invalid. */
    private fun isin(rng: Rng, valid: Boolean): String {
        val first11 = buildString {
            repeat(2) { append('A' + rng.int(26)) }
            repeat(9) { append(ALNUM[rng.int(ALNUM.length)]) }
        }
        val expanded = buildString { for (c in first11) if (c in '0'..'9') append(c) else append(c - 'A' + 10) }
        val cd = Checksums.luhnCheckDigit(expanded)
        return first11 + (if (valid) cd else (cd + 1) % 10)
    }

    /** Build a 13-digit EAN-13/GTIN-13 with the GS1 alternating 1,3 mod-10 check digit; flips it when invalid. */
    private fun ean13(rng: Rng, valid: Boolean): String {
        val d = CharArray(12) { '0' + rng.int(10) }
        var sum = 0
        for (i in 0..11) sum += (d[i] - '0') * if (i % 2 == 0) 1 else 3
        val cd = (10 - sum % 10) % 10
        return String(d) + (if (valid) cd else (cd + 1) % 10)
    }

    /** Build a 10-digit US NPI with a Luhn check over the mandated 80840 prefix; flips the check when invalid. */
    private fun npi(rng: Rng, valid: Boolean): String {
        val d = CharArray(9) { '0' + rng.int(10) }
        val cd = Checksums.luhnCheckDigit("80840" + String(d))
        return String(d) + (if (valid) cd else (cd + 1) % 10)
    }

    /** Build a 17-char VIN with the engine's own position-9 check character; [valid]=false flips it. */
    private fun vin(rng: Rng, valid: Boolean): String {
        val b = CharArray(17) { VIN_ALPHABET[rng.int(VIN_ALPHABET.length)] }
        b[8] = Checksums.vinCheckChar(String(b))
        if (!valid) b[8] = if (b[8] == '0') '1' else '0' // any char != the real check char → fails isValidVin
        return String(b)
    }

    /** Build a 10-char ISBN-10 with the engine's own mod-11 check character; [valid]=false flips it. */
    private fun isbn10(rng: Rng, valid: Boolean): String {
        val body = CharArray(9) { '0' + rng.int(10) }
        val check = Checksums.isbn10CheckChar(String(body))
        val last = if (valid) check else if (check == '0') '1' else '0' // any char != the real check → fails
        return String(body) + last
    }

    /** Build a canonical NNNN-NNNC ISSN with the engine's own mod-11 check character; [valid]=false flips it. */
    private fun issn(rng: Rng, valid: Boolean): String {
        val body = CharArray(7) { '0' + rng.int(10) }
        val check = Checksums.issnCheckChar(String(body))
        val last = if (valid) check else if (check == '0') '1' else '0' // any char != the real check → fails
        val s = String(body) + last
        return s.substring(0, 4) + "-" + s.substring(4) // ISO 3297 hyphenated form
    }

    /** One `{name, input, valid}` row of the generated table. */
    data class Case(val name: String, val input: String, val valid: Boolean)

    /** The cases the generator will emit for [kind] — exposed so tests can assert their validity. */
    fun cases(kind: Kind, seed: Long = 42L): List<Case> = when (kind) {
        Kind.IBAN -> IbanRegistry.supportedCountries.take(4).flatMap { c ->
            listOf(
                Case("${c.code} valid", BankAccountGenerator.iban(c, Rng(seed), valid = true), true),
                Case("${c.code} bad checksum", BankAccountGenerator.iban(c, Rng(seed), valid = false), false),
            )
        }
        Kind.CARD -> CardGenerator.Network.entries.flatMap { n ->
            listOf(
                Case("${n.displayName} valid", CardGenerator.pan(n, Rng(seed), valid = true), true),
                Case("${n.displayName} fails Luhn", CardGenerator.pan(n, Rng(seed), valid = false), false),
            )
        }
        Kind.NATIONAL_ID -> NATIONAL_ID_COUNTRIES.flatMap { c ->
            listOf(
                Case("${c.code} valid", NationalIdGenerator.generate(c, Rng(seed), valid = true), true),
                Case("${c.code} invalid", NationalIdGenerator.generate(c, Rng(seed), valid = false), false),
            )
        }
        Kind.VIN -> (0 until 4).flatMap { i ->
            listOf(
                Case("VIN sample ${i + 1} valid", vin(Rng(seed + i), valid = true), true),
                Case("VIN sample ${i + 1} bad check char", vin(Rng(seed + i), valid = false), false),
            )
        }
        Kind.ISBN10 -> (0 until 4).flatMap { i ->
            listOf(
                Case("ISBN-10 sample ${i + 1} valid", isbn10(Rng(seed + i), valid = true), true),
                Case("ISBN-10 sample ${i + 1} bad check char", isbn10(Rng(seed + i), valid = false), false),
            )
        }
        Kind.ISSN -> (0 until 4).flatMap { i ->
            listOf(
                Case("ISSN sample ${i + 1} valid", issn(Rng(seed + i), valid = true), true),
                Case("ISSN sample ${i + 1} bad check char", issn(Rng(seed + i), valid = false), false),
            )
        }
        Kind.ISIN -> (0 until 4).flatMap { i ->
            listOf(
                Case("ISIN sample ${i + 1} valid", isin(Rng(seed + i), valid = true), true),
                Case("ISIN sample ${i + 1} bad check digit", isin(Rng(seed + i), valid = false), false),
            )
        }
        Kind.EAN13 -> (0 until 4).flatMap { i ->
            listOf(
                Case("EAN-13 sample ${i + 1} valid", ean13(Rng(seed + i), valid = true), true),
                Case("EAN-13 sample ${i + 1} bad check digit", ean13(Rng(seed + i), valid = false), false),
            )
        }
        Kind.NPI -> (0 until 4).flatMap { i ->
            listOf(
                Case("NPI sample ${i + 1} valid", npi(Rng(seed + i), valid = true), true),
                Case("NPI sample ${i + 1} bad check digit", npi(Rng(seed + i), valid = false), false),
            )
        }
    }

    /** A complete, compilable Go table-driven test for [kind] (idiomatic tab indentation). */
    fun generate(kind: Kind, seed: Long = 42L): String {
        val fn = kind.funcName
        val f = kind.field
        val sb = StringBuilder()
        sb.append("package validation_test\n\n")
        sb.append("import \"testing\"\n\n")
        sb.append("// $fn is the function under test — replace with your implementation.\n")
        sb.append("func Test$fn(t *testing.T) {\n")
        sb.append("\ttests := []struct {\n")
        sb.append("\t\tname  string\n")
        sb.append("\t\t$f  string\n")
        sb.append("\t\tvalid bool\n")
        sb.append("\t}{\n")
        for (c in cases(kind, seed)) sb.append("\t\t{${goString(c.name)}, ${goString(c.input)}, ${c.valid}},\n")
        sb.append("\t}\n")
        sb.append("\tfor _, tt := range tests {\n")
        sb.append("\t\tt.Run(tt.name, func(t *testing.T) {\n")
        sb.append("\t\t\tif got := $fn(tt.$f); got != tt.valid {\n")
        sb.append("\t\t\t\tt.Errorf(\"$fn(%q) = %v, want %v\", tt.$f, got, tt.valid)\n")
        sb.append("\t\t\t}\n")
        sb.append("\t\t})\n")
        sb.append("\t}\n")
        sb.append("}\n")
        return sb.toString()
    }

    private fun goString(s: String): String = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
}
