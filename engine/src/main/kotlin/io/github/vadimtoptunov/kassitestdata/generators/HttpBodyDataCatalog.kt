package io.github.vadimtoptunov.kassitestdata.generators

import io.github.vadimtoptunov.kassitestdata.algo.Checksums
import io.github.vadimtoptunov.kassitestdata.core.Country
import io.github.vadimtoptunov.kassitestdata.core.PersonaGenerator
import io.github.vadimtoptunov.kassitestdata.core.Rng
import io.github.vadimtoptunov.kassitestdata.data.IbanRegistry
import io.github.vadimtoptunov.kassitestdata.nacha.Nacha

/**
 * Curated subset of the shared engine for pasting straight into an HTTP request: raw
 * (unformatted) IBAN/PAN/BIC values, plus a coherent persona as a JSON object. Unlike
 * [TestDataCatalog] (built for human-readable insertion at a caret in any file), every value
 * here is either a bare token or valid JSON, so it drops directly into a `.http` request body
 * or header without further editing.
 */
object HttpBodyDataCatalog {

    fun items(): List<CatalogItem> {
        val items = mutableListOf<CatalogItem>()

        for (country in IbanRegistry.supportedCountries) {
            items += CatalogItem("IBAN", "IBAN (${country.code}) · valid · ${country.displayName}") { seed ->
                BankAccountGenerator.iban(country, Rng(seed), valid = true)
            }
            items += CatalogItem("IBAN", "IBAN (${country.code}) · invalid · ${country.displayName}") { seed ->
                BankAccountGenerator.iban(country, Rng(seed), valid = false)
            }
        }

        for (network in CardGenerator.Network.entries) {
            items += CatalogItem("Card", "PAN · ${network.displayName} · valid") { seed ->
                CardGenerator.pan(network, Rng(seed), valid = true)
            }
            items += CatalogItem("Card", "PAN · ${network.displayName} · invalid (fails Luhn)") { seed ->
                CardGenerator.pan(network, Rng(seed), valid = false)
            }
        }

        for (country in Country.entries.sortedBy { it.displayName }) {
            items += CatalogItem("BIC", "BIC (${country.code}) · ${country.displayName}") { seed ->
                BicGenerator.bic(country, Rng(seed))
            }
        }

        for (country in NATIONAL_ID_COUNTRIES) {
            items += CatalogItem("National ID", "National ID (${country.code}) · valid · ${country.displayName}") { seed ->
                NationalIdGenerator.generate(country, Rng(seed), valid = true)
            }
            items += CatalogItem("National ID", "National ID (${country.code}) · invalid · ${country.displayName}") { seed ->
                NationalIdGenerator.generate(country, Rng(seed), valid = false)
            }
        }

        for (country in TAX_ID_COUNTRIES) {
            items += CatalogItem("VAT / Tax ID", "VAT/Tax ID (${country.code}) · valid · ${country.displayName}") { seed ->
                TaxIdGenerator.generate(country, Rng(seed), valid = true)
            }
            items += CatalogItem("VAT / Tax ID", "VAT/Tax ID (${country.code}) · invalid · ${country.displayName}") { seed ->
                TaxIdGenerator.generate(country, Rng(seed), valid = false)
            }
        }

        items += CatalogItem("Routing number", "US routing number (ABA) · valid") { seed ->
            Nacha.generateRoutingNumber(Rng(seed))
        }
        items += CatalogItem("Routing number", "US routing number (ABA) · invalid") { seed ->
            val valid = Nacha.generateRoutingNumber(Rng(seed))
            valid.dropLast(1) + ((valid.last() - '0' + 1) % 10) // wrong check digit
        }

        items += CatalogItem("ISIN", "ISIN (ISO 6166) · valid") { seed -> isin(Rng(seed), valid = true) }
        items += CatalogItem("ISIN", "ISIN (ISO 6166) · invalid (bad check digit)") { seed -> isin(Rng(seed), valid = false) }

        items += CatalogItem("EAN-13", "EAN-13 / GTIN-13 · valid") { seed -> ean13(Rng(seed), valid = true) }
        items += CatalogItem("EAN-13", "EAN-13 / GTIN-13 · invalid (bad check digit)") { seed -> ean13(Rng(seed), valid = false) }

        items += CatalogItem("NPI", "US NPI (National Provider Identifier) · valid") { seed -> npi(Rng(seed), valid = true) }
        items += CatalogItem("NPI", "US NPI (National Provider Identifier) · invalid (bad check digit)") { seed -> npi(Rng(seed), valid = false) }

        for (country in Country.entries.sortedBy { it.displayName }) {
            items += CatalogItem("Persona", "Persona JSON (${country.code}) · ${country.displayName}") { seed ->
                personaJson(country, seed)
            }
        }

        // Opaque identifiers commonly sent as resource IDs / idempotency keys in request bodies & headers.
        // The time-ordered forms take a timestamp derived from the seed, so a seeded insert stays
        // reproducible (an unseeded insert uses the wall clock for a genuinely fresh, current value).
        items += CatalogItem("Identifier", "UUID v4 (random)") { seed -> IdToolkit.uuidV4(Rng(seed)) }
        items += CatalogItem("Identifier", "UUID v7 (time-ordered)") { seed ->
            IdToolkit.uuidV7(Rng(seed), timestampFor(seed))
        }
        items += CatalogItem("Identifier", "ULID") { seed -> IdToolkit.ulid(Rng(seed), timestampFor(seed)) }
        items += CatalogItem("Identifier", "NanoID") { seed -> IdToolkit.nanoId(Rng(seed)) }

        return items
    }

