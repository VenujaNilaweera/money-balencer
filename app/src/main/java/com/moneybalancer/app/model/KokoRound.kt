package com.moneybalancer.app.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.time.LocalDate

/** One part of something bought with Koko. Rounds of one buy share [purchase]. */
@Entity(tableName = "koko_round")
data class KokoRound(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val purchase: Long,
    val shop: String,
    val category: Category,
    /** 1, 2 or 3. */
    val number: Int,
    val amountCents: Long,
    val date: LocalDate,
    val isPaid: Boolean = false,
)
