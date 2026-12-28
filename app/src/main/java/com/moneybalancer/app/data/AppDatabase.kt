package com.moneybalancer.app.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.Upsert
import com.moneybalancer.app.model.Budget
import com.moneybalancer.app.model.Category
import com.moneybalancer.app.model.Txn
import com.moneybalancer.app.model.minuteOfDay
import com.moneybalancer.app.model.timeAt
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.flow.Flow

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
}

class TimeConverters {
    @TypeConverter fun toEpochDay(date: LocalDate): Long = date.toEpochDay()
    @TypeConverter fun fromEpochDay(day: Long): LocalDate = LocalDate.ofEpochDay(day)
    @TypeConverter fun toMinutes(time: LocalTime?): Int? = time?.minuteOfDay
    @TypeConverter fun fromMinutes(minutes: Int?): LocalTime? = minutes?.let(::timeAt)
}

/** Raising [version] needs a Migration; without one the app fails instead of erasing data. */
@Database(entities = [Txn::class, Budget::class], version = 1)
@TypeConverters(TimeConverters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): MoneyDao

    companion object {
        fun open(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "money.db").build()
    }
}
