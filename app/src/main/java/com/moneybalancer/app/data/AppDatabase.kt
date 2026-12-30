package com.moneybalancer.app.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import com.moneybalancer.app.backup.AllData
import com.moneybalancer.app.backup.newIn
import com.moneybalancer.app.logic.Due
import com.moneybalancer.app.model.Account
import com.moneybalancer.app.model.BankMessage
import com.moneybalancer.app.model.Budget
import com.moneybalancer.app.model.Category
import com.moneybalancer.app.model.Comparison
import com.moneybalancer.app.model.KokoRound
import com.moneybalancer.app.model.MessageState
import com.moneybalancer.app.model.Routine
import com.moneybalancer.app.model.SavedSum
import com.moneybalancer.app.model.Txn
import com.moneybalancer.app.model.Way
import com.moneybalancer.app.model.minuteOfDay
import com.moneybalancer.app.model.timeAt
import com.moneybalancer.app.model.waysFromText
import com.moneybalancer.app.model.waysToText
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

@Dao
interface MoneyDao {
    @Query("SELECT * FROM txn")
    fun txns(): Flow<List<Txn>>

    @Query("SELECT * FROM txn WHERE date = :date")
    suspend fun on(date: LocalDate): List<Txn>

    /** Returns the new entry's id, or -1 when an existing one was changed. */
    @Upsert
    suspend fun save(txn: Txn): Long

    @Query("DELETE FROM txn WHERE id = :id")
    suspend fun deleteTxn(id: Long)

    @Query("SELECT * FROM budget")
    fun budgets(): Flow<List<Budget>>

    @Upsert
    suspend fun save(budget: Budget)

    @Query("DELETE FROM budget WHERE category = :category")
    suspend fun deleteBudget(category: Category)

    @Query("SELECT * FROM routine ORDER BY nextDate, name")
    fun routines(): Flow<List<Routine>>

    @Upsert
    suspend fun save(routine: Routine)

    @Query("DELETE FROM routine WHERE id = :id")
    suspend fun deleteRoutine(id: Long)

    @Query("SELECT * FROM koko_round ORDER BY date, number")
    fun kokoRounds(): Flow<List<KokoRound>>

    @Upsert
    suspend fun save(rounds: List<KokoRound>)

    @Query("DELETE FROM koko_round WHERE purchase = :purchase")
    suspend fun deleteKoko(purchase: Long)

    @Query("SELECT * FROM bank_message ORDER BY date DESC, time DESC")
    fun bankMessages(): Flow<List<BankMessage>>

    @Query("SELECT * FROM account")
    fun accounts(): Flow<List<Account>>

    @Upsert
    suspend fun saveAccounts(accounts: List<Account>)

    @Query("DELETE FROM account WHERE digits = :digits")
    suspend fun deleteAccount(digits: String)

    @Upsert
    suspend fun saveMessages(messages: List<BankMessage>)

    /** A message that is already known keeps its state. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addMessages(messages: List<BankMessage>)

    @Query("UPDATE bank_message SET state = :state, entryId = :entryId WHERE `key` = :key")
    suspend fun setMessageState(key: String, state: MessageState, entryId: Long? = null)

    /** Returns 0 when it was dealt with in the meantime. */
    @Query("UPDATE bank_message SET state = 'ADDED' WHERE `key` = :key AND state = 'NEW'")
    suspend fun claimMessage(key: String): Int

    @Query("SELECT * FROM comparison ORDER BY id DESC")
    fun comparisons(): Flow<List<Comparison>>

    @Upsert
    suspend fun save(comparison: Comparison)

    @Query("DELETE FROM comparison WHERE id = :id")
    suspend fun deleteComparison(id: Long)

    @Query("SELECT * FROM saved_sum ORDER BY id DESC")
    fun sums(): Flow<List<SavedSum>>

    @Upsert
    suspend fun save(sum: SavedSum)

