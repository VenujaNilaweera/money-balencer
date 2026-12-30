package com.moneybalancer.app.model

import com.moneybalancer.app.logic.centsToInput
import java.io.Serializable
import java.time.LocalDate

/** What the form of a new entry holds before it is saved: a bank payment to check, or something half typed. */
data class Draft(
    val amount: String,
    val text: String = "",
    val type: TxnType? = null,
    /** Null while it isn't known. */
    val category: Category? = null,
    val epochDay: Long,
    /** Minutes after midnight, or null when the time isn't known. */
    val minutes: Int? = null,
    /** Goes into the entry, so a payment is told apart from the next. */
    val origin: String = "",
    /** The name the bank gave, shown so the payment can be recognised. */
    val place: String = "",
    /** Typed by the user, so closing the form would lose something. */
    val isTyped: Boolean = false,
) : Serializable {
    /** The bank message it stands for. */
    val messageKey get() = origin.takeIf { it.startsWith(FROM_BANK) }?.removePrefix(FROM_BANK)

    /** One value on each line, the free text last. */
    fun write() = listOf(amount, type?.name, category?.name, epochDay, minutes, origin, place, text)
        .joinToString("\n") { it?.toString().orEmpty().replace('\n', ' ') }

    companion object {
        fun read(saved: String): Draft? {
            val lines = saved.split("\n").takeIf { it.size == 8 } ?: return null
            return Draft(
                amount = lines[0], type = TxnType.entries.find { it.name == lines[1] }, category = Category.entries.find { it.name == lines[2] },
                epochDay = lines[3].toLongOrNull() ?: return null, minutes = lines[4].toIntOrNull()?.takeIf { it in 0 until 24 * 60 },
                origin = lines[5], place = lines[6], text = lines[7], isTyped = true,
            )
        }
    }
}

/** How the origin of an entry from a bank message begins. The message's key follows. */
const val FROM_BANK = "sms:"

/** The form filled in with [this], to be checked or changed before it is saved. */
fun Txn.toDraft() = Draft(centsToInput(amountCents), note, category.type, category, date.toEpochDay(), time?.minuteOfDay, origin)

val Draft.date: LocalDate get() = LocalDate.ofEpochDay(epochDay)
