package com.moneybalancer.app.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.time.LocalDateTime

/** What an account is for. Saved by constant name. */
enum class AccountUse(val label: String) {
    SAVINGS("Savings"), SALARY("Salary comes in here"), CARD("My card is on this one"), OTHER("Something else"),
}

/** One of the user's own bank accounts, found in the bank's messages. */
@Entity(tableName = "account")
data class Account(
    /** The last two digits of its number, which is all that some messages show. */
    @PrimaryKey val digits: String,
    /** Empty until the user names it. */
    val name: String = "",
    val use: AccountUse = AccountUse.OTHER,
    val balanceCents: Long,
    /** When the bank said so, or when the user set it. */
    val balanceAt: LocalDateTime,
) {
    val title get() = name.ifBlank { "Account ··$digits" }
}
