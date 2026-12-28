package com.moneybalancer.app.sorter

import com.moneybalancer.app.model.Category
import com.moneybalancer.app.model.Txn
import com.moneybalancer.app.model.TxnType
import kotlin.math.exp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Categories for a note, most likely first. [category] is set only when the first is a good bet. */
data class Suggestion(val ranked: List<Category>, val category: Category?, val why: String?)

/**
 * Works out what an entry belongs to, entirely on the phone:
 *  1. The same note was used before: follow the most recent choice.
 *  2. Otherwise find the notes closest in meaning, among the built-in examples and the user's own
 *     entries, and let them vote. Closer notes count more, and the user's own count double.
 *
 * So correcting a category is all the teaching it needs. Without a [loadModel] result it still ranks
 * categories by how often they are used.
 */
class CategorySorter(private val loadModel: () -> MeaningModel?) {
    private val lock = Mutex()
    private var model: MeaningModel? = null
    private var isLoaded = false
    private var spelling: Spelling? = null
    private val meanings = HashMap<String, FloatArray>()

    /** Loads the model and reads recent notes ahead of time, so the first suggestion is quick. */
    suspend fun warmUp(txns: List<Txn>) = working { ownExamples(txns) }

    suspend fun suggest(note: String, type: TxnType?, txns: List<Txn>): Suggestion = working {
        val words = wordsIn(note)
        val usual = usualOrder(type, txns)
        if (words.isEmpty()) return@working Suggestion(usual, null, null)

        val before = txns.sortedByDescending { it.id }
            .find { (type == null || it.category.type == type) && wordsIn(it.note) == words }
        val votes = votesFor(note, type, txns)
        if (before != null) {
            return@working Suggestion(
                (listOf(before.category) + votes.ranked + usual).distinct(),
                before.category,
                "You used ${before.category.label} for “${note.trim()}” last time.",
            )
        }
        votes.toSuggestion(usual)
    }

    /**
     * For a bill: the shop's name and the printed items all vote. A line counts by how close it is to
     * something known, so an unknown shop name ("Saman Stores") leaves the decision to its items.
     */
    suspend fun suggestForBill(shop: String?, rows: List<String>, txns: List<Txn>): Suggestion = working {
        val type = TxnType.EXPENSE
        val items = rows.filter { row -> wordsIn(row).any { it.length >= 3 } && !NOT_AN_ITEM.containsMatchIn(row) }
            .take(MOST_ITEMS)
            .map { wordsIn(it).joinToString(" ") }
        val total = Votes()
        shop?.let { total.add(votesFor(it, type, txns), SHOP_WEIGHT) }
        items.forEach { total.add(votesFor(it, type, txns), 1.0 / items.size) }
        total.toSuggestion(usualOrder(type, txns))
    }

    private suspend fun <T> working(block: () -> T): T = withContext(Dispatchers.Default) {
        lock.withLock {
            if (!isLoaded) {
                model = loadModel()
                isLoaded = true
            }
            block()
        }
    }

    private class Votes {
        val byCategory = HashMap<Category, Double>()
        /** The closest note behind each category's votes, with the sentence that explains it. */
        val reasons = HashMap<Category, Pair<Double, String>>()
        val ranked get() = byCategory.entries.sortedByDescending { it.value }.map { it.key }

        fun vote(category: Category, weight: Double, why: String) {
            byCategory.merge(category, weight, Double::plus)
            if (weight > (reasons[category]?.first ?: 0.0)) reasons[category] = weight to why
        }

        /** How close the closest note was. */
        var closest = 0f

        /** Adds shares of the vote, not raw votes, so that one line can't outvote the whole bill. */
        fun add(other: Votes, mostWeight: Double) {
            val weight = mostWeight * other.closest * other.closest * other.closest
            val all = other.byCategory.values.sum()
            if (all == 0.0) return
            other.byCategory.forEach { (category, votes) ->
                val share = votes / all * weight
                byCategory.merge(category, share, Double::plus)
                if (share > (reasons[category]?.first ?: 0.0)) {
                    reasons[category] = share to other.reasons.getValue(category).second
                }
            }
        }