    @Query("DELETE FROM saved_sum WHERE id = :id")
    suspend fun deleteSum(id: Long)

    /** Old sums without a name make room for new ones. */
    @Query("DELETE FROM saved_sum WHERE name = '' AND id NOT IN (SELECT id FROM saved_sum WHERE name = '' ORDER BY id DESC LIMIT :most)")
    suspend fun trimSums(most: Int)

    /** Turns a waiting message into [txn], once only. Null when it isn't waiting any more. */
    @Transaction
    suspend fun addFromMessage(key: String, txn: Txn): Txn? {
        if (claimMessage(key) == 0) return null
        val id = save(txn)
        setMessageState(key, MessageState.ADDED, id)
        return txn.copy(id = id)
    }

    /** Books what is due: the entries go in and the routines and rounds move on, or nothing changes. */
    @Transaction
    suspend fun book(due: Due): List<Txn> {
        due.routines.forEach { save(it) }
        save(due.rounds)
        return due.txns.map { it.copy(id = save(it)) }
    }

    @Transaction
    suspend fun restore(data: AllData, replace: Boolean) {
        if (replace) {
            clearTxns(); clearBudgets(); clearRoutines(); clearKoko()
            // A backup from before these existed must not empty them.
            if (data.accounts.isNotEmpty()) clearAccounts()
            if (data.comparisons.isNotEmpty()) clearComparisons()
            if (data.sums.isNotEmpty()) clearSums()
        }
        val old = AllData(txns().first(), budgets().first(), routines().first(), kokoRounds().first(), accounts().first(), comparisons().first(), sums().first())
        val new = newIn(data, old)
        new.txns.forEach { save(it.copy(id = 0)) }
        new.budgets.forEach { save(it) }
        new.routines.forEach { save(it.copy(id = 0)) }
        save(new.rounds.map { it.copy(id = 0) })
        saveAccounts(new.accounts)
        new.comparisons.forEach { save(it) }
        new.sums.forEach { save(it) }
    }

    @Query("DELETE FROM txn") suspend fun clearTxns()
    @Query("DELETE FROM budget") suspend fun clearBudgets()
    @Query("DELETE FROM routine") suspend fun clearRoutines()
    @Query("DELETE FROM koko_round") suspend fun clearKoko()
    @Query("DELETE FROM account") suspend fun clearAccounts()
    @Query("DELETE FROM comparison") suspend fun clearComparisons()
    @Query("DELETE FROM saved_sum") suspend fun clearSums()
}

class Converters {
    @TypeConverter fun toText(ways: List<Way>): String = waysToText(ways)
    @TypeConverter fun fromText(text: String): List<Way> = waysFromText(text)
    @TypeConverter fun toEpochDay(date: LocalDate): Long = date.toEpochDay()
    @TypeConverter fun fromEpochDay(day: Long): LocalDate = LocalDate.ofEpochDay(day)
    @TypeConverter fun toMinutes(time: LocalTime?): Int? = time?.minuteOfDay
    @TypeConverter fun fromMinutes(minutes: Int?): LocalTime? = minutes?.let(::timeAt)
    @TypeConverter fun toSeconds(moment: LocalDateTime): Long = moment.toEpochSecond(ZoneOffset.UTC)
    @TypeConverter fun fromSeconds(seconds: Long): LocalDateTime = LocalDateTime.ofEpochSecond(seconds, 0, ZoneOffset.UTC)
}

/**
 * Version 2 adds routines, Koko rounds and bank messages, and drops the Rent category: its entries
 * and limit move to Bills, and an entry without a note keeps the word "Rent".
 */
