package com.moneybalancer.app.reminder

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.moneybalancer.app.MainActivity
import com.moneybalancer.app.MoneyApp
import com.moneybalancer.app.R
import com.moneybalancer.app.logic.Upcoming
import com.moneybalancer.app.logic.formatRupees
import com.moneybalancer.app.logic.missingTrips
import com.moneybalancer.app.model.BankMessage
import com.moneybalancer.app.model.Txn
import java.time.LocalDateTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private enum class Channel(val label: String) {
    DAILY("Daily reminder"), BOOKED("Added by itself"), SOON("Payments coming up"), BANK("Bank messages"),
}

private const val UNDO = "UNDO"
private const val ADD_TRIPS = "ADD_TRIPS"
private const val ADD_MESSAGE = "ADD_MESSAGE"
private const val IGNORE_MESSAGE = "IGNORE_MESSAGE"

/** Every notification the app shows. */
class Notices(private val context: Context) {
    private val phone = NotificationManagerCompat.from(context)

    fun daily(spentCents: Long, missing: List<Txn>) {
        val (title, text) = reminderText(spentCents, missing)
        show(Channel.DAILY, "daily", title, text, opensEntry = true) {
            if (missing.isNotEmpty()) addAction(0, if (missing.size == 1) "Add it" else "Add both", does(ADD_TRIPS, "daily"))
        }
    }

    /** Something was booked without a tap. It can be taken back from here. */
    fun added(txn: Txn) {
        val tag = "txn${txn.id}"
        show(Channel.BOOKED, tag, "${txn.note.ifBlank { txn.category.label }} added", "${formatRupees(txn.amountCents)} in ${txn.category.label}") {
            addAction(0, "Undo", does(UNDO, tag, "${txn.id}"))
        }
    }

    fun comingUp(payments: List<Upcoming>) {
        if (payments.isEmpty()) return
        val names = payments.joinToString(", ") { it.name }
        val total = formatRupees(payments.sumOf { it.amountCents })
        show(Channel.SOON, "soon", "$names tomorrow", "$total will be added by itself. Tap to change it.")
    }

    fun ask(message: BankMessage, entry: Txn) {
        val tag = "bank${message.key}"
        val amount = formatRupees(message.amountCents)
        val title = if (message.isMoneyIn) "$amount came in" else "You paid $amount"
        show(Channel.BANK, tag, title, "${entry.note.ifBlank { "No name given" }}. Add it to ${entry.category.label}?") {
            addAction(0, "Add", does(ADD_MESSAGE, tag, message.key))
            addAction(0, "Ignore", does(IGNORE_MESSAGE, tag, message.key))
        }
    }

    fun clear(tag: String) = phone.cancel(tag, 1)

    private fun show(
        channel: Channel, tag: String, title: String, text: String, opensEntry: Boolean = false,
        more: NotificationCompat.Builder.() -> Unit = {},
    ) {
        if (!phone.areNotificationsEnabled()) return
        phone.createNotificationChannel(NotificationChannel(channel.name.lowercase(), channel.label, NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(
            context, if (opensEntry) 1 else 0,
            Intent(context, MainActivity::class.java).setAction(if (opensEntry) MainActivity.ADD_ENTRY else Intent.ACTION_MAIN)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, channel.name.lowercase())
            .setSmallIcon(R.drawable.ic_balance)
            .setColor(context.getColor(R.color.launcher_background))
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            // Amounts stay hidden on the lock screen when the phone hides private content.
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setContentIntent(open)
            .setAutoCancel(true)
            .apply(more)
            .build()
        try {
            phone.notify(tag, 1, notification)
        } catch (_: SecurityException) {
            // The permission was taken away in between; there is nothing to show then.
        }
    }

    private fun does(action: String, tag: String, about: String = ""): PendingIntent = PendingIntent.getBroadcast(
        context, (action + tag).hashCode(),
        Intent(context, NoticeReceiver::class.java).setAction(action).putExtra("tag", tag).putExtra("about", about),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}

/** A button on a notification was tapped. */
class NoticeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as MoneyApp
        val about = intent.getStringExtra("about").orEmpty()
        val pending = goAsync()
        app.writeScope.launch {
            try {
                when (intent.action) {
                    UNDO -> about.toLongOrNull()?.let { app.dao.deleteTxn(it) }
                    ADD_TRIPS -> missingTrips(LocalDateTime.now(), app.dao.txns().first()).forEach { app.dao.save(it) }
                    ADD_MESSAGE -> app.bookkeeper.addByKey(about)
                    IGNORE_MESSAGE -> app.bookkeeper.ignore(about)
                }
                Notices(app).clear(intent.getStringExtra("tag").orEmpty())
            } finally {
                pending.finish()
            }
        }
    }
}

internal fun reminderText(spentCents: Long, missing: List<Txn> = emptyList()): Pair<String, String> = when {
    missing.size == 2 -> "No bus today" to "Add both trips, ${formatRupees(missing.sumOf { it.amountCents })}?"
    missing.size == 1 -> "No “${missing[0].note}” today" to "Add it, ${formatRupees(missing[0].amountCents)}?"
    spentCents == 0L -> "What did you spend today?" to "Nothing is noted yet. Tap to add it."
    else -> "Anything missing from today?" to "${formatRupees(spentCents)} noted so far. Tap to add more."
}
