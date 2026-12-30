package com.moneybalancer.app.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.moneybalancer.app.logic.formatRupees
import java.time.LocalDate
import java.time.LocalTime

enum class MessageState { NEW, ADDED, IGNORED }

/** What a message from the bank said about one payment. The message's own text isn't kept. */
@Entity(tableName = "bank_message")
data class BankMessage(
    /** Built from the payment itself, so the same message read twice is stored once. */
    @PrimaryKey val key: String,
    val amountCents: Long,
    val isMoneyIn: Boolean,
    val place: String,
    val date: LocalDate,
    val time: LocalTime?,
    val state: MessageState = MessageState.NEW,
    /** The entry it stands for. That entry can't answer for a second payment of the same amount. */
    val entryId: Long? = null,
)

val BankMessage.title get() = formatRupees(amountCents).let { if (isMoneyIn) "$it came in" else "You paid $it" }

/** What a payment would be saved as. */
data class Guess(
    val entry: Txn,
    /** Both the reason and the category are known. If not, the user is asked for them. */
    val isSure: Boolean,
    val place: String,
) {
    fun toDraft(): Draft = entry.toDraft().copy(category = entry.category.takeIf { isSure }, place = place)
}
