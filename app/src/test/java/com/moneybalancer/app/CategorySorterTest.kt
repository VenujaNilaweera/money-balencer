package com.moneybalancer.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.moneybalancer.app.model.Category
import com.moneybalancer.app.model.Category.*
import com.moneybalancer.app.model.Txn
import com.moneybalancer.app.scan.readText
import com.moneybalancer.app.sorter.CategorySorter
import com.moneybalancer.app.sorter.MeaningModel
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Runs the real model. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class CategorySorterTest {
    private var id = 0L
    private fun past(note: String, category: Category) =
        Txn(++id, 100_00, category, note, LocalDate.of(2026, 12, 1))

    private fun suggest(note: String, vararg past: Txn) = runBlocking { sorter.suggest(note, null, past.toList()) }

    /**
     * 330 notes written without looking at the examples the sorter learned from. About a third turned
     * out to be among them anyway, so the notes that are not are also scored by themselves.
     */
    @Test fun sortsNotesItWasNotTunedOn() {
        val known = model.examples.map { it.note }.toSet()
        class Result(val isNew: Boolean, val isFirst: Boolean, val isInTopFour: Boolean, val isWrongGuess: Boolean)
        val results = javaClass.getResource("/sorter-notes.txt")!!.readText().trim().lines().flatMap { line ->
            val (name, notes) = line.split(": ", limit = 2)
            val want = Category.valueOf(name)
            notes.split('|').map { note ->
                val got = suggest(note)
                Result(
                    note.lowercase() !in known, got.ranked.first() == want, want in got.ranked.take(4),
                    got.category != null && got.category != want,
                )
            }
        }
        fun List<Result>.share(test: (Result) -> Boolean) = count(test) * 100 / size
        val new = results.filter { it.isNew }
        println(
            "Sorter: all ${results.size}: first ${results.share { it.isFirst }}%, top four ${results.share { it.isInTopFour }}%. " +
                "New ${new.size}: first ${new.share { it.isFirst }}%, top four ${new.share { it.isInTopFour }}%, " +
                "filled in wrongly ${new.share { it.isWrongGuess }}%",
        )
        assertTrue(results.share { it.isFirst } >= 83)
        assertTrue(new.share { it.isFirst } >= 77)
        assertTrue(new.share { it.isInTopFour } >= 92)
    }

    @Test fun forgivesSpellingSlips() = mapOf(
        "startng balance" to STARTING_BALANCE, "starting balence" to STARTING_BALANCE, "keels" to GROCERIES,
        "luch" to FOOD, "lunh" to FOOD, "kotu" to FOOD, "buss" to TRANSPORT, "bsu" to TRANSPORT,
        "pocket mony" to ALLOWANCE, "electricty" to BILLS, "photocpy" to EDUCATION, "pharmcay" to HEALTH,
        "hotel lunch" to FOOD,
    ).forEach { (note, want) -> assertEquals(note, want, suggest(note).category) }

    @Test fun admitsWhenItDoesNotKnow() = listOf("", "  ", "123", "xyz qqq").forEach {
        val got = suggest(it)
        assertNull("$it: ${got.why}", got.category)
        assertEquals("something is always offered", FOOD, suggest("").ranked.first())
    }

    @Test fun oneCorrectionChangesTheSameNoteNextTime() {
        assertEquals(TRANSPORT, suggest("uber").category)
        val after = suggest("Uber", past("uber", FOOD))
        assertEquals(FOOD, after.category)
        assertEquals("You used Food for “Uber” last time.", after.why)
    }

    @Test fun learnsNamesFromPastEntries() {
        val got = suggest("Saman aiya shop", past("saman aiya", FOOD), past("saman shop", FOOD), past("saman aiya kade", FOOD))
        assertEquals(got.toString(), FOOD, got.ranked.first())
    }

    @Test fun ordersByUseWhenThereIsOnlyAnAmount() {
        val got = suggest("", past("a", FUN), past("b", FUN), past("c", PHONE))
        assertEquals(listOf(FUN, PHONE, FOOD), got.ranked.take(3))
    }

    @Test fun explainsItself() = assertEquals("“bus to campus” is usually Transport.", suggest("Bus to campus").why)

    /** The weights were chosen with these bills, so this guards against getting worse, no more. */
    @Test fun sortsBillsByShopAndItems() = runBlocking {
        val bills = javaClass.getResource("/sorter-bills.txt")!!.readText().trim().lines().map { it.split('|') }
        val wrong = bills.filter { (want, shop, items) ->
            val printed = items.split(';').mapIndexed { i, item -> "${item.uppercase()} ${i + 1} ${120 * (i + 1)}.00" }
            val rows = listOf(shop, "TEL: 011 234 5678") + printed + listOf("TOTAL 1,250.00", "CASH 2,000.00")
            sorter.suggestForBill(shop, rows, emptyList()).ranked.first().name != want
        }
        println("Bills sorted wrongly: ${wrong.size} of ${bills.size} $wrong")
        assertTrue(wrong.toString(), wrong.size <= 2)
    }

    private companion object {
        val model by lazy { MeaningModel.load(ApplicationProvider.getApplicationContext<Context>()) }
        val sorter = CategorySorter { model }
    }
}
