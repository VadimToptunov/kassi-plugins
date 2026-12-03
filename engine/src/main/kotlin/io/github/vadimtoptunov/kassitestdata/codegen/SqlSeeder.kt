package io.github.vadimtoptunov.kassitestdata.codegen

import io.github.vadimtoptunov.kassitestdata.algo.Checksums
import io.github.vadimtoptunov.kassitestdata.core.Country
import io.github.vadimtoptunov.kassitestdata.core.Persona
import io.github.vadimtoptunov.kassitestdata.core.PersonaGenerator
import io.github.vadimtoptunov.kassitestdata.core.Rng
import io.github.vadimtoptunov.kassitestdata.generators.CardGenerator

/**
 * Emits `INSERT` statements that fill a table with N **coherent, spec-valid** rows: each row is one
 * synthetic [PersonaGenerator] persona, and each column is mapped to a persona field by its name
 * (`iban`, `card`, `email`, `dob`, `name`, `vat`, `bic`, `id`, `amount`, …). Validity comes from the
 * shared, tested engine (IBAN mod-97, card Luhn); one persona per row keeps the row internally
 * consistent. Pure and deterministic under a seed — the DataGrip surface only drops the text.
 */
object SqlSeeder {

    fun generateInserts(
        table: String,
        columns: List<String>,
        rows: Int,
        seed: Long = 42L,
        country: Country = Country.DE,
    ): String {
        val cols = columns.map { it.trim() }.filter { it.isNotEmpty() }
        if (cols.isEmpty() || rows <= 0) return ""
        val colList = cols.joinToString(", ")
        val sb = StringBuilder()
        for (i in 0 until rows) {
            val persona = PersonaGenerator.generate(country, seed + i)
            val values = cols.joinToString(", ") { sqlValue(it, persona, i) }
            sb.append("INSERT INTO ").append(table).append(" (").append(colList).append(") VALUES (")
                .append(values).append(");\n")
        }
        return sb.toString().trimEnd()
    }

    /** Map a column to a SQL literal by name; unknown columns get a stable placeholder string. */
    private fun sqlValue(column: String, persona: Persona, rowIndex: Int): String {
        val c = column.lowercase()
        return when {
            c == "id" || c.endsWith("_id") -> (rowIndex + 1).toString()
            c.contains("isin") -> str(isinFor(persona))
            c.contains("ean") || c.contains("gtin") || c.contains("barcode") -> str(ean13For(persona))
            c.contains("npi") -> str(npiFor(persona))
            c.contains("iban") || c.contains("account") -> str(persona.bankValue)
            c.contains("card") || c.contains("pan") -> str(cardFor(persona))
            c.contains("bic") || c.contains("swift") -> str(persona.bic)
            c.contains("email") || c.contains("mail") -> str(emailFor(persona, rowIndex))
            c.contains("vat") || c.contains("tax") -> persona.taxId?.let { str(it) } ?: "NULL"
            c.contains("name") -> str(persona.fullName)
            c.contains("dob") || c.contains("birth") || c.contains("date") -> str(persona.dateOfBirth.toString())
            c.contains("address") || c.contains("street") -> str(persona.address)
            c.contains("amount") || c.contains("price") || c.contains("balance") -> "%d.%02d".format(rowIndex + 10, rowIndex % 100)
            else -> str("val_${column}_${rowIndex + 1}")
        }
    }

    // The persona carries an IBAN + BIC but no card, so derive a Luhn-valid card deterministically from it.
    private fun cardFor(persona: Persona): String =
        CardGenerator.pan(CardGenerator.Network.VISA, Rng(persona.bankValue.hashCode().toLong()), valid = true)

    // ISO 6166 ISIN: 2-letter prefix + 9 alnum + Luhn check over the letter-expanded body. Derived
    // deterministically from the persona so the column is stable; the value passes Checksums.isValidIsin.
    private const val ISIN_ALNUM = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ"
    private fun isinFor(persona: Persona): String {
        val rng = Rng(persona.bankValue.hashCode().toLong() * 31 + 1)
        val first11 = buildString {
            repeat(2) { append('A' + rng.int(26)) }
            repeat(9) { append(ISIN_ALNUM[rng.int(ISIN_ALNUM.length)]) }
        }
        val expanded = buildString { for (ch in first11) if (ch in '0'..'9') append(ch) else append(ch - 'A' + 10) }
        return first11 + Checksums.luhnCheckDigit(expanded)
    }

    // EAN-13 / GTIN-13: 12 digits + GS1 alternating-1,3 mod-10 check digit; passes Checksums.isValidEan13.
    private fun ean13For(persona: Persona): String {
        val rng = Rng(persona.bankValue.hashCode().toLong() * 31 + 2)
        val d = CharArray(12) { '0' + rng.int(10) }
        var sum = 0
        for (i in 0..11) sum += (d[i] - '0') * if (i % 2 == 0) 1 else 3
        return String(d) + ((10 - sum % 10) % 10)
    }

    // US NPI: 10 digits whose check digit is a Luhn over the mandated 80840 prefix; passes Checksums.isValidNpi.
    private fun npiFor(persona: Persona): String {
        val rng = Rng(persona.bankValue.hashCode().toLong() * 31 + 3)
        val d = CharArray(9) { '0' + rng.int(10) }
        return String(d) + Checksums.luhnCheckDigit("80840" + String(d))
    }
    private fun emailFor(persona: Persona, rowIndex: Int): String {
        val slug = persona.fullName.lowercase().replace(Regex("[^a-z0-9]+"), ".").trim('.')
        return "$slug$rowIndex@example.com" // example.com is RFC 2606 reserved
    }

    private fun str(value: String): String = "'" + value.replace("'", "''") + "'"
}
