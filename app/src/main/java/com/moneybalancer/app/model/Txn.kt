package com.moneybalancer.app.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.LocalDate
import java.time.LocalTime

/** One expense or income. Amounts are whole cents, so sums never pick up rounding errors. */
@Entity(tableName = "txn", indices = [Index("date")])
data class Txn(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val amountCents: Long,
    val category: Category,
    val note: String = "",
    val date: LocalDate,
    /** Null when the time is not known. */
    val time: LocalTime? = null,
    /** What added it, such as "routine:3" or "sms:…". Empty when it was entered by hand. */
    @ColumnInfo(defaultValue = "") val origin: String = "",
) {
    /** Added by itself on its date. Planned beforehand, so it isn't part of a day's own spending. */
    val isPlanned get() = origin.startsWith("routine:") || origin.startsWith("koko:")

    val signedCents: Long
        get() = if (category.type == TxnType.INCOME) amountCents else -amountCents
}
