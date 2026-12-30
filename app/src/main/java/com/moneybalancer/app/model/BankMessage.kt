package com.moneybalancer.app.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.moneybalancer.app.logic.formatRupees
import java.time.LocalDate
import java.time.LocalTime

enum class MessageState {
    NEW, ADDED, IGNORED,
    /** Needs no answer: money moved between own accounts, cash, or something from before messages were read. */
    NOTED,
}

/** What happened to the money. Saved by constant name. */
enum class Movement {
    /** Paid with the card. */
    CARD,
    /** Straight into or out of an account: a transfer, a bill, a salary. */
    TRANSFER,
    /** Between two of the user's own accounts. The place is then the digits of the other one. */
    OWN,
    /** Out of an ATM, or paid in at a machine. */
    CASH,
    INTEREST,
    /** A payment that the bank didn't let through. */
    REFUSED,
}

/** Why a payment may not be wanted. Saved by constant name. */
enum class Warning {
    REFUSED,
    /** An app or service that isn't among the routines. */
    SUBSCRIPTION,
    /** The same amount to the same place as a month before. */
    REPEATS,
    ABROAD,
    /** Out of the account that is for saving. */
    SAVINGS,
}

/** What a message from the bank said about one payment. The message's own text isn't kept. */
@Entity(tableName = "bank_message")
data class BankMessage(
    /** Built from the payment itself, so the same message read twice is stored once. */
    @PrimaryKey val key: String,
    /** 0 when the bank only gave an amount in another currency. */
    val amountCents: Long,
    val isMoneyIn: Boolean,
    val place: String,
    val date: LocalDate,
    val time: LocalTime?,
    val state: MessageState = MessageState.NEW,
    /** The entry it stands for. That entry can't answer for a second payment of the same amount. */
    val entryId: Long? = null,
    @ColumnInfo(defaultValue = "CARD") val movement: Movement = Movement.CARD,
    /** The [Account.digits] of the account it is about, if the message gave them. */
    val account: String? = null,
    /** What was in that account afterwards. */
    val balanceCents: Long? = null,
    /** What the bank took for a withdrawal, on top of the amount. */
    @ColumnInfo(defaultValue = "0") val feeCents: Long = 0,
    /** The amount as the shop asked for it, such as "USD 20.00". Null for rupees. */
    val original: String? = null,
    @ColumnInfo(defaultValue = "0") val isAbroad: Boolean = false,
    val warning: Warning? = null,
) {
    /** Money that went to or came from someone else, so it may become an entry. */
    val isPayment get() = movement == Movement.CARD || movement == Movement.TRANSFER
}

/** The amount as it is written. */
val BankMessage.amount get() = if (amountCents == 0L && original != null) original else formatRupees(amountCents)

val BankMessage.title
    get() = when {
        warning == Warning.REFUSED -> "${place.ifBlank { "Someone" }} tried to take $amount"
        warning != null && place.isNotBlank() -> "$place took $amount"
        isMoneyIn -> "$amount came in"
        else -> "You paid $amount"
    }

/** What is said about a payment that may not be wanted. */
val BankMessage.concern: String?
    get() = when (warning) {
        null -> null
        Warning.REFUSED -> "HNB refused it. Was that you?"
        Warning.SUBSCRIPTION -> "It looks like a subscription, and it isn't in your routines. Is it yours?"
        Warning.REPEATS -> "It took about the same a month before. Is it a subscription you forgot?"
        Warning.ABROAD -> "It was paid abroad${original?.let { ", in $it" }.orEmpty()}. Is it yours?"
        Warning.SAVINGS -> "It came out of your savings. Was that you?"
    }

/** What a payment would be saved as. */
data class Guess(
    val entry: Txn,
    /** Both the reason and the category are known. If not, the user is asked for them. */
    val isSure: Boolean,
    val place: String,
) {
    fun toDraft(): Draft = entry.toDraft().copy(
        amount = if (entry.amountCents == 0L) "" else entry.toDraft().amount,
        category = entry.category.takeIf { isSure }, place = place,
    )
}