internal val ToVersion2 = object : Migration(1, 2) {
    override fun migrate(connection: SQLiteConnection) {
        listOf(
            "ALTER TABLE txn ADD COLUMN origin TEXT NOT NULL DEFAULT ''",
            "UPDATE txn SET note = 'Rent' WHERE category = 'RENT' AND note = ''",
            "UPDATE txn SET category = 'BILLS' WHERE category = 'RENT'",
            "UPDATE budget SET limitCents = limitCents + (SELECT limitCents FROM budget WHERE category = 'RENT') " +
                "WHERE category = 'BILLS' AND EXISTS (SELECT 1 FROM budget WHERE category = 'RENT')",
            "UPDATE OR IGNORE budget SET category = 'BILLS' WHERE category = 'RENT'",
            "DELETE FROM budget WHERE category = 'RENT'",
            "CREATE TABLE IF NOT EXISTS `routine` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, " +
                "`amountCents` INTEGER NOT NULL, `category` TEXT NOT NULL, `nextDate` INTEGER NOT NULL, " +
                "`everyMonths` INTEGER NOT NULL, `dayOfMonth` INTEGER NOT NULL)",
            "CREATE TABLE IF NOT EXISTS `koko_round` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `purchase` INTEGER NOT NULL, " +
                "`shop` TEXT NOT NULL, `category` TEXT NOT NULL, `number` INTEGER NOT NULL, `amountCents` INTEGER NOT NULL, " +
                "`date` INTEGER NOT NULL, `isPaid` INTEGER NOT NULL)",
            "CREATE TABLE IF NOT EXISTS `bank_message` (`key` TEXT NOT NULL, `amountCents` INTEGER NOT NULL, " +
                "`isMoneyIn` INTEGER NOT NULL, `place` TEXT NOT NULL, `date` INTEGER NOT NULL, `time` INTEGER, " +
                "`state` TEXT NOT NULL, `entryId` INTEGER, PRIMARY KEY(`key`))",
        ).forEach(connection::execSQL)
    }
}

/** Version 3 adds the bank accounts, and what a bank message says about them. */
internal val ToVersion3 = object : Migration(2, 3) {
    override fun migrate(connection: SQLiteConnection) {
        listOf(
            "ALTER TABLE bank_message ADD COLUMN movement TEXT NOT NULL DEFAULT 'CARD'",
            "ALTER TABLE bank_message ADD COLUMN account TEXT",
            "ALTER TABLE bank_message ADD COLUMN balanceCents INTEGER",
            "ALTER TABLE bank_message ADD COLUMN feeCents INTEGER NOT NULL DEFAULT 0",
            "ALTER TABLE bank_message ADD COLUMN original TEXT",
            "ALTER TABLE bank_message ADD COLUMN isAbroad INTEGER NOT NULL DEFAULT 0",
            "ALTER TABLE bank_message ADD COLUMN warning TEXT",
            "CREATE TABLE IF NOT EXISTS `account` (`digits` TEXT NOT NULL, `name` TEXT NOT NULL, `use` TEXT NOT NULL, " +
                "`balanceCents` INTEGER NOT NULL, `balanceAt` INTEGER NOT NULL, PRIMARY KEY(`digits`))",
        ).forEach(connection::execSQL)
    }
}

/** Version 4 adds the calculator: ways that were compared, and sums. */
internal val ToVersion4 = object : Migration(3, 4) {
    override fun migrate(connection: SQLiteConnection) {
        listOf(
            "CREATE TABLE IF NOT EXISTS `comparison` (`id` INTEGER NOT NULL, `name` TEXT NOT NULL, `days` INTEGER NOT NULL, " +
                "`ways` TEXT NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `saved_sum` (`id` INTEGER NOT NULL, `text` TEXT NOT NULL, `name` TEXT NOT NULL, PRIMARY KEY(`id`))",
        ).forEach(connection::execSQL)
    }
}

/** Raising [version] needs a Migration; without one the app fails instead of erasing data. */
@Database(
    entities = [Txn::class, Budget::class, Routine::class, KokoRound::class, BankMessage::class, Account::class, Comparison::class, SavedSum::class],
    version = 4,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): MoneyDao

    companion object {
        fun open(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "money.db").addMigrations(ToVersion2, ToVersion3, ToVersion4).build()
    }
}
