package com.moneybalancer.app.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.time.LocalDate
import java.time.YearMonth

/** A payment that comes back: Wi-Fi, the phone, a subscription, the train season. */
@Entity(tableName = "routine")
data class Routine(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val amountCents: Long,
    val category: Category,
    val nextDate: LocalDate,
    /** 1 for every month, 3 for every three months, 12 for every year. */
    val everyMonths: Int = 1,
    /** The day it falls on, so that the 31st stays the 31st after a short month. */
    val dayOfMonth: Int = nextDate.dayOfMonth,
) {
    fun movedOn(): Routine {
        val month = YearMonth.from(nextDate).plusMonths(everyMonths.toLong())
        return copy(nextDate = month.atDay(minOf(dayOfMonth, month.lengthOfMonth())))
    }
}
