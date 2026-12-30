package com.moneybalancer.app

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.moneybalancer.app.backup.Backup
import com.moneybalancer.app.backup.BackupFolder
import com.moneybalancer.app.backup.NotABackup
import com.moneybalancer.app.backup.readBackup
import com.moneybalancer.app.backup.writeTable
import com.moneybalancer.app.bank.MessageWatch
import com.moneybalancer.app.logic.BudgetState
import com.moneybalancer.app.logic.BudgetStatus
import com.moneybalancer.app.logic.KokoShot
import com.moneybalancer.app.logic.MonthReport
import com.moneybalancer.app.logic.Receipt
import com.moneybalancer.app.logic.buildMonthReport
import com.moneybalancer.app.logic.isTitle
import com.moneybalancer.app.logic.named
import com.moneybalancer.app.logic.parseReceipt
import com.moneybalancer.app.logic.readKoko
import com.moneybalancer.app.logic.showsKoko
import com.moneybalancer.app.model.Account
import com.moneybalancer.app.model.BankMessage
import com.moneybalancer.app.model.Budget
import com.moneybalancer.app.model.Category
import com.moneybalancer.app.model.Comparison
import com.moneybalancer.app.model.Draft
import com.moneybalancer.app.model.FROM_BANK
import com.moneybalancer.app.model.Guess
import com.moneybalancer.app.model.KokoRound
import com.moneybalancer.app.model.MessageState
import com.moneybalancer.app.model.Routine
import com.moneybalancer.app.model.SavedSum
import com.moneybalancer.app.model.Txn
import com.moneybalancer.app.model.TxnType
import com.moneybalancer.app.scan.readText
import com.moneybalancer.app.sorter.Suggestion
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class UiState(
    val month: YearMonth,
    val report: MonthReport,
    /** Every entry, in any month. */
    val txns: List<Txn>,
    val routines: List<Routine> = emptyList(),
    val rounds: List<KokoRound> = emptyList(),
    /** Payments the bank told about that wait for a yes or no. */
    val inbox: List<BankMessage> = emptyList(),
    val today: LocalDate = LocalDate.now(),
    val accounts: List<Account> = emptyList(),
    /** Everything the bank told, dealt with or not. */
    val messages: List<BankMessage> = emptyList(),
    /** Newest first, both. */
    val comparisons: List<Comparison> = emptyList(),
    val sums: List<SavedSum> = emptyList(),
)

/** An entry that was just saved. */
data class Added(val txns: List<Txn>, val limit: BudgetState = BudgetState.OK)

sealed interface Scan {
    data object None : Scan
    data object Reading : Scan
    data class Read(val receipt: Receipt) : Scan
    /** The picture was a screenshot of a Koko buy. */
    data class Koko(val shot: KokoShot) : Scan
    /** The photo opened, but nothing in it looks like print. */
    data object NoText : Scan
    /** The photo couldn't be opened or the reader stopped. */
    data class Failed(val reason: String) : Scan
}

private const val MOST_SUMS = 40

class MoneyViewModel(app: Application, private val saved: SavedStateHandle) : AndroidViewModel(app), MoneyActions {
    private val dao = (app as MoneyApp).dao
    private val writeScope = (app as MoneyApp).writeScope
    private val sorter = (app as MoneyApp).sorter
    private val settings = (app as MoneyApp).settings
    private val bookkeeper = (app as MoneyApp).bookkeeper
    private val month = MutableStateFlow(saved.get<String>("month")?.let(YearMonth::parse) ?: YearMonth.now())
    private val today = MutableStateFlow(LocalDate.now())
    private var reading: Job? = null

    /** Null until the saved data has loaded. */
    val state: StateFlow<UiState?> =
        combine(
            combine(dao.txns(), dao.budgets(), dao.routines(), dao.kokoRounds(), combine(dao.bankMessages(), dao.accounts(), ::Pair)) { txns, budgets, routines, rounds, (messages, accounts) ->
                { month: YearMonth, today: LocalDate ->
                    UiState(
                        month = month,
                        report = buildMonthReport(txns, budgets, month, today, routines, rounds),
                        txns = txns, routines = routines, rounds = rounds,
                        // A warning is asked about first.
                        inbox = messages.filter { it.state == MessageState.NEW }.sortedBy { it.warning == null }, today = today,
                        accounts = accounts, messages = messages,
                    )
                }
            },
            month, today, dao.comparisons(), dao.sums(),
        ) { make, month, today, comparisons, sums -> make(month, today).copy(comparisons = comparisons, sums = sums) }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** A bill that was read is kept if Android closes the app in the background; its photo is gone. */
    val scan = MutableStateFlow<Scan>(saved.get<Receipt>("receipt")?.let(Scan::Read) ?: Scan.None)

