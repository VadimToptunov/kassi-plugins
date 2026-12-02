package io.github.vadimtoptunov.kassitestdata.inspect

import io.github.vadimtoptunov.kassitestdata.algo.Checksums
import io.github.vadimtoptunov.kassitestdata.algo.CryptoChecksums
import io.github.vadimtoptunov.kassitestdata.codec.Codec
import io.github.vadimtoptunov.kassitestdata.core.Country
import io.github.vadimtoptunov.kassitestdata.core.Rng
import io.github.vadimtoptunov.kassitestdata.data.IbanRegistry
import io.github.vadimtoptunov.kassitestdata.generators.BankAccountGenerator
import io.github.vadimtoptunov.kassitestdata.generators.CardGenerator
import io.github.vadimtoptunov.kassitestdata.generators.UsSsnGenerator
import kotlin.math.absoluteValue

/**
 * Replaces PII in a blob (a log, JSON, CSV, or fixture) with **valid-synthetic** equivalents so the
 * repro you attach to a ticket stays reproducible but carries no real data. Unlike a redactor, the
 * replacements pass the real checksum (card Luhn, IBAN mod-97) — and unlike [LeakGuard] (an always-on
 * inspection that flags only *real* leaks), this is an on-demand whole-text sanitizer for everything.
 *
 * Deterministic + coherent: the same original value always maps to the same replacement (seeded by the
 * value), so relationships in the data survive. Detection runs once on the original text and all
 * replacements are spliced in a single pass, so a replacement is never itself re-processed.
 */
object PiiAnonymizer {

    data class Result(val text: String, val count: Int)

    private val EMAIL = Regex("""\b[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}\b""")
    private val PAN = Regex("""(?<![\w.-])[0-9][0-9 -]{10,23}[0-9](?![\w.-])""")
    private val IBAN = Regex("""\b[A-Z]{2}\d{2}[A-Z0-9]{11,30}\b""", RegexOption.IGNORE_CASE)
    private val SSN = Regex("""\b\d{3}-\d{2}-\d{4}\b""")
    private val BTC_ADDRESS = Regex("""(?<![A-Za-z0-9])[13][a-km-zA-HJ-NP-Z1-9]{25,34}(?![A-Za-z0-9])""")
    private val ETH_ADDRESS = Regex("""(?<![0-9A-Za-z])0x[0-9a-fA-F]{40}(?![0-9A-Za-z])""")
    private val IPV4 = Regex(
        """(?<![\w.])(?:(?:25[0-5]|2[0-4]\d|1\d\d|[1-9]?\d)\.){3}(?:25[0-5]|2[0-4]\d|1\d\d|[1-9]?\d)(?![\w.])"""
    )
    // North American Numbering Plan: optional +1, area + office each lead with 2-9 (N), then 4 line digits.
    private val NANP_PHONE = Regex(
        """(?<![\w+])(?:\+?1[-. ]?)?(?:\([2-9]\d{2}\)|[2-9]\d{2})[-. ]?[2-9]\d{2}[-. ]?\d{4}(?![\w])"""
    )

    fun anonymize(text: String): Result {
        val cache = HashMap<String, String>()
        val repls = ArrayList<Pair<IntRange, String>>()

        fun collect(regex: Regex, synth: (String) -> String?) {
            for (m in regex.findAll(text)) {
                val rep = cache[m.value] ?: synth(m.value)?.also { cache[m.value] = it } ?: continue
                repls.add(m.range to rep)
            }
        }

        collect(EMAIL) { "user${it.hashCode().absoluteValue % 100000}@example.com" } // example.com is RFC 2606 reserved
        collect(IBAN) { orig ->
            val compact = orig.uppercase().filter { it.isLetterOrDigit() }
            if (!Checksums.isValidIbanMod97(compact)) return@collect null
            val country = Country.fromCode(compact.take(2))?.takeIf { it in IbanRegistry.supportedCountries } ?: return@collect null
            BankAccountGenerator.iban(country, seed(orig), valid = true)
        }
        collect(PAN) { orig ->
            val digits = orig.filter { it.isDigit() }
            if (digits.length !in 12..19 || !Checksums.isLuhnValid(digits)) return@collect null
            CardGenerator.pan(CardGenerator.Network.VISA, seed(orig), valid = true)
        }
        collect(SSN) { UsSsnGenerator.generate(seed(it)) }
        collect(BTC_ADDRESS) { orig ->
            if (Codec.base58CheckDecode(orig) == null) return@collect null // only mask a checksum-valid address
            val rng = seed(orig)
            Codec.base58CheckEncode(ByteArray(21) { if (it == 0) 0 else rng.int(256).toByte() }) // 0x00 (P2PKH) + 20 bytes
        }
        collect(ETH_ADDRESS) { orig ->
            if (!CryptoChecksums.isValidEip55(orig)) return@collect null // only a correctly EIP-55-checksummed address
            val rng = seed(orig)
            val hex = buildString { repeat(40) { append("0123456789abcdef"[rng.int(16)]) } }
            "0x" + CryptoChecksums.toEip55(hex) // re-checksum so the replacement is itself valid EIP-55
        }
        collect(IPV4) { orig ->
            "192.0.2.${seed(orig).intInRange(1, 254)}" // RFC 5737 TEST-NET-1, reserved for documentation
        }
        collect(NANP_PHONE) { orig ->
            val rng = seed(orig)
            // Office code 555 + line 0100-0199 is the block reserved for fictional use (NANPA).
            "(${rng.intInRange(2, 9)}${rng.digits(2)}) 555-01${"%02d".format(rng.int(100))}"
        }

        // Splice non-overlapping replacements in one pass (earliest start wins; ties keep the longer match).
        repls.sortWith(compareBy({ it.first.first }, { -it.first.last }))
        val sb = StringBuilder()
        var pos = 0
        var count = 0
        for ((range, rep) in repls) {
            if (range.first < pos) continue
            sb.append(text, pos, range.first).append(rep)
            pos = range.last + 1
            count++
        }
        sb.append(text, pos, text.length)
        return Result(sb.toString(), count)
    }

    private fun seed(value: String): Rng = Rng(value.hashCode().toLong())
}
