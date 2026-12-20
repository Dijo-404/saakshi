package saakshi.shared.earnings

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import saakshi.shared.time.Ist
import java.io.File
import java.time.LocalDate

class BankSmsTest {
    private val shared = Ist.startOf(LocalDate.of(2026, 12, 20)) + 15 * 3_600_000L
    private val samples = Json.parseToJsonElement(File("../samples/bank_sms.json").readText())
        .jsonObject.getValue("samples").jsonArray.map { it.jsonObject }

    @Test
    fun samples() {
        assertEquals(12, samples.size)
        for (s in samples) {
            val id = s.getValue("id").jsonPrimitive.content
            val got = BankSms.parse(s.getValue("text").jsonPrimitive.content, shared)
            val expect = s.getValue("expect")
            if (expect is JsonNull) {
                assertNull(id, got)
                continue
            }
            val e = expect.jsonObject
            assertNotNull(id, got)
            assertEquals(id, e.getValue("amountPaise").jsonPrimitive.long, got!!.amountPaise)
            assertEquals(id, e.getValue("account").jsonPrimitive.content, got.account)
            val day = e.getValue("day").jsonPrimitive.contentOrNull?.let(LocalDate::parse)
            assertEquals(id, day ?: Ist.date(shared), Ist.date(got.time))
            assertEquals(id, day != null, got.dated)
            assertEquals(id, 16, got.refHash.length)
        }
    }

    @Test
    fun passportTextIsNotACredit() {
        assertNull(BankSms.parse("SAAKSHI1.eyJ2IjoxfQ.credited Rs 100", shared))
        assertNull(BankSms.parse("{\"note\":\"Rs 100 credited\"}", shared))
    }

    @Test
    fun balanceIsNotTheAmount() {
        val c = BankSms.parse("Avl Bal Rs 9,999.00. Rs 250 credited to A/c XX1111 on 20-12-26", shared)
        assertEquals(25_000L, c!!.amountPaise)
    }

    @Test
    fun refHashDedupesAndDiffers() {
        val a = BankSms.parse("Rs 100 credited to A/c XX1111. UPI Ref 123456789012", shared)!!
        val b = BankSms.parse("INR 100.00 credited to a/c **1111, UPI Ref 123456789012", shared)!!
        val c = BankSms.parse("Rs 100 credited to A/c XX1111. UPI Ref 123456789013", shared)!!
        assertEquals(a.refHash, b.refHash)
        assertNotEquals(a.refHash, c.refHash)
    }

    @Test
    fun invalidDateFallsBackToShareDay() {
        val c = BankSms.parse("Rs 100 credited to A/c XX1111 on 31-02-26", shared)!!
        assertFalse(c.dated)
        assertEquals(Ist.date(shared), Ist.date(c.time))
    }

    @Test
    fun rejectsZeroAndHuge() {
        assertNull(BankSms.parse("Rs 0 credited to A/c XX1111", shared))
        assertNull(BankSms.parse("Rs 9,00,00,000 credited to A/c XX1111", shared))
        assertTrue(BankSms.parse("Rs 1 credited to A/c XX1111", shared) != null)
    }
}
