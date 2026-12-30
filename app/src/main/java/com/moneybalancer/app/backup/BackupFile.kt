package com.moneybalancer.app.backup

import com.moneybalancer.app.logic.centsToInput
import com.moneybalancer.app.logic.parseCents
import com.moneybalancer.app.model.Account
import com.moneybalancer.app.model.AccountUse
import com.moneybalancer.app.model.Budget
import com.moneybalancer.app.model.Category
import com.moneybalancer.app.model.Comparison
import com.moneybalancer.app.model.KokoRound
import com.moneybalancer.app.model.Routine
import com.moneybalancer.app.model.SavedSum
import com.moneybalancer.app.model.Txn
import com.moneybalancer.app.model.TxnType
import com.moneybalancer.app.model.waysFromText
import com.moneybalancer.app.model.waysToText
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit

data class AllData(
    val txns: List<Txn>,
    val budgets: List<Budget>,
    val routines: List<Routine>,
    val rounds: List<KokoRound>,
    val accounts: List<Account> = emptyList(),
    val comparisons: List<Comparison> = emptyList(),
    val sums: List<SavedSum> = emptyList(),
    /** Settings and the plan, by name. */
    val settings: Map<String, String> = emptyMap(),
)

class Backup(val made: LocalDateTime, val data: AllData)

class NotABackup(message: String) : Exception(message)

private const val TITLE = "Money Balancer backup"
private const val FORMAT = 1

/** Plain text that can be read without the app: one line per thing, parts split by " | ". */
fun writeBackup(data: AllData, made: LocalDateTime): String = buildString {
    fun section(name: String, columns: String, lines: List<List<Any?>>) {
        appendLine("\n[$name]\n# $columns")
        lines.forEach { line -> appendLine(line.joinToString(" | ") { hide(it?.toString().orEmpty()) }) }
    }
    appendLine(TITLE)
    appendLine("Made: ${made.truncatedTo(ChronoUnit.SECONDS)}")
    appendLine("Format: $FORMAT")
    section("Entries", "date | time | amount in rupees | category | note | added by", data.txns.sortedWith(compareBy({ it.date }, { it.id })).map {
        listOf(it.date, it.time, centsToInput(it.amountCents), it.category.name, it.note, it.origin)
    })
    section("Limits", "category | rupees a month", data.budgets.map { listOf(it.category.name, centsToInput(it.limitCents)) })
    section("Routines", "name | amount | category | next date | every months | day", data.routines.map {
        listOf(it.name, centsToInput(it.amountCents), it.category.name, it.nextDate, it.everyMonths, it.dayOfMonth)
    })
    section("Koko", "buy | shop | category | round | amount | date | paid", data.rounds.map {
        listOf(it.purchase, it.shop, it.category.name, it.number, centsToInput(it.amountCents), it.date, if (it.isPaid) "yes" else "no")
    })
    section("Accounts", "last digits | name | for | cents in it | as of", data.accounts.map { listOf(it.digits, it.name, it.use.name, it.balanceCents, it.balanceAt) })
    section("Comparisons", "number | name | days a month | ways and what they cost, in cents", data.comparisons.map { listOf(it.id, it.name, it.days, waysToText(it.ways)) })
    section("Sums", "number | name | sum", data.sums.map { listOf(it.id, it.name, it.text) })
    section("Settings", "name | value", data.settings.toSortedMap().map { listOf(it.key, it.value) })
    appendLine("\nEnd")
}

