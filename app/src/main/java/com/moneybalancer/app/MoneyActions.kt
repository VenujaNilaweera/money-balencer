package com.moneybalancer.app

import android.net.Uri
import com.moneybalancer.app.backup.Backup
import com.moneybalancer.app.logic.Receipt
import com.moneybalancer.app.model.Account
import com.moneybalancer.app.model.BankMessage
import com.moneybalancer.app.model.Category
import com.moneybalancer.app.model.Comparison
import com.moneybalancer.app.model.Draft
import com.moneybalancer.app.model.Guess
import com.moneybalancer.app.model.KokoRound
import com.moneybalancer.app.model.Routine
import com.moneybalancer.app.model.SavedSum
import com.moneybalancer.app.model.Txn
import com.moneybalancer.app.model.TxnType
import com.moneybalancer.app.sorter.Suggestion
import com.moneybalancer.app.update.Updater
import java.io.File
import java.time.YearMonth

/** What the screens can ask for. Kept apart from the view model, so tests can draw screens without one. */
interface MoneyActions {
    suspend fun suggest(note: String, type: TxnType?, receipt: Receipt?): Suggestion
    fun showMonth(value: YearMonth)

    fun save(txn: Txn)
    fun saveAll(txns: List<Txn>)
    fun delete(txn: Txn)
    fun addedSeen()

    fun photoFile(): File
    /** [isKoko] when the picture is known to be a Koko screenshot; otherwise it is found out. */
    fun readBill(photo: Uri, isKoko: Boolean = false)
    fun endScan()

    /** A null limit removes the budget. */
    fun setBudget(category: Category, limitCents: Long?)
    fun usePlan(limits: Map<Category, Long>)

    fun save(routine: Routine)
    fun delete(routine: Routine)
    fun saveKoko(rounds: List<KokoRound>)
    fun deleteKoko(purchase: Long)

    /** What a bank message would be saved as. */
    suspend fun guess(message: BankMessage): Guess
    /** The filled-in form for the message with this key, or null when it was dealt with already. */
    suspend fun draftOf(key: String): Draft?
    fun add(message: BankMessage)
    fun ignore(message: BankMessage)
    fun save(account: Account)
    /** It comes back with the bank's next message about it. */
    fun remove(account: Account)
    fun turnMessages(on: Boolean)

    fun save(comparison: Comparison)
    fun delete(comparison: Comparison)
    fun save(sum: SavedSum)
    fun delete(sum: SavedSum)

    /** Remembers the folder and makes the first backup there. Returns whether that worked. */
    suspend fun chooseBackupFolder(folder: Uri): Boolean
    suspend fun backUpNow(): Boolean
    /** Throws [com.moneybalancer.app.backup.NotABackup] with a reason to show. */
    suspend fun openBackup(file: Uri): Backup
    suspend fun restore(backup: Backup, replace: Boolean)
    suspend fun writeTable(file: Uri): Boolean

    val updater: Updater
    suspend fun backUpBeforeUpdate()
}
