package com.moneybalancer.app

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.moneybalancer.app.data.AppDatabase
import com.moneybalancer.app.model.Category
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Opens a database as version 1.0 of the app left it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MigrationTest {
    @Test fun nothingIsLostAndRentBecomesBills() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.deleteDatabase("money.db")
        val file = context.getDatabasePath("money.db").also { it.parentFile!!.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            db.execSQL("CREATE TABLE txn (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `amountCents` INTEGER NOT NULL, `category` TEXT NOT NULL, `note` TEXT NOT NULL, `date` INTEGER NOT NULL, `time` INTEGER)")
            db.execSQL("CREATE INDEX index_txn_date ON txn (`date`)")
            db.execSQL("CREATE TABLE budget (`category` TEXT NOT NULL, `limitCents` INTEGER NOT NULL, PRIMARY KEY(`category`))")
            db.execSQL("CREATE TABLE room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
            db.execSQL("INSERT INTO room_master_table VALUES(42, 'as version 1 wrote it')")
            db.execSQL("INSERT INTO txn VALUES (1, 40000, 'FOOD', 'Lunch', 20800, 760), (2, 750000, 'RENT', '', 20801, NULL), (3, 800000, 'RENT', 'Boarding', 20802, 60)")
            db.execSQL("INSERT INTO budget VALUES ('RENT', 800000), ('BILLS', 200000), ('FOOD', 600000)")
            db.version = 1
        }
        val database = AppDatabase.open(context)
        val txns = database.dao().txns().first().sortedBy { it.id }
        assertEquals(listOf("Lunch", "Rent", "Boarding"), txns.map { it.note })
        assertEquals(listOf(Category.FOOD, Category.BILLS, Category.BILLS), txns.map { it.category })
        assertEquals(listOf(400_00L, 7_500_00L, 8_000_00L), txns.map { it.amountCents })
        assertEquals(LocalDate.ofEpochDay(20800), txns[0].date)
        assertEquals(LocalTime.of(12, 40), txns[0].time)
        assertEquals(mapOf(Category.BILLS to 10_000_00L, Category.FOOD to 6_000_00L), database.dao().budgets().first().associate { it.category to it.limitCents })
        assertEquals(emptyList<Any>(), database.dao().routines().first())
        database.close()
    }
}
