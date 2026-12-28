package com.moneybalancer.app

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.moneybalancer.app.logic.MonthReport
import com.moneybalancer.app.logic.Receipt
import com.moneybalancer.app.logic.buildMonthReport
import com.moneybalancer.app.logic.parseReceipt
import com.moneybalancer.app.model.Budget
import com.moneybalancer.app.model.Category
import com.moneybalancer.app.model.Txn
import com.moneybalancer.app.model.TxnType
import com.moneybalancer.app.scan.readText
import com.moneybalancer.app.sorter.Suggestion
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.CancellationException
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

data class UiState(
    val month: YearMonth,
    val report: MonthReport,
    /** Every entry, in any month. */
    val txns: List<Txn>,
)

sealed interface Scan {
    data object None : Scan
    data object Reading : Scan
    data class Read(val receipt: Receipt) : Scan
    data object Failed : Scan
}

class MoneyViewModel(app: Application, private val saved: SavedStateHandle) : AndroidViewModel(app) {
    private val dao = (app as MoneyApp).dao
    private val writeScope = (app as MoneyApp).writeScope
    private val sorter = (app as MoneyApp).sorter
    private val month = MutableStateFlow(saved.get<String>("month")?.let(YearMonth::parse) ?: YearMonth.now())
    private val today = MutableStateFlow(LocalDate.now())
    private var reading: Job? = null

    /** Null until the saved data has loaded. */
    val state: StateFlow<UiState?> =
        combine(dao.txns(), dao.budgets(), month, today) { txns, budgets, month, today ->
            UiState(
                month = month,
                report = buildMonthReport(txns, budgets, month, today),
                txns = txns,
            )
        }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** A bill that was read is kept if Android closes the app in the background; its photo is gone. */
    val scan = MutableStateFlow<Scan>(saved.get<Receipt>("receipt")?.let(Scan::Read) ?: Scan.None)

    /** The entry just added, while it can still be undone. */
    val added = MutableStateFlow<Txn?>(null)

    init {
        viewModelScope.launch { sorter.warmUp(dao.txns().first()) }
        viewModelScope.launch { month.collect { saved["month"] = it.toString() } }
        viewModelScope.launch { scan.collect { saved["receipt"] = (it as? Scan.Read)?.receipt } }
    }

    /** What an entry belongs to. For a bill whose shop name was left as it is, the items count too. */
    suspend fun suggest(note: String, type: TxnType?, receipt: Receipt?): Suggestion {
        val txns = state.value?.txns.orEmpty()
        return if (receipt != null && note == receipt.shop.orEmpty()) {
            sorter.suggestForBill(receipt.shop, receipt.allText.lines(), txns)
        } else {
            sorter.suggest(note, type, txns)
        }
    }

    fun showMonth(value: YearMonth) {
        month.value = value
    }

    /** Called when the app is opened again, which may be on a later day. */
    fun refreshToday() {
        val now = LocalDate.now()
        if (month.value == YearMonth.from(today.value)) month.value = YearMonth.from(now)
        today.value = now
    }

    /** The file the camera writes to. It is deleted once it has been read. */
    fun photoFile(): File =
        File(getApplication<Application>().cacheDir, "bills").apply { mkdirs() }.resolve("bill.jpg")

    fun readBill(photo: Uri) {
        reading?.cancel()
        scan.value = Scan.Reading
        reading = viewModelScope.launch {
            scan.value = try {
                val receipt = parseReceipt(readText(getApplication(), photo), LocalDate.now())
                if (receipt.allText.isBlank()) Scan.Failed else Scan.Read(receipt)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("Scan", "The photo couldn't be read", e)
                Scan.Failed
            } finally {
                photoFile().delete()
            }
        }
    }

    fun endScan() {
        reading?.cancel()
        scan.value = Scan.None
    }

    fun save(txn: Txn) {
        refreshToday() // the app may have been open since yesterday
        writeScope.launch {
            val id = dao.save(txn)
            if (txn.id == 0L) added.value = txn.copy(id = id)
            // Show the month the entry landed in, so it is visible after saving.
            month.value = YearMonth.from(txn.date)
        }
    }

    fun delete(txn: Txn) {
        writeScope.launch { dao.deleteTxn(txn.id) }
    }

    /** A null limit removes the budget. */
    fun setBudget(category: Category, limitCents: Long?) {
        writeScope.launch {
            if (limitCents == null) dao.deleteBudget(category)
            else dao.save(Budget(category, limitCents))
        }
    }
}