        fun toSuggestion(usual: List<Category>): Suggestion {
            val best = ranked.firstOrNull() ?: return Suggestion(usual, null, null)
            val share = byCategory.getValue(best) / byCategory.values.sum()
            val isSure = share >= SURE
            return Suggestion(
                (ranked + usual).distinct(),
                best.takeIf { isSure },
                reasons.getValue(best).second.takeIf { isSure },
            )
        }
    }

    private fun votesFor(note: String, type: TxnType?, txns: List<Txn>): Votes {
        val votes = Votes()
        val model = model ?: return votes
        val spelling = spelling ?: Spelling(model.examples.map { it.note }, model.pieces::isWholeWord).also { spelling = it }
        val corrected = spelling.correct(note)
        val meaning = meaningOf(corrected, model)

        class Near(val example: Example, val closeness: Float, val isOwn: Boolean)
        val near = model.examples.map { Near(it, closeness(meaning, it.meaning), false) } +
            ownExamples(txns).map { Near(it, closeness(meaning, it.meaning), true) }
        near.filter { type == null || it.example.category.type == type }
            .sortedByDescending { it.closeness }
            .take(VOTERS)
            .filter { it.closeness >= UNRELATED }
            .onEach { votes.closest = maxOf(votes.closest, it.closeness) }
            .forEach {
                val category = it.example.category
                val why = when {
                    it.isOwn -> "Like “${it.example.note}”, which you put in ${category.label}."
                    it.example.note == corrected.trim() -> "“${it.example.note}” is usually ${category.label}."
                    else -> "Close to “${it.example.note}”, which is usually ${category.label}."
                }
                votes.vote(category, exp(it.closeness / SOFTNESS) * if (it.isOwn) 2 else 1, why)
            }
        return votes
    }

    private fun ownExamples(txns: List<Txn>): List<Example> {
        val model = model ?: return emptyList()
        return txns.sortedByDescending { it.id }
            .filter { wordsIn(it.note).isNotEmpty() }
            .distinctBy { it.note.lowercase() }
            .take(OWN_NOTES)
            .map { Example(it.note, it.category, meaningOf(it.note.lowercase(), model)) }
    }

    private fun meaningOf(text: String, model: MeaningModel) = meanings.getOrPut(text) { model.meaningOf(text) }

    private companion object {
        // Chosen by leaving out one built-in example at a time and sorting it by the others.
        const val VOTERS = 15
        const val SOFTNESS = 0.12
        /** Share of the votes needed to fill the category in without asking. */
        const val SURE = 0.45
        const val UNRELATED = 0.25f
        const val OWN_NOTES = 100
        const val MOST_ITEMS = 12
        const val SHOP_WEIGHT = 1.5
        val NOT_AN_ITEM = Regex(
            "total|cash|change|balance|discount|invoice|receipt|\\btel\\b|phone|date|time|thank|welcome|vat|tax|" +
                "cashier|amount|\\bqty\\b|price|\\bno\\b|www|card",
            RegexOption.IGNORE_CASE,
        )
    }
}

private val STUDENT_ORDER = listOf(
    Category.FOOD, Category.TRANSPORT, Category.GROCERIES, Category.PHONE, Category.EDUCATION, Category.SHOPPING,
)

/** Most used lately first, then what students spend on most often. */
internal fun usualOrder(type: TxnType?, txns: List<Txn>): List<Category> {
    val wanted = type ?: TxnType.EXPENSE
    val used = txns.asSequence().filter { it.category.type == wanted }.sortedByDescending { it.id }.take(40)
        .groupingBy { it.category }.eachCount().entries.sortedByDescending { it.value }.map { it.key }
    return (used + STUDENT_ORDER.filter { it.type == wanted } + Category.of(wanted)).distinct()
}
