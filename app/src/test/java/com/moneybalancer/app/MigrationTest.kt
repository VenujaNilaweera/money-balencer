package com.moneybalancer.app

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.moneybalancer.app.data.AppDatabase
import com.moneybalancer.app.model.BankMessage
import com.moneybalancer.app.model.Category
import com.moneybalancer.app.model.Comparison
import com.moneybalancer.app.model.Cost
import com.moneybalancer.app.model.MessageState
import com.moneybalancer.app.model.SavedSum
import com.moneybalancer.app.model.Way
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.json.JSONObject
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

    /** A database as an older version made it, from the description that Room wrote then. */
    private fun older(context: Context, version: Int, insert: String) {
        context.deleteDatabase("money.db")
        val file = context.getDatabasePath("money.db").also { it.parentFile!!.mkdirs() }
        val made = JSONObject(File("schemas/com.moneybalancer.app.data.AppDatabase/$version.json").readText()).getJSONObject("database")
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            val tables = made.getJSONArray("entities")
            repeat(tables.length()) { i ->
                val table = tables.getJSONObject(i)
                fun run(sql: String) = db.execSQL(sql.replace("\${TABLE_NAME}", table.getString("tableName")))
                run(table.getString("createSql"))
                table.optJSONArray("indices")?.let { all -> repeat(all.length()) { run(all.getJSONObject(it).getString("createSql")) } }
            }
            val setup = made.getJSONArray("setupQueries")
            repeat(setup.length()) { db.execSQL(setup.getString(it)) }
            db.execSQL(insert)
            db.version = version
        }
    }

    /** What 1.1.5 left behind: payments that the bank told about, without their account. */
    @Test fun version2KeepsItsPayments() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        older(context, 2, "INSERT INTO bank_message VALUES ('k', 234050, 0, 'Keells Super', 20800, 760, 'ADDED', 5)")
        val database = AppDatabase.open(context)
        assertEquals(
            BankMessage("k", 2_340_50, false, "Keells Super", LocalDate.ofEpochDay(20800), LocalTime.of(12, 40), MessageState.ADDED, 5),
            database.dao().bankMessages().first().single(),
        )
        assertEquals(emptyList<Any>(), database.dao().accounts().first())
        database.close()
    }

    /** What 1.1.6 left behind: accounts, and no calculator. */
    @Test fun version3KeepsItsAccounts() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        older(context, 3, "INSERT INTO account VALUES ('12', 'Everyday', 'CARD', 142050, 0)")
        val database = AppDatabase.open(context)
        assertEquals("Everyday", database.dao().accounts().first().single().name)
        assertEquals(emptyList<Any>(), database.dao().comparisons().first())
        val ways = Comparison(1, "Work", 30, listOf(Way("Now", listOf(Cost("Bus", 45_00, 2, id = 1))), Way("New way")))
        database.dao().save(ways)
        assertEquals(ways, database.dao().comparisons().first().single())
        (1L..5).forEach { database.dao().save(SavedSum(it, "1 + $it", if (it == 1L) "Mine" else "")) }
        database.dao().trimSums(2)
        assertEquals(listOf(5L, 4L, 1L), database.dao().sums().first().map { it.id })
        database.close()
    }
}