    // A deterministic, plausibly-recent timestamp for seeded inserts; the wall clock when unseeded.
    private const val TS_BASE_MS = 1_700_000_000_000L // 2023-11-14, a fixed base for seeded reproducibility
    private fun timestampFor(seed: Long?): Long =
        if (seed == null) System.currentTimeMillis() else TS_BASE_MS + Math.floorMod(seed, 86_400_000L)

    // Countries with a national-ID / tax-ID scheme in the engine (v1).
    private val NATIONAL_ID_COUNTRIES = listOf(Country.NL, Country.DE, Country.AU, Country.GB, Country.CY)
    private val TAX_ID_COUNTRIES = listOf(Country.CY, Country.DE, Country.NL, Country.GB, Country.AU)

    private fun personaJson(country: Country, seed: Long?): String {
        val persona = PersonaGenerator.generate(country, seed)
        return buildString {
            appendLine("{")
            appendLine("  \"fullName\": \"${persona.fullName.jsonEscaped()}\",")
            appendLine("  \"dateOfBirth\": \"${persona.dateOfBirth}\",")
            appendLine("  \"country\": \"${persona.country.code}\",")
            appendLine("  \"address\": \"${persona.address.jsonEscaped()}\",")
            appendLine("  \"bankAccount\": \"${persona.bankValue.jsonEscaped()}\",")
            append("  \"bic\": \"${persona.bic}\"")
            if (persona.nationalId != null) append(",\n  \"nationalId\": \"${persona.nationalId}\"")
            if (persona.taxId != null) append(",\n  \"taxId\": \"${persona.taxId}\"")
            append("\n}")
        }
    }

    private fun String.jsonEscaped(): String = replace("\\", "\\\\").replace("\"", "\\\"")

    // ISO 6166 ISIN: 2-letter prefix + 9 alnum + Luhn check over the letter-expanded body; invalid flips it.
    private const val ISIN_ALNUM = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ"
    private fun isin(rng: Rng, valid: Boolean): String {
        val first11 = buildString {
            repeat(2) { append('A' + rng.int(26)) }
            repeat(9) { append(ISIN_ALNUM[rng.int(ISIN_ALNUM.length)]) }
        }
        val expanded = buildString { for (ch in first11) if (ch in '0'..'9') append(ch) else append(ch - 'A' + 10) }
        val cd = Checksums.luhnCheckDigit(expanded)
        return first11 + (if (valid) cd else (cd + 1) % 10)
    }

    // EAN-13 / GTIN-13: 12 digits + GS1 alternating-1,3 mod-10 check digit; invalid flips it.
    private fun ean13(rng: Rng, valid: Boolean): String {
        val d = CharArray(12) { '0' + rng.int(10) }
        var sum = 0
        for (i in 0..11) sum += (d[i] - '0') * if (i % 2 == 0) 1 else 3
        val cd = (10 - sum % 10) % 10
        return String(d) + (if (valid) cd else (cd + 1) % 10)
    }

    // US NPI: 10 digits whose check digit is a Luhn over the mandated 80840 prefix; invalid flips it.
    private fun npi(rng: Rng, valid: Boolean): String {
        val d = CharArray(9) { '0' + rng.int(10) }
        val cd = Checksums.luhnCheckDigit("80840" + String(d))
        return String(d) + (if (valid) cd else (cd + 1) % 10)
    }
}
