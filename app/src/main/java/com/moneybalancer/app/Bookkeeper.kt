package com.moneybalancer.app

import com.moneybalancer.app.backup.AllData
import com.moneybalancer.app.backup.BackupFolder
import com.moneybalancer.app.bank.Inbox
import com.moneybalancer.app.bank.isVague
import com.moneybalancer.app.bank.matched
import com.moneybalancer.app.logic.Receipt
import com.moneybalancer.app.logic.named
import com.moneybalancer.app.logic.plainCategory
import com.moneybalancer.app.logic.upcoming
import com.moneybalancer.app.logic.whatIsDue
import com.moneybalancer.app.model.BankMessage
import com.moneybalancer.app.model.Category
import com.moneybalancer.app.model.FROM_BANK
import com.moneybalancer.app.model.Guess
import com.moneybalancer.app.model.MessageState
import com.moneybalancer.app.model.Txn
import com.moneybalancer.app.model.TxnType
import com.moneybalancer.app.reminder.Notices
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Does what happens by itself: books routines and Koko rounds, reads the bank's messages, makes backups. */
class Bookkeeper(private val app: MoneyApp) {
    private val dao get() = app.dao
    private val settings get() = app.settings
    private val notices by lazy { Notices(app) }
    private val folder by lazy { BackupFolder(app) }
    // Opening the app and the morning alarm can come at the same moment.
    private val lock = Mutex()
    private val backupLock = Mutex()

    /** Books everything that has come due. Safe to call as often as wanted. */
    suspend fun catchUp(today: LocalDate = LocalDate.now()): List<Txn> = lock.withLock {
        val due = whatIsDue(dao.routines().first(), dao.kokoRounds().first(), dao.txns().first(), today)
        if (due.isEmpty) emptyList() else dao.book(due)
    }

    /** The app came to the front. Alarms may not have run: some phones stop them to save battery. */
    suspend fun onOpen() {
        catchUp().forEach(notices::added)
        readInbox(asks = false) // the questions are on Home
        if (settings.lastBackup < startOfToday()) backUp()
    }

    /** Once a day, app open or not: books, says what comes tomorrow, and backs up. */
    suspend fun everyMorning(today: LocalDate = LocalDate.now()) {
        catchUp(today).forEach(notices::added)
        val tomorrow = today.plusDays(1)
        notices.comingUp(upcoming(dao.routines().first(), dao.kokoRounds().first(), today, tomorrow))
        readInbox()
        backUp()
    }

    /** Reads the bank's messages that came since the last time. */
    suspend fun readInbox(asks: Boolean = true) {
        if (!settings.messagesOn) return
        val inbox = Inbox(app)
        if (!inbox.isAllowed) return
        val now = System.currentTimeMillis()
        take(inbox.paymentsSince(settings.messagesReadUntil), asks)
        settings.messagesRead(now)
    }

    /** Stores what messages said and adds it, or asks. A payment that is already an entry is only ticked off. */
    suspend fun take(messages: List<BankMessage>, asks: Boolean = true) = lock.withLock {
        val before = dao.bankMessages().first()
        val known = before.map { it.key }.toSet()
        val new = matched(messages.distinctBy { it.key }.filter { it.key !in known }, dao.txns().first(), before)
        dao.addMessages(new)
        new.filter { it.state == MessageState.NEW }.forEach { message ->
            val guess = guess(message)
            if (settings.messagesAddThemselves && guess.isSure) add(message, guess.entry)?.let(notices::added)
            else if (asks && !app.isOnScreen) notices.ask(message, guess) // the open app asks by itself
        }
    }

    /** Turns a message into an entry. Null when it was dealt with in the meantime. */
    suspend fun add(message: BankMessage, entry: Txn? = null): Txn? {
        notices.clearPayment(message.key)
        return dao.addFromMessage(message.key, entry ?: guess(message).entry)
    }

    suspend fun addByKey(key: String): Txn? = waiting(key)?.let { add(it) }

