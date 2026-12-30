package com.moneybalancer.app.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlin.math.roundToLong

enum class Every { DAY, WEEK, MONTH }

/** What a day's ride burns. Nothing is counted until all three are known. */
data class Petrol(val km: Double = 0.0, val kmPerLitre: Double = 0.0, val litreCents: Long = 0) {
    val cents: Long get() = if (km > 0 && kmPerLitre > 0) (km / kmPerLitre * litreCents).roundToLong() else 0
}

/** One thing that a way of doing something costs, such as the train season. */
data class Cost(
    val name: String,
    val cents: Long,
    val times: Int = 1,
    val every: Every = Every.DAY,
    /** For a ride on one's own petrol, which [cents] is worked out from. */
    val petrol: Petrol? = null,
    /** Tells two rows of one comparison apart while it is open. */
    val id: Int = 0,
)

/** One way of doing the same thing, such as going by bus. */
data class Way(val name: String, val costs: List<Cost> = emptyList())

/** Ways of doing the same thing next to each other, by what they cost a month. */
@Entity(tableName = "comparison")
data class Comparison(
    /** When it was started, in milliseconds. */
    @PrimaryKey val id: Long,
    val name: String,
    /** How many days of a month count. */
    val days: Int,
    val ways: List<Way>,
) {
    fun nextId() = (ways.flatMap { it.costs }.maxOfOrNull { it.id } ?: 0) + 1
}

/** A sum from the calculator, kept so it can be used again. */
@Entity(tableName = "saved_sum")
data class SavedSum(@PrimaryKey val id: Long, val text: String, val name: String = "")

/** One line per way and per cost, for the database and the backup file. */
fun waysToText(ways: List<Way>): String {
    fun plain(name: String) = name.replace(Regex("[\\t\\r\\n]"), " ")
    return ways.joinToString("\n") { way ->
        (listOf("way\t${plain(way.name)}") + way.costs.map { cost ->
            val petrol = cost.petrol?.let { listOf(it.km, it.kmPerLitre, it.litreCents) }.orEmpty()
            (listOf("cost", plain(cost.name), cost.cents, cost.times, cost.every.name) + petrol).joinToString("\t")
        }).joinToString("\n")
    }
}

fun waysFromText(text: String): List<Way> {
    val ways = mutableListOf<Way>()
    var id = 0
    text.split("\n").filter { it.isNotEmpty() }.forEach { line ->
        val part = line.split("\t")
        if (part[0] == "way") ways += Way(part[1])
        else ways[ways.lastIndex] = ways.last().let { way ->
            val petrol = if (part.size > 5) Petrol(part[5].toDouble(), part[6].toDouble(), part[7].toLong()) else null
            way.copy(costs = way.costs + Cost(part[1], part[2].toLong(), part[3].toInt(), Every.valueOf(part[4]), petrol, ++id))
        }
    }
    return ways
}
