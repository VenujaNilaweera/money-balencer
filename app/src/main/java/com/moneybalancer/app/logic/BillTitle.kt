package com.moneybalancer.app.logic

import com.moneybalancer.app.model.Category
import java.time.LocalTime

/** What a bill was for, when its words say so plainly. The order matters: the first match counts. */
private enum class Kind(val category: Category, words: String) {
    TOLL(Category.TRANSPORT, "expressw[ao]y|exway|\\btoll\\b|average speed|kmph"),
    FUEL(Category.TRANSPORT, "fill?ing station|petrol|diesel|ceypetco|lanka ioc|sinopec|\\blit(er|re)s\\b"),
    PARKING(Category.TRANSPORT, "\\bparking\\b"),
    MEDICINE(Category.HEALTH, "pharmacy|chemist|\\btablets?\\b|\\bcapsules?\\b"),
    GROCERIES(Category.GROCERIES, "keells|cargills|food city|arpico|glomark|\\bspar\\b|super\\s?market|\\bsuper\\b(?!\\s+(diesel|petrol))|grocer"),
    MEAL(
        Category.FOOD,
        "restaurant|\\bhotel\\b|\\bcafe\\b|baker[ys]|kitchen|pizza|burger|\\bkfc\\b|mcdonald|juice bar|dine in|take ?away|" +
            "hoppers?|kottu|\\bnasi\\b|\\bcurry\\b|fried rice|biriyani|buriyani|noodles|\\bparata\\b|\\broti\\b|\\brolls?\\b|submarine|" +
            "\\btea\\b|coffee|\\bdosa[ie]?\\b|\\bvadai?\\b|pittu|\\blunch\\b|breakfast|dinner",
    );

    val pattern = Regex(words, RegexOption.IGNORE_CASE)
}

private val MAIN_DISH = Regex("\\brice\\b|curry|kottu|nasi|biriyani|buriyani|noodles", RegexOption.IGNORE_CASE)
private val DIESEL = Regex("diesel", RegexOption.IGNORE_CASE)
private val PETROL = Regex("petrol|octane|\\blp ?9[25]\\b", RegexOption.IGNORE_CASE)

/** The shop's name says more than any item on the bill: a supermarket also sells rice. */
private fun kindOf(bill: Receipt): Kind? =
    bill.shop?.let { shop -> Kind.entries.find { it.pattern.containsMatchIn(shop) } }
        ?: Kind.entries.find { it.pattern.containsMatchIn(bill.allText) }

/** The category that the bill's own words give away, or null when they don't. */
fun plainCategory(bill: Receipt): Category? = kindOf(bill)?.category

/** Sums a bill up in one line: "Breakfast at Lagoon View Family Restaurant", "Diesel at Lanka Filling Station". */
fun Receipt.named(category: Category?): Receipt {
    // A bill the sorter took for food is a meal too, even without a word this file knows.
    val kind = kindOf(this).takeIf { category == null || it?.category == category }
        ?: Kind.MEAL.takeIf { category == Category.FOOD }
    fun at(what: String, joiner: String = "at") = if (shop == null) what else "$what $joiner $shop"
    return copy(
        category = category,
        title = when (kind) {
            Kind.TOLL -> "Expressway toll"
            Kind.FUEL -> at(fuelIn(allText))
            Kind.PARKING -> at("Parking")
            Kind.MEDICINE -> at("Medicine", "from")
            Kind.GROCERIES -> at("Groceries", "from")
            Kind.MEAL -> at(mealAt(time, MAIN_DISH.containsMatchIn(allText)))
            null -> shop.orEmpty()
        },
    )
}

/** Whether [note] is still the bill's own name, at whatever time the meal is now said to be. */
fun Receipt.isTitle(note: String) = note == title || MEALS.any { note == copy(time = it).named(category).title }

private val MEALS = listOf(null, 4, 11, 17, 20).map { hour -> hour?.let { LocalTime.of(it, 0) } }

/** Petrol sheds hand out one form that lists every fuel, which says nothing about which one was bought. */
private fun fuelIn(text: String): String {
    val isDiesel = DIESEL.containsMatchIn(text)
    val isPetrol = PETROL.containsMatchIn(text)
    return if (isDiesel == isPetrol) "Fuel" else if (isDiesel) "Diesel" else "Petrol"
}

internal fun mealAt(time: LocalTime?, isMainDish: Boolean): String {
    val hour = time?.hour ?: return "Meal"
    return when (hour) {
        in 4..10 -> "Breakfast"
        in 11..14 -> "Lunch"
        in 15..17 -> if (isMainDish && hour < 17) "Lunch" else "Tea"
        else -> "Dinner"
    }
}