    /** What was just added, while it can still be undone. */
    val added = MutableStateFlow<Added?>(null)

    /** Counts how often the app was opened, since some questions come once each time. Turning the phone isn't opening. */
    val opening = MutableStateFlow(0)
    var isTurning = false

    fun opened() {
        if (!isTurning) opening.value++
        isTurning = false
    }

    init {
        viewModelScope.launch { sorter.warmUp(dao.txns().first()) }
        viewModelScope.launch { month.collect { saved["month"] = it.toString() } }
        viewModelScope.launch { scan.collect { saved["receipt"] = (it as? Scan.Read)?.receipt } }
    }

    /** What an entry belongs to. For a bill whose shop name was left as it is, the items count too. */
    override suspend fun suggest(note: String, type: TxnType?, receipt: Receipt?): Suggestion {
        val txns = state.value?.txns.orEmpty()
        return if (receipt != null && receipt.isTitle(note)) {
            val guess = sorter.suggestForBill(receipt.shop, receipt.allText.lines(), txns)
            val category = receipt.category ?: return guess
            Suggestion((listOf(category) + guess.ranked).distinct(), category, guess.why.takeIf { guess.category == category })
        } else {
            sorter.suggest(note, type, txns)
        }
    }

    override fun showMonth(value: YearMonth) {
        month.value = value
    }

    /** Called when the app is opened again, which may be on a later day. */
    fun refreshToday() {
        val now = LocalDate.now()
        if (month.value == YearMonth.from(today.value)) month.value = YearMonth.from(now)
        today.value = now
        writeScope.launch { bookkeeper.onOpen() }
    }

    /** The file the camera writes to. It is deleted once it has been read. */
    override fun photoFile(): File =
        File(getApplication<Application>().cacheDir, "bills").apply { mkdirs() }.resolve("bill.jpg")