    /** The user filled in the form for a payment and saved it as entry [id]. */
    suspend fun addedAs(key: String, id: Long) {
        notices.clearPayment(key)
        dao.setMessageState(key, MessageState.ADDED, id)
    }

    suspend fun ignore(key: String) {
        notices.clearPayment(key)
        dao.setMessageState(key, MessageState.IGNORED)
    }

    /** A payment that hasn't been added or left out yet. */
    suspend fun waiting(key: String): BankMessage? = dao.bankMessages().first().find { it.key == key && it.state == MessageState.NEW }

    /** The entry a message would become, named and sorted like a scanned bill, or like the last payment to the same place. */
    suspend fun guess(message: BankMessage): Guess {
        val txns = dao.txns().first()
        val origin = FROM_BANK + message.key
        val isNamed = !isVague(message.place)
        val before = if (!isNamed) emptyList() else dao.bankMessages().first()
            .filter { it.entryId != null && it.isMoneyIn == message.isMoneyIn && it.place.equals(message.place, ignoreCase = true) }
            .mapNotNull { known -> txns.find { it.id == known.entryId } }.sortedByDescending { it.id }
        // Called the same twice, it is what this place is for.
        val usualNote = before.take(2).map { it.note }.takeIf { it.size == 2 && it[0].isNotBlank() && it[0] == it[1] && !it[0].endsWith(message.place, true) }?.first()
        if (message.isMoneyIn) {
            val category = before.firstOrNull()?.category ?: app.sorter.suggest(message.place, TxnType.INCOME, txns).category
            val note = usualNote ?: if (isNamed) message.place else ""
            return Guess(
                Txn(0, message.amountCents, category ?: Category.OTHER_INCOME, note, message.date, message.time, origin),
                isSure = isNamed && category != null, message.place,
            )
        }
        val receipt = Receipt(
            cents = message.amountCents, amountLine = null, amountIsTotal = true, amountHasCents = true,
            date = message.date, time = message.time, shop = message.place.ifBlank { null }, allText = message.place,
        )
        val named = receipt.named(if (isNamed) before.firstOrNull()?.category ?: categoryOf(receipt, txns) else null)
        val note = usualNote ?: if (isNamed) named.title else ""
        return Guess(
            Txn(0, message.amountCents, named.category ?: Category.OTHER_EXPENSE, note, message.date, message.time, origin),
            isSure = isNamed && named.category != null, message.place,
        )
    }

    /** What was chosen for this shop before, else what the bill's words say, else the closest in meaning. */
    suspend fun categoryOf(receipt: Receipt, txns: List<Txn>): Category? {
        val before = receipt.shop?.let { shop ->
            txns.sortedByDescending { it.id }.find { it.note.endsWith(shop, ignoreCase = true) }?.category
        }
        return before?.takeIf { it.type == TxnType.EXPENSE }
            ?: plainCategory(receipt)
            ?: app.sorter.suggestForBill(receipt.shop, receipt.allText.lines(), txns).category
    }

    suspend fun everything() = AllData(
        dao.txns().first(), dao.budgets().first(), dao.routines().first(), dao.kokoRounds().first(), settings.forBackup(),
    )

    /** Writes a backup to the chosen folder. Without a folder there is nothing to do. */
    suspend fun backUp(): Boolean = backupLock.withLock {
        val target = settings.backupFolder ?: return false
        val worked = folder.write(target, everything())
        settings.backupDone(System.currentTimeMillis(), worked)
        worked
    }

    /** Kept inside the app as well, in case an update goes wrong before a folder was chosen. */
    suspend fun backUpBeforeUpdate() {
        folder.writeInside(everything())
        backUp()
    }

    suspend fun restore(data: AllData, replace: Boolean) {
        lock.withLock { dao.restore(data, replace) }
        if (replace) settings.restore(data.settings)
        catchUp()
    }
}

private fun startOfToday() = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
