package com.moneybalancer.app

import com.moneybalancer.app.logic.QuickEntry
import com.moneybalancer.app.logic.parseQuickEntry
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class QuickEntryTest {
    private val today = LocalDate.of(2026, 12, 28)

    private fun check(line: String, cents: Long?, note: String, date: LocalDate? = null) =
        assertEquals(line, QuickEntry(cents, note, date), parseQuickEntry(line, today))

    @Test fun readsTheAmountWhereverItIs() {
        check("bus 50", 50_00, "bus")
        check("50 bus", 50_00, "bus")
        check("Lunch at canteen 350.50", 350_50, "Lunch at canteen")
        check("shoes 12,500", 12_500_00, "shoes")
        check("shoes - 2500", 2_500_00, "shoes")
    }

    @Test fun readsRupeeMarksAndThousands() {
        check("Rs. 50 bus", 50_00, "bus")
        check("kottu 850/=", 850_00, "kottu")
        check("rs50 bus", 50_00, "bus")
        check("rent 7.5k", 7_500_00, "rent")
        check("tea 60 rupees", 60_00, "tea")
    }

    @Test fun picksTheMoneyAmongSeveralNumbers() {
        check("bus 138 50", 50_00, "bus 138")
        check("2 buns 100", 100_00, "2 buns")
        check("100 for 2 buns", 100_00, "2 buns")
        check("2 buns 100 from keells", 100_00, "2 buns from keells")
        check("bus 138 50 to campus", 50_00, "bus 138 to campus")
        check("lunch 400 25/12/2026", 400_00, "lunch 25/12/2026")
        check("Rs. 100 bus 138", 100_00, "bus 138")
    }

    @Test fun understandsYesterday() {
        check("movie 900 yesterday", 900_00, "movie", today.minusDays(1))
        check("today bus 50", 50_00, "bus", today)
        check("Yesterday lunch 300", 300_00, "lunch", today.minusDays(1))
    }

    @Test fun waitsForAnAmount() {
        check("", null, "")
        check("bus", null, "bus")
        check("bus 0", null, "bus 0")
        check("4G data", null, "4G data")
        check("7up 150", 150_00, "7up")
    }
}
