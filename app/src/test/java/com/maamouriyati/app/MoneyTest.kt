package com.maamouriyati.app

import com.maamouriyati.app.data.money
import com.maamouriyati.app.data.moneyPlain
import com.maamouriyati.app.data.parseMoney
import org.junit.Assert.assertEquals
import org.junit.Test

/** حساب الفلوس: كل المبالغ Long بالقروش، ممنوع أي Float/Double في الطريق. */
class MoneyTest {

    @Test
    fun parses_plain_decimal() {
        assertEquals(1250L, parseMoney("12.50"))
        assertEquals(100L, parseMoney("1"))
        assertEquals(50L, parseMoney("0.50"))
    }

    @Test
    fun parses_thousands_separator() {
        assertEquals(123456L, parseMoney("1,234.56"))
        assertEquals(1234567L, parseMoney("12,345.67"))
    }

    @Test
    fun parses_arabic_indic_digits() {
        assertEquals(1500L, parseMoney("١٥"))
        assertEquals(12345L, parseMoney("١٢٣.٤٥"))
        assertEquals(750L, parseMoney("٧٫٥٠"))
    }

    @Test
    fun parses_empty_and_garbage_to_zero() {
        assertEquals(0L, parseMoney(""))
        assertEquals(0L, parseMoney("   "))
        assertEquals(0L, parseMoney("abc"))
    }

    @Test
    fun rounds_half_up_to_piastre() {
        assertEquals(1235L, parseMoney("12.345"))
        assertEquals(1234L, parseMoney("12.344"))
    }

    @Test
    fun formats_for_display() {
        assertEquals("1,234.56 ج.م", money(123456L))
        assertEquals("0.00 ج.م", money(0L))
        assertEquals("1,234.56", moneyPlain(123456L))
    }

    @Test
    fun repeated_small_amounts_do_not_drift() {
        var total = 0L
        repeat(10) { total += parseMoney("0.10") }
        assertEquals(100L, total)
        assertEquals("1.00 ج.م", money(total))

        var total3 = 0L
        repeat(3) { total3 += parseMoney("33.33") }
        assertEquals(9999L, total3)
        assertEquals("99.99 ج.م", money(total3))
    }

    @Test
    fun negative_is_representable() {
        assertEquals(-1250L, parseMoney("-12.50"))
        assertEquals("-12.50 ج.م", money(-1250L))
    }
}
