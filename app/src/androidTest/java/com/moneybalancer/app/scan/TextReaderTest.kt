package com.moneybalancer.app.scan

import android.net.Uri
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.moneybalancer.app.logic.Receipt
import com.moneybalancer.app.logic.parseReceipt
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Reads photos of made-up bills with the real recogniser. Needs a phone or emulator. */
@RunWith(AndroidJUnit4::class)
class TextReaderTest {
    private val run = InstrumentationRegistry.getInstrumentation()

    private fun read(asset: String): Receipt {
        val photo = run.targetContext.cacheDir.resolve("test-bill.jpg")
        run.context.assets.open(asset).use { from -> photo.outputStream().use(from::copyTo) }
        val pieces = runBlocking { readText(run.targetContext, Uri.fromFile(photo)) }
        return parseReceipt(pieces, LocalDate.of(2026, 12, 28))
    }

    @Test fun readsATiltedBill() {
        val bill = read("bill.jpg")
        assertEquals(bill.allText, 2_800_00L, bill.cents)
        assertEquals(LocalDate.of(2026, 12, 27), bill.date)
        assertEquals(LocalTime.of(18, 42), bill.time)
        assertEquals("Cargills Food City", bill.shop)
    }

    /** Scores the photos drawn by tools/bills/make_bills.py. Skipped when they haven't been drawn. */
    @Test fun readsMostOfFortyBills() {
        assumeTrue(run.context.assets.list("bills").orEmpty().isNotEmpty())
        val answers = run.context.assets.open("bills/answers.txt").bufferedReader().readLines().filter { it.isNotBlank() }
        var amounts = 0; var dates = 0; var times = 0; var shops = 0
        for (answer in answers) {
            val (file, cents, date, time, shop) = answer.split('|')
            val bill = read("bills/$file")
            val wrong = buildList {
                if (bill.cents == cents.toLong()) amounts++ else add("amount ${bill.cents} for $cents, sure: ${bill.amountIsTotal}")
                if ("${bill.date}" == date) dates++ else add("date ${bill.date} for $date")
                if ("${bill.time}".take(5) == time) times++ else add("time ${bill.time} for $time")
                if (bill.shop.equals(shop, ignoreCase = true)) shops++ else add("shop ${bill.shop} for $shop")
            }
            Log.i("Bills", if (wrong.isEmpty()) "$file ok" else "$file $wrong\n${bill.allText}")
        }
        val score = "of ${answers.size}: amounts $amounts, dates $dates, times $times, shops $shops"
        Log.i("Bills", score)
        assertTrue(score, minOf(amounts, dates, times) >= answers.size * 9 / 10)
    }
}