    override fun readBill(photo: Uri, isKoko: Boolean) {
        reading?.cancel()
        scan.value = Scan.Reading
        reading = viewModelScope.launch {
            scan.value = try {
                val pieces = readText(getApplication(), photo)
                val now = LocalDate.now()
                if (isKoko || showsKoko(pieces, now)) {
                    readKoko(pieces, now).let { if (it.isEmpty) Scan.NoText else Scan.Koko(it) }
                } else {
                    val receipt = parseReceipt(pieces, now)
                    if (receipt.allText.isBlank()) Scan.NoText else Scan.Read(receipt.named(bookkeeper.categoryOf(receipt, dao.txns().first())))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("Scan", "The photo couldn't be read", e)
                Scan.Failed(e.javaClass.simpleName)
            } catch (e: OutOfMemoryError) {
                Log.w("Scan", "Not enough memory for the photo", e)
                Scan.Failed("the phone is short of memory")
            } finally {
                photoFile().delete()
            }
        }
    }

    override fun endScan() {
        reading?.cancel()
        scan.value = Scan.None
    }

    override fun save(txn: Txn) {
        today.value = LocalDate.now() // the app may have been open since yesterday
        writeScope.launch {
            val id = dao.save(txn)
            if (txn.id == 0L && txn.origin.startsWith(FROM_BANK)) bookkeeper.addedAs(txn.origin.removePrefix(FROM_BANK), id)
            // Show the month the entry landed in, so it is visible after saving.
            month.value = YearMonth.from(txn.date)
            if (txn.id == 0L) added.value = Added(listOf(txn.copy(id = id)), limitAfter(txn))
        }
    }

    /** Whether this very entry brought its category close to its monthly limit, or over it. */
    private suspend fun limitAfter(txn: Txn): BudgetState {
        val limit = dao.budgets().first().find { it.category == txn.category }?.limitCents ?: return BudgetState.OK
        val spent = dao.txns().first().filter { it.category == txn.category && YearMonth.from(it.date) == YearMonth.from(txn.date) }
            .sumOf { it.amountCents }
        fun state(cents: Long) = BudgetStatus(txn.category, limit, cents, null).state
        return state(spent).takeIf { it != state(spent - txn.amountCents) } ?: BudgetState.OK
    }

    override fun saveAll(txns: List<Txn>) {
        writeScope.launch { added.value = Added(txns.map { it.copy(id = dao.save(it)) }) }
    }

    override fun delete(txn: Txn) {
        writeScope.launch { dao.deleteTxn(txn.id) }
    }

    override fun addedSeen() {
        added.value = null
    }

    override fun setBudget(category: Category, limitCents: Long?) {
        writeScope.launch {
            if (limitCents == null) dao.deleteBudget(category)
            else dao.save(Budget(category, limitCents))
        }
    }

    override fun usePlan(limits: Map<Category, Long>) {
        writeScope.launch { limits.forEach { (category, cents) -> dao.save(Budget(category, cents)) } }
    }

    /** One that is due already is booked at once. */
    override fun save(routine: Routine) {
        writeScope.launch {
            dao.save(routine)
            bookkeeper.catchUp()
        }
    }

    override fun delete(routine: Routine) {
        writeScope.launch { dao.deleteRoutine(routine.id) }
    }

    override fun saveKoko(rounds: List<KokoRound>) {
        writeScope.launch {
            dao.save(rounds)
            bookkeeper.catchUp()
        }
    }

    override fun deleteKoko(purchase: Long) {
        writeScope.launch { dao.deleteKoko(purchase) }
    }

    override suspend fun guess(message: BankMessage): Guess = bookkeeper.guess(message)

    override suspend fun draftOf(key: String): Draft? = bookkeeper.waiting(key)?.let { bookkeeper.guess(it).toDraft() }

    override fun add(message: BankMessage) {
        writeScope.launch { bookkeeper.add(message)?.let { added.value = Added(listOf(it), limitAfter(it)) } }
    }

    override fun ignore(message: BankMessage) {
        writeScope.launch { bookkeeper.ignore(message.key) }
    }

    override fun save(account: Account) {
        writeScope.launch { dao.saveAccounts(listOf(account)) }
    }

    override fun remove(account: Account) {
        writeScope.launch { dao.deleteAccount(account.digits) }
    }

    /** A comparison is saved with every letter, so the last one has to stay the last. */
    private val order = Mutex()
    private fun inOrder(write: suspend () -> Unit) {
        writeScope.launch(start = CoroutineStart.UNDISPATCHED) { order.withLock { write() } }
    }

    override fun save(comparison: Comparison) = inOrder { dao.save(comparison) }
    override fun delete(comparison: Comparison) = inOrder { dao.deleteComparison(comparison.id) }
    override fun save(sum: SavedSum) = inOrder {
        dao.save(sum)
        dao.trimSums(MOST_SUMS)
    }
    override fun delete(sum: SavedSum) = inOrder { dao.deleteSum(sum.id) }

    override fun turnMessages(on: Boolean) {
        // Older payments are probably part of the balance the user started with.
        settings.turnMessages(on, LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli())
        MessageWatch.update(getApplication())
        if (on) writeScope.launch { bookkeeper.readInbox(asks = false) }
    }

    override suspend fun chooseBackupFolder(folder: Uri): Boolean {
        val lasting = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        getApplication<Application>().contentResolver.takePersistableUriPermission(folder, lasting)
        settings.chooseBackupFolder(folder.toString())
        return bookkeeper.backUp()
    }

    override suspend fun backUpNow() = bookkeeper.backUp()

    override suspend fun openBackup(file: Uri): Backup = withContext(Dispatchers.IO) {
        val text = try {
            // A backup is small; a video picked by mistake must not fill the memory.
            getApplication<Application>().contentResolver.openInputStream(file)?.use { it.readNBytesUpTo(20_000_000).decodeToString() }
        } catch (e: IOException) {
            Log.w("Backup", "The file couldn't be opened", e)
            null
        }
        readBackup(text ?: throw NotABackup("The file couldn't be opened."))
    }

    override suspend fun restore(backup: Backup, replace: Boolean) = bookkeeper.restore(backup.data, replace)

    override suspend fun writeTable(file: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            BackupFolder(getApplication()).put(file, writeTable(dao.txns().first()))
            true
        } catch (e: Exception) {
            Log.w("Backup", "The table couldn't be written", e)
            false
        }
    }

    override val updater get() = getApplication<MoneyApp>().updater

    override suspend fun backUpBeforeUpdate() = bookkeeper.backUpBeforeUpdate()
}

private fun InputStream.readNBytesUpTo(most: Int): ByteArray {
    val out = ByteArrayOutputStream()
    val part = ByteArray(64 * 1024)
    while (out.size() < most) {
        val size = read(part)
        if (size < 0) break
        out.write(part, 0, size)
    }
    return out.toByteArray()
}
