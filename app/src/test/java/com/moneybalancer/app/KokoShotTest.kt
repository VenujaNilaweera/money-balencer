package com.moneybalancer.app

import com.moneybalancer.app.logic.TextPiece
import com.moneybalancer.app.logic.readKoko
import com.moneybalancer.app.logic.showsKoko
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KokoShotTest {
    private val today = LocalDate.of(2026, 12, 28)

    /** One line of the screen per string; "|" puts texts side by side, and "#" makes a large one. */
    private fun screen(vararg lines: String) = lines.flatMapIndexed { row, line ->
        line.split('|').mapIndexed { column, text ->
            val top = row * 50f
            TextPiece(text.trim().removePrefix("#"), column * 300f, top, column * 300f + 250, top + if (text.trim().startsWith("#")) 44 else 28)
        }
    }

    private fun days(vararg days: String) = days.map(LocalDate::parse)

    @Test fun `a list of three payments is read`() {
        val shot = readKoko(
            screen(
                "19:29 | 29%", "Order Details", "#Nolimit", "Order No 48210377", "Total | LKR 9,000.00", "Installments",
                "1st installment | LKR 3,000.00", "28 Dec 2026 | Paid", "2nd installment | LKR 3,000.00", "27 Jan 2027 | Upcoming",
                "3rd installment | LKR 3,000.00", "26 Feb 2027 | Upcoming",
            ),
            today,
        )
        assertEquals("Nolimit", shot.shop)
        assertEquals(9_000_00L, shot.totalCents)
        assertEquals(days("2026-12-28", "2027-01-27", "2027-02-26"), shot.days)
    }

    @Test fun `payments side by side are read`() {
        val shot = readKoko(
            screen("koko", "Merchant: Softlogic Life", "Rs 1,666.67 | Rs 1,666.67 | Rs 1,666.66", "Dec 10 | Jan 9 | Feb 8", "Available limit | Rs 45,000.00"), today,
        )
        assertEquals("Softlogic Life", shot.shop)
        assertEquals(5_000_00L, shot.totalCents)
        assertEquals(days("2026-12-10", "2027-01-09", "2027-02-08"), shot.days)
    }

    @Test fun `missing dates are worked out from the one there is`() {
        val next = readKoko(screen("Store", "Carnage", "Installment 2 of 3", "LKR 2,500.00 due 15 Jan 2027"), today)
        assertEquals("Carnage", next.shop)
        assertEquals(7_500_00L, next.totalCents)
        assertEquals(days("2026-12-16", "2027-01-15", "2027-02-14"), next.days)
        val bought = readKoko(screen("Purchase date 2026-12-20", "Total LKR 6,000.00"), today)
        assertEquals(days("2026-12-20", "2027-01-19", "2027-02-18"), bought.days)
        val checkout = readKoko(screen("Pay now LKR 1,000.00", "in 30 days LKR 1,000.00", "in 60 days LKR 1,000.00"), today)
        assertEquals(3_000_00L, checkout.totalCents)
        assertEquals(days("2026-12-28", "2027-01-27", "2027-02-26"), checkout.days)
        assertTrue(readKoko(screen("Hello there"), today).isEmpty)
        assertNull(readKoko(screen("Hello there"), today).days)
    }

    @Test fun `words inside a name are not labels`() {
        val shot = readKoko(screen("Coffee Club | LKR 4,500.00", "Next payment 27 Jan 2027 | LKR 1,500.00"), today)
        assertEquals("Coffee Club", shot.shop)
        assertEquals(4_500_00L, shot.totalCents)
    }

    @Test fun `a bill paid with Koko stays a bill`() {
        assertFalse(showsKoko(screen("SEASIDE STORES", "28/12/2026 14:20", "TOTAL 4,500.00", "KOKO 4,500.00"), today))
        assertTrue(showsKoko(screen("KOKO", "Nolimit", "LKR 3,000.00 due 27 Jan 2027"), today))
        assertFalse(showsKoko(screen("CLOTHING", "28 Dec 2026", "TOTAL 4,500.00"), today))
    }
}
