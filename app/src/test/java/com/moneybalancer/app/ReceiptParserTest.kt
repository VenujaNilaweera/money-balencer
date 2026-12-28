package com.moneybalancer.app

import com.moneybalancer.app.logic.Receipt
import com.moneybalancer.app.logic.TextPiece
import com.moneybalancer.app.logic.findDate
import com.moneybalancer.app.logic.findTime
import com.moneybalancer.app.logic.parseReceipt
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReceiptParserTest {
    private val today = LocalDate.of(2026, 12, 28)

    /** Lays text out like a bill. "|" splits a line into left and right pieces, a little uneven. */
    private fun read(bill: String): Receipt = parseReceipt(
        bill.trimIndent().lines().flatMapIndexed { row, line ->
            line.split("|").mapIndexed { col, text ->
                val top = row * 40f + col * 6f
                TextPiece(text.trim(), col * 300f, top, col * 300f + 200f, top + 28f)
            }
        }.shuffled(java.util.Random(7)),
        today,
    )

    @Test fun supermarketBill() {
        val r = read(
            """
            KEELLS SUPER
            Tax Invoice
            Tel: 011 2303500
            Date: 27/12/2026|Time: 18:42:10
            EGGS 10S|1 x 480.00|480.00
            MILK 1L|2 x 470.00|940.00
            SUB TOTAL|1,420.00
            TOTAL DISCOUNT|20.00
            NET TOTAL|1,400.00
            CASH|2,000.00
            CHANGE|600.00
            """,
        )
        assertEquals(1_400_00L, r.cents)
        assertEquals("NET TOTAL 1,400.00", r.amountLine)
        assertTrue(r.amountIsTotal)
        assertEquals(LocalDate.of(2026, 12, 27), r.date)
        assertEquals(LocalTime.of(18, 42), r.time)
        assertEquals("Keells Super", r.shop)
    }

    @Test fun smallShopBill() {
        val r = read(
            """
            *** Sampath Hotel & Bakery ***
            No 12, Galle Road
            12 Dec 2026 1.05 PM
            Chicken Kottu|850/=
            Total Items|1
            TOTAL|Rs. 850/=
            """,
        )
        assertEquals(850_00L, r.cents)
        assertEquals(LocalDate.of(2026, 12, 12), r.date)
        assertEquals(LocalTime.of(13, 5), r.time)
        assertEquals("Sampath Hotel & Bakery", r.shop)
    }

    @Test fun aZeroInAShopNameIsALetter() = assertEquals("Lanka Ioc", read("LANKA I0C\nTOTAL|500.00").shop)

    @Test fun aPhotocopyShopIsAShopButCustomerCopyIsNot() {
        assertEquals("Student Photocopy Centre", read("CUSTOMER COPY\nSTUDENT PHOTOCOPY CENTRE\nTOTAL|340.00").shop)
        assertEquals("Student Photocopy Centre", read("STUDENT PHOT0COPY CENTRE\n245 Kandy Road, Kadawatha\nTOTAL|340.00").shop)
    }

    @Test fun aLetterOInAClockTimeIsAZero() =
        assertEquals(LocalTime.of(9, 50), read("HOTEL\n2026-11-01 09:5O\nTOTAL|500.00").time)

    @Test fun balanceDueIsATotalAndPlainBalanceIsNot() {
        assertEquals(2_890_00L, read("NO LIMIT\nSHIRT|2,890.00\nBALANCE DUE|2,890.00\nCASH|3,000.00\nBALANCE|110.00").cents)
        assertEquals("No Limit", read("NO LIMIT\nNo 12, Galle Road\nTOTAL|2,890.00").shop)
    }

    @Test fun totalUnderItsLabelAndBrokenDigits() {
        assertEquals(12_345_50L, read("SHOP\nGRAND T0TAL\n12,345 .50\nCASH|15,000.00").cents)
        assertEquals(1_250_00L, read("SHOP\nTotal|1.250.00").cents)
    }

    @Test fun withoutATotalItSaysTheAmountIsUnsure() {
        val r = read("Corner Shop\nPen|60.00\nBook|340.00\nCash|500.00")
        assertEquals(340_00L, r.cents)
        assertFalse(r.amountIsTotal)
    }

    @Test fun unreadablePhotoGivesNothing() {
        val r = parseReceipt(emptyList(), today)
        assertNull(r.cents); assertNull(r.date); assertNull(r.time); assertNull(r.shop)
        assertNull(read("~~ ..\n--").cents)
    }

    @Test fun dates() {
        val want = LocalDate.of(2026, 3, 4)
        listOf("2026-03-04", "04/03/2026", "04.03.26", "4 March 2026", "04-Mar-26", "Mar 4, 2026", "4th Mar 2026")
            .forEach { assertEquals(it, want, findDate(it, today)) }
        assertEquals("only valid month first", LocalDate.of(2026, 11, 25), findDate("11/25/2026", today))
        assertNull("future", findDate("2027-01-05", today))
        assertNull(findDate("31/02/2026", today))
        assertNull(findDate("Tel 011-230-3500", today))
    }

    @Test fun ignoresExpiryDates() {
        assertEquals(LocalDate.of(2026, 12, 20), read("Pharmacy\nEXP 01/06/2026\n20/12/2026\nTotal|90.00").date)
    }

    @Test fun times() {
        assertEquals(LocalTime.of(0, 15), findTime("12:15 AM"))
        assertEquals(LocalTime.of(12, 15), findTime("12:15pm"))
        assertEquals(LocalTime.of(21, 7), findTime("21:07:33"))
        assertNull(findTime("ratio 99:99"))
    }
}
