package com.moneybalancer.app

import com.moneybalancer.app.logic.QuickEntry
import com.moneybalancer.app.logic.numberWordsToDigits
import com.moneybalancer.app.logic.parseQuickEntry
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class SpokenNumbersTest {
    @Test fun turnsNumberWordsIntoDigits() = mapOf(
        "bus fifty rupees" to "bus 50 rupees",
        "one hundred and fifty for lunch" to "150 for lunch",
        "two thousand five hundred shoes" to "2500 shoes",
        "a hundred for tea" to "100 for tea",
        "one fifty bus" to "150 bus",
        "twenty-five thousand salary" to "25000 salary",
        "two lakh forty thousand" to "240000",
        "2 thousand rent" to "2000 rent",
        "lunch 350" to "lunch 350",
        "a bun and tea 90" to "a bun and tea 90",
        "salt and pepper" to "salt and pepper",
    ).forEach { (said, want) -> assertEquals(want, numberWordsToDigits(said)) }

    @Test fun aSpokenSentenceBecomesAnEntry() {
        val today = LocalDate.of(2026, 12, 28)
        fun heard(text: String) = parseQuickEntry(numberWordsToDigits(text), today)
        assertEquals(QuickEntry(50_00, "bus", null), heard("I spent fifty rupees on the bus"))
        assertEquals(QuickEntry(350_00, "lunch", today.minusDays(1)), heard("three hundred and fifty for lunch yesterday"))
    }
}
