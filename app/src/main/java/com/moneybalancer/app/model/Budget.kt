package com.moneybalancer.app.model

import androidx.room.Entity
import androidx.room.PrimaryKey

/** The spending limit for a category, applied to every month. */
@Entity(tableName = "budget")
data class Budget(
    @PrimaryKey val category: Category,
    val limitCents: Long,
)
