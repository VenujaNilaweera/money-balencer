package com.moneybalancer.app.bank

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import com.moneybalancer.app.model.Account
import com.moneybalancer.app.model.AccountUse
import com.moneybalancer.app.model.BankMessage
import com.moneybalancer.app.model.MessageState
import com.moneybalancer.app.model.Movement
import com.moneybalancer.app.model.Routine
import com.moneybalancer.app.model.Warning
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/** HNB's own number for lost cards and wrong payments, as it stands under its messages. */
private const val HNB_HOTLINE = "0112462462"

/** Opens the phone's dialer with the number filled in. Nothing is called without the user. */
val dialsBank: Intent get() = Intent(Intent.ACTION_DIAL, "tel:$HNB_HOTLINE".toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

fun callBank(context: Context) = try {
    context.startActivity(dialsBank)
} catch (_: ActivityNotFoundException) {
    // A tablet without a phone app; the number stands under every message from HNB.
}

/** Services that are paid again and again. One line is one service, under all the names it uses on a card. */
private val SERVICES = listOf(
    "open ?ai|chat ?gpt", "claude|anthropic", "gemini", "perplexity", "midjourney", "cursor", "copilot|github", "eleven ?labs", "runway", "character\\.ai",
    "grammarly", "quillbot", "deepl", "netflix", "spotify", "youtube", "prime video|amazon prime|amzn", "disney", "hbo|max\\.com", "crunchyroll", "audible",
    "canva", "adobe", "figma", "notion", "microsoft|msft|office ?365", "dropbox", "zoom", "linked ?in", "duolingo", "coursera", "udemy", "scribd",
    "apple|itunes|icloud", "google", "playstation|sony", "steam", "xbox", "nintendo", "tinder|bumble", "telegram", "discord", "patreon", "paypal",
    "nord ?vpn|express ?vpn|surfshark|\\bvpn\\b", "godaddy|namecheap|hostinger", "x corp|twitter", "facebk|facebook|meta ",
    "subscri\\w*|recurring|renewal|membership|premium|free trial",
).map { Regex("\\b(?:$it)", RegexOption.IGNORE_CASE) }

private fun serviceIn(name: String) = SERVICES.find { it.containsMatchIn(name) }

/** Whether two names mean the same shop or service: "Claude" and "Anthropic", or "Dialog Wi-Fi" and "Dialog Broadband". */
internal fun isSameName(a: String, b: String): Boolean {
    serviceIn(a)?.let { return it == serviceIn(b) }
    fun wordsOf(name: String) = name.lowercase().split(Regex("[^\\p{L}\\d]+")).filter { it.length >= 4 && !isVague(it) }.toSet()
    return a.isNotBlank() && (a.equals(b, ignoreCase = true) || wordsOf(a).any { it in wordsOf(b) })
}

/** Within a quarter, as a price in dollars moves with the rate. */
internal fun isAbout(a: Long, b: Long) = abs(a - b) <= maxOf(a, b) / 4

/**
 * Whether a payment may be one that the user forgot or never wanted. A place that was said yes to once,
 * or that is a routine, isn't questioned again. [before] is everything the bank told earlier.
 */
fun warningFor(message: BankMessage, before: List<BankMessage>, routines: List<Routine>, accounts: List<Account>): Warning? {
    if (message.movement == Movement.REFUSED) return Warning.REFUSED
    if (!message.isPayment || message.isMoneyIn) return null
    val same = before.filter { it.isPayment && !it.isMoneyIn && it.place.isNotBlank() && it.place.equals(message.place, ignoreCase = true) }
    if (same.any { it.state == MessageState.ADDED } || routines.any { isSameName(it.name, message.place) }) return null
    val isOutOfSavings = accounts.any { it.digits == message.account && it.use == AccountUse.SAVINGS }
    return when {
        serviceIn(message.place) != null -> Warning.SUBSCRIPTION
        message.isAbroad -> Warning.ABROAD
        isOutOfSavings -> Warning.SAVINGS
        // Bought once a month and no more often. A shop that is visited every week isn't a subscription.
        !isVague(message.place) && same.maxByOrNull { it.date }?.let {
            ChronoUnit.DAYS.between(it.date, message.date) in 26..34 && isAbout(it.amountCents, message.amountCents)
        } == true -> Warning.REPEATS
        else -> null
    }
}