/** Throws [NotABackup] with a plain reason when the file is something else, cut short or damaged. */
fun readBackup(text: String): Backup {
    val lines = text.removePrefix("\uFEFF").lines().map { it.trimEnd('\r') }
    if (lines.firstOrNull()?.trim() != TITLE) throw NotABackup("This isn't a Money Balancer backup.")
    val format = lines.find { it.startsWith("Format: ") }?.removePrefix("Format: ")?.trim()?.toIntOrNull()
    if (format == null || format > FORMAT) throw NotABackup("This backup is from a newer version. Update the app first.")
    if (lines.none { it == "End" }) throw NotABackup("This backup is cut short. Try an older one.")
    val sections = HashMap<String, MutableList<List<String>>>()
    var section = ""
    lines.forEachIndexed { i, line ->
        when {
            line.startsWith("[") && line.endsWith("]") -> section = line.trim('[', ']')
            section.isEmpty() || line.isBlank() || line.startsWith("# ") || line == "End" -> Unit
            else -> sections.getOrPut(section) { mutableListOf() } += (listOf("${i + 1}") + line.split(" | ").map(::show))
        }
    }
    fun <T> read(name: String, make: (List<String>) -> T): List<T> = sections[name].orEmpty().map { parts ->
        try {
            make(parts.drop(1))
        } catch (e: Exception) {
            throw NotABackup("Line ${parts[0]} of the backup is damaged.")
        }
    }
    fun category(name: String) = if (name == "RENT") Category.BILLS else Category.valueOf(name)
    fun cents(text: String) = parseCents(text)!!
    return Backup(
        made = lines.find { it.startsWith("Made: ") }?.removePrefix("Made: ")
            ?.let { runCatching { LocalDateTime.parse(it.trim()) }.getOrNull() } ?: throw NotABackup("This backup has no date."),
        data = AllData(
            txns = read("Entries") { Txn(0, cents(it[2]), category(it[3]), it[4], LocalDate.parse(it[0]), it[1].ifEmpty { null }?.let(LocalTime::parse), it[5]) },
            budgets = read("Limits") { Budget(category(it[0]), cents(it[1])) },
            routines = read("Routines") { Routine(0, it[0], cents(it[1]), category(it[2]), LocalDate.parse(it[3]), it[4].toInt(), it[5].toInt()) },
            rounds = read("Koko") { KokoRound(0, it[0].toLong(), it[1], category(it[2]), it[3].toInt(), cents(it[4]), LocalDate.parse(it[5]), it[6] == "yes") },
            accounts = read("Accounts") { Account(it[0], it[1], AccountUse.valueOf(it[2]), it[3].toLong(), LocalDateTime.parse(it[4])) },
            comparisons = read("Comparisons") { Comparison(it[0].toLong(), it[1], it[2].toInt(), waysFromText(it[3])) },
            sums = read("Sums") { SavedSum(it[0].toLong(), text = it[2], name = it[1]) },
            settings = read("Settings") { it[0] to it[1] }.toMap(),
        ),
    )
}

/** Keeps a note with a line break or a "|" in one part of one line. */
private fun hide(text: String) = text.replace("\\", "\\\\").replace("\n", "\\n").replace("\r", "").replace("|", "\\p")
private fun show(text: String) = Regex("\\\\(.)").replace(text) {
    when (it.groupValues[1]) { "n" -> "\n"; "p" -> "|"; else -> "\\" }
}

/** What [from] has that [have] doesn't. Two equal coffees on one day are two entries, so equals are counted. */
fun newIn(from: AllData, have: AllData): AllData {
    fun <T> List<T>.without(old: List<T>, same: (T) -> Any): List<T> {
        val left = old.groupingBy(same).eachCount().toMutableMap()
        return filter { item ->
            val count = left[same(item)] ?: 0
            if (count > 0) left[same(item)] = count - 1
            count == 0
        }
    }
    return AllData(
        txns = from.txns.without(have.txns) { it.copy(id = 0) },
        budgets = from.budgets.filter { b -> have.budgets.none { it.category == b.category } },
        routines = from.routines.without(have.routines) { it.name.lowercase() },
        rounds = from.rounds.filter { r -> have.rounds.none { it.purchase == r.purchase && it.number == r.number } },
        accounts = from.accounts.filter { a -> have.accounts.none { it.digits == a.digits } },
        comparisons = from.comparisons.filter { c -> have.comparisons.none { it.id == c.id } },
        sums = from.sums.filter { s -> have.sums.none { it.id == s.id } },
        settings = from.settings,
    )
}

/** A table for Excel or Google Sheets. */
fun writeTable(txns: List<Txn>): String = buildString {
    append('\uFEFF') // tells Excel that Sinhala letters may follow
    appendLine("Date,Time,In or out,Amount,Category,Note")
    txns.sortedWith(compareBy({ it.date }, { it.time ?: LocalTime.MIN })).forEach {
        // A note that starts like a formula must stay text in a spreadsheet.
        val note = if (it.note.firstOrNull() in listOf('=', '+', '-', '@')) "'${it.note}" else it.note
        val direction = if (it.category.type == TxnType.INCOME) "In" else "Out"
        appendLine(listOf(it.date, it.time ?: "", direction, centsToInput(it.amountCents), it.category.label, note)
            .joinToString(",") { part -> "\"" + part.toString().replace("\"", "\"\"") + "\"" })
    }
}
