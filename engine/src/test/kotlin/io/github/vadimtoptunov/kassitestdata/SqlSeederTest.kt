package io.github.vadimtoptunov.kassitestdata

import io.github.vadimtoptunov.kassitestdata.algo.Checksums
import io.github.vadimtoptunov.kassitestdata.codegen.SqlSeeder
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SqlSeederTest {

    private val cols = listOf("id", "full_name", "iban", "card_no", "email", "dob")

    @Test
    fun `emits N coherent INSERT rows mapped by column name, with valid iban and card`() {
        val sql = SqlSeeder.generateInserts("customers", cols, 3)
        val lines = sql.lines()
        assertEquals(3, lines.size)
        val prefix = "INSERT INTO customers (id, full_name, iban, card_no, email, dob) VALUES ("
        assertTrue(lines.all { it.startsWith(prefix) && it.endsWith(");") }, sql)

        // id is a 1-based sequence, unquoted
        assertTrue(lines[0].startsWith(prefix + "1, "))
        assertTrue(lines[2].startsWith(prefix + "3, "))

        // the iban column is a mod-97-valid IBAN, the card column a Luhn-valid 16-digit PAN
        val iban = Regex("'(DE[0-9 ]+)'").find(sql)!!.groupValues[1].replace(" ", "")
        assertTrue(Checksums.isValidIbanMod97(iban), "iban must pass mod-97: $iban")
        val card = Regex("'(\\d{16})'").find(sql)!!.groupValues[1]
        assertTrue(Checksums.isLuhnValid(card), "card must pass Luhn: $card")
        assertTrue(sql.contains("@example.com"))
    }

    @Test
    fun `is deterministic and safe on empty input`() {
        assertEquals(SqlSeeder.generateInserts("t", cols, 2), SqlSeeder.generateInserts("t", cols, 2))
        assertEquals("", SqlSeeder.generateInserts("t", emptyList(), 3))
        assertEquals("", SqlSeeder.generateInserts("t", cols, 0))
    }

    @Test
    fun `unknown columns get a stable quoted placeholder`() {
        val sql = SqlSeeder.generateInserts("t", listOf("widget_kind"), 1)
        assertTrue(sql.contains("'val_widget_kind_1'"), sql)
    }

    @Test
    fun `an isin column is filled with spec-valid ISO 6166 ISINs`() {
        val sql = SqlSeeder.generateInserts("securities", listOf("id", "isin"), 4)
        val isins = Regex("'([A-Z]{2}[A-Z0-9]{9}[0-9])'").findAll(sql).map { it.groupValues[1] }.toList()
        assertEquals(4, isins.size, sql)
        for (isin in isins) assertTrue(Checksums.isValidIsin(isin), "isin column must pass isValidIsin: $isin")
    }

    @Test
    fun `an ean column is filled with spec-valid EAN-13 barcodes`() {
        val sql = SqlSeeder.generateInserts("products", listOf("id", "ean"), 4)
        val eans = Regex("'(\\d{13})'").findAll(sql).map { it.groupValues[1] }.toList()
        assertEquals(4, eans.size, sql)
        for (ean in eans) assertTrue(Checksums.isValidEan13(ean), "ean column must pass isValidEan13: $ean")
    }

    @Test
    fun `an npi column is filled with spec-valid US NPIs`() {
        val sql = SqlSeeder.generateInserts("providers", listOf("id", "npi"), 4)
        val npis = Regex("'(\\d{10})'").findAll(sql).map { it.groupValues[1] }.toList()
        assertEquals(4, npis.size, sql)
        for (npi in npis) assertTrue(Checksums.isValidNpi(npi), "npi column must pass isValidNpi: $npi")
    }
}
