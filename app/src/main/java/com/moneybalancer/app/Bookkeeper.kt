package com.moneybalancer.app

import com.moneybalancer.app.backup.AllData
import com.moneybalancer.app.backup.BackupFolder
import com.moneybalancer.app.bank.Inbox
import com.moneybalancer.app.bank.followed
import com.moneybalancer.app.bank.isVague
import com.moneybalancer.app.bank.matched
import com.moneybalancer.app.bank.warningFor
import com.moneybalancer.app.bank.withOwnMoves
import com.moneybalancer.app.logic.Receipt
import com.moneybalancer.app.logic.named
import com.moneybalancer.app.logic.plainCategory
import com.moneybalancer.app.logic.upcoming
import com.moneybalancer.app.logic.whatIsDue
import com.moneybalancer.app.model.AccountUse
import com.moneybalancer.app.model.BankMessage
import com.moneybalancer.app.model.Category
import com.moneybalancer.app.model.FROM_BANK
import com.moneybalancer.app.model.Guess
import com.moneybalancer.app.model.MessageState
import com.moneybalancer.app.model.Movement
import com.moneybalancer.app.model.Txn
import com.moneybalancer.app.model.TxnType
import com.moneybalancer.app.model.Warning
import com.moneybalancer.app.reminder.Notices
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.delay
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
        if (!settings.accountsFound) {
            val start = LocalDate.now().minusDays(DAYS_LOOKED_BACK).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            lookBack(inbox.paymentsSince(start), settings.messagesReadUntil)
            settings.findAccounts(isDone = true)
        }
        take(inbox.paymentsSince(settings.messagesReadUntil), asks)
        settings.messagesRead(now)
    }

    /** Stores what messages said and adds it, or asks. A payment that is already an entry is only ticked off. */
    suspend fun take(messages: List<BankMessage>, asks: Boolean = true) {
        val new = lock.withLock { note(messages, isOld = false) }.filter { it.state == MessageState.NEW }
        // Moved to another own account, a second message follows at once and answers the question.
        if (new.any { it.movement == Movement.TRANSFER } && dao.accounts().first().size > 1) delay(OTHER_HALF_MS)
        new.mapNotNull { waiting(it.key) }.forEach { message ->
            val guess = guess(message)
            if (settings.messagesAddThemselves && guess.isSure && message.warning == null) add(message, guess.entry)?.let(notices::added)
            else if (asks && !app.isOnScreen) notices.ask(message, guess) // the open app asks by itself
        }
    }

    /** Finds the accounts and what came and went in the messages up to [until], without asking about any of it. */
    suspend fun lookBack(messages: List<BankMessage>, until: Long) = lock.withLock {
        val end = LocalDateTime.ofInstant(Instant.ofEpochMilli(until), ZoneId.systemDefault())
        // The newer ones are taken right after this.
        note(messages.filter { it.date.atTime(it.time ?: LocalTime.MIN) <= end }, isOld = true)
    }

    /** Writes down what the bank told: the balances, own transfers, cash, and payments to ask about. Returns what was new. */
    private suspend fun note(messages: List<BankMessage>, isOld: Boolean): List<BankMessage> {
        val told = followed(messages.distinctBy { it.key }, dao.accounts().first())
        dao.saveAccounts(told.accounts)
        val before = dao.bankMessages().first()
        val known = before.associateBy { it.key }
        // Older versions of the app didn't keep the account and the balance.
        dao.saveMessages(told.messages.mapNotNull { message ->
            known[message.key]?.takeIf { it.account == null && message.account != null }
                ?.copy(movement = message.movement, account = message.account, balanceCents = message.balanceCents)
        })
        val routines = dao.routines().first()
        val fresh = matched(told.messages.filter { it.key !in known }, dao.txns().first(), before)
        val new = withOwnMoves(fresh, before).map { message ->
            when {
                message.key in known -> message.also { undoOwnMove(known.getValue(it.key)) }
                message.state != MessageState.NEW -> message
                isOld || !message.isPayment && message.movement != Movement.REFUSED -> message.copy(state = MessageState.NOTED)
                else -> message.copy(warning = warningFor(message, before, routines, told.accounts))
            }
        }
        dao.saveMessages(new.map { if (isOld || it.feeCents == 0L || it.key in known) it else it.copy(entryId = dao.save(feeOf(it))) })
        correctRoutines(new)
        return new
    }

    /** It was asked about, or even added, before the other half of the transfer came. */
    private suspend fun undoOwnMove(message: BankMessage) {
        notices.clearPayment(message.key)
        dao.txns().first().find { it.id == message.entryId && it.origin == FROM_BANK + message.key }?.let { dao.deleteTxn(it.id) }
    }

    /** What the bank takes for the use of an ATM is spent, unlike the cash itself. */
    private fun feeOf(cash: BankMessage) =
        Txn(0, cash.feeCents, Category.OTHER_EXPENSE, "ATM fee", cash.date, cash.time, FROM_BANK + cash.key)

    /** A routine was booked with its usual amount. What the bank says is what it really cost. */
    private suspend fun correctRoutines(messages: List<BankMessage>) {
        val txns = dao.txns().first().associateBy { it.id }
        messages.filter { it.isPayment && it.amountCents > 0 }.forEach { message ->
            txns[message.entryId]?.takeIf { it.isPlanned && it.amountCents != message.amountCents }?.let { dao.save(it.copy(amountCents = message.amountCents)) }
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
    suspend fun waiting(key: String): BankMessage? = message(key)?.takeIf { it.state == MessageState.NEW }

    suspend fun message(key: String): BankMessage? = dao.bankMessages().first().find { it.key == key }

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
            val isSalary = message.amountCents >= SMALLEST_SALARY && dao.accounts().first().any { it.digits == message.account && it.use == AccountUse.SALARY }
            if (isSalary && before.isEmpty()) {
                return Guess(Txn(0, message.amountCents, Category.SALARY, if (isNamed) message.place else "Salary", message.date, message.time, origin), isSure = true, message.place)
            }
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
        val named = receipt.named(if (isNamed) before.firstOrNull()?.category ?: categoryOf(receipt, txns) ?: Category.BILLS.takeIf { message.warning == Warning.SUBSCRIPTION } else null)
        val note = usualNote ?: if (isNamed) named.title else ""
        return Guess(
            Txn(0, message.amountCents, named.category ?: Category.OTHER_EXPENSE, note, message.date, message.time, origin),
            isSure = isNamed && named.category != null && message.amountCents > 0, message.place,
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
        dao.txns().first(), dao.budgets().first(), dao.routines().first(), dao.kokoRounds().first(), dao.accounts().first(), dao.comparisons().first(), dao.sums().first(), settings.forBackup(),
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

private const val DAYS_LOOKED_BACK = 120L
private const val OTHER_HALF_MS = 5_000L
private const val SMALLEST_SALARY = 5_000_00L

private fun startOfToday() = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
