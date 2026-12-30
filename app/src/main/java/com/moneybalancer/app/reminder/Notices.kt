package com.moneybalancer.app.reminder

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.text.format.Formatter
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.moneybalancer.app.MainActivity
import com.moneybalancer.app.MoneyApp
import com.moneybalancer.app.R
import com.moneybalancer.app.bank.dialsBank
import com.moneybalancer.app.logic.Upcoming
import com.moneybalancer.app.logic.formatRupees
import com.moneybalancer.app.logic.usualKey
import com.moneybalancer.app.logic.usualToday
import com.moneybalancer.app.model.BankMessage
import com.moneybalancer.app.model.Guess
import com.moneybalancer.app.model.Txn
import com.moneybalancer.app.model.Warning
import com.moneybalancer.app.model.concern
import com.moneybalancer.app.model.title
import com.moneybalancer.app.update.Release
import com.moneybalancer.app.update.UpdateService
import com.moneybalancer.app.update.UpdateState
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeParseException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private enum class Channel(val label: String, val importance: Int = NotificationManager.IMPORTANCE_DEFAULT) {
    DAILY("Daily reminder"), BOOKED("Added by itself"), SOON("Payments coming up"), PAYMENT("Bank payments", NotificationManager.IMPORTANCE_HIGH),
    WARNING("Payments that may not be yours", NotificationManager.IMPORTANCE_HIGH),
    UPDATE("App update"), DOWNLOAD("Update download", NotificationManager.IMPORTANCE_LOW),
}

private const val UNDO = "UNDO"
private const val ADD_USUAL = "ADD_USUAL"
private const val NOT_TODAY = "NOT_TODAY"
private const val ADD_MESSAGE = "ADD_MESSAGE"
private const val IGNORE_MESSAGE = "IGNORE_MESSAGE"

/** Every notification the app shows. */
class Notices(private val context: Context) {
    private val phone = NotificationManagerCompat.from(context)

    /** [usual] is what is bought on most days but isn't noted today. */
    fun daily(spentCents: Long, usual: List<Txn>) {
        val (title, text) = reminderText(spentCents, usual)
        show(Channel.DAILY, "daily", title, text, if (usual.isEmpty()) MainActivity.ADD_ENTRY else MainActivity.USUAL) {
            if (usual.isEmpty()) return@show
            val keys = usual.joinToString("\n") { it.usualKey }
            addAction(0, if (usual.size == 1) "Add it" else "Add all", does(ADD_USUAL, "daily", keys))
            addAction(0, "Not today", does(NOT_TODAY, "daily", keys))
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

    /** Pops up over other apps. When the reason isn't known, a tap opens the form with the amount filled in. */
    fun ask(message: BankMessage, guess: Guess) {
        phone.deleteNotificationChannel("bank") // the one of older versions, which couldn't pop up
        val tag = paymentTag(message.key)
        message.concern?.let { concern ->
            // Opened without an action, the app asks about it by itself.
            return show(Channel.WARNING, tag, message.title, concern) {
                addAction(0, "It's mine", when {
                    message.warning == Warning.REFUSED -> does(IGNORE_MESSAGE, tag, message.key)
                    guess.isSure -> does(ADD_MESSAGE, tag, message.key)
                    else -> MainActivity.opening(context, MainActivity.PAYMENT, message.key)
                })
                addAction(0, "Call HNB", PendingIntent.getActivity(context, 3, dialsBank, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            }
        }
        val text = if (guess.isSure) "${guess.entry.note}. Add it to ${guess.entry.category.label}?"
        else listOf(message.place, "What was it for?").filter { it.isNotBlank() }.joinToString(". ")
        show(Channel.PAYMENT, tag, message.title, text, MainActivity.PAYMENT, message.key) {
            if (guess.isSure) addAction(0, "Add", does(ADD_MESSAGE, tag, message.key))
            addAction(0, if (guess.isSure) "Change" else "Say what for", MainActivity.opening(context, MainActivity.PAYMENT, message.key))
            addAction(0, "Leave it", does(IGNORE_MESSAGE, tag, message.key))
        }
    }

    fun clearPayment(key: String) = clear(paymentTag(key))

    private fun paymentTag(key: String) = "bank$key"

    fun clear(tag: String) = phone.cancel(tag, 1)

    /** Stays while an update comes in, without a sound. */
    fun downloading(state: UpdateState.Downloading): Notification {
        val size = { bytes: Long -> Formatter.formatShortFileSize(context, bytes) }
        return build(
            Channel.DOWNLOAD, "Downloading version ${state.release.version}",
            if (state.isWaiting) "Waiting for the internet. It goes on by itself." else if (state.percent == 100) "Getting it ready" else "${size(state.bytes)} of ${size(state.release.download.bytes)}",
            MainActivity.SHOW_UPDATE,
        ) {
            setProgress(100, state.percent, false)
            setSubText("${state.percent}%")
            setOngoing(true)
            setAutoCancel(false)
            setOnlyAlertOnce(true)
            setCategory(NotificationCompat.CATEGORY_PROGRESS)
            setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            addAction(0, "Stop", PendingIntent.getService(context, 1, UpdateService.stopping(context), PendingIntent.FLAG_IMMUTABLE))
        }
    }

    fun show(state: UpdateState.Downloading) = notify(null, UPDATE_ID, downloading(state))

    fun updateReady(release: Release) =
        show(Channel.UPDATE, "update", "Version ${release.version} is ready", "Tap to install it. Your entries stay.", MainActivity.INSTALL_UPDATE)

    fun updateFailed(state: UpdateState.Failed) = show(Channel.UPDATE, "update", "The update isn't finished", state.reason, MainActivity.SHOW_UPDATE) {
        val release = state.release ?: return@show
        addAction(0, "Try again", PendingIntent.getForegroundService(
            context, 2, UpdateService.intent(context, release), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        ))
    }

    fun clearUpdate() = clear("update")

    private fun show(
        channel: Channel, tag: String, title: String, text: String, opens: String = Intent.ACTION_MAIN, about: String = "",
        more: NotificationCompat.Builder.() -> Unit = {},
    ) = notify(tag, 1, build(channel, title, text, opens, about, more))

    private fun build(
        channel: Channel, title: String, text: String, opens: String, about: String = "", more: NotificationCompat.Builder.() -> Unit,
    ): Notification {
        phone.createNotificationChannel(NotificationChannel(channel.name.lowercase(), channel.label, channel.importance))
        return NotificationCompat.Builder(context, channel.name.lowercase())
            .setSmallIcon(R.drawable.ic_mark)
            .setColor(context.getColor(R.color.launcher_background))
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            // Amounts stay hidden on the lock screen when the phone hides private content.
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setContentIntent(MainActivity.opening(context, opens, about))
            .setAutoCancel(true)
            .apply(more)
            .build()
    }

    private fun notify(tag: String?, id: Int, notification: Notification) {
        if (!phone.areNotificationsEnabled()) return
        try {
            phone.notify(tag, id, notification)
        } catch (_: SecurityException) {
            // The permission was taken away in between; there is nothing to show then.
        }
    }

    private fun does(action: String, tag: String, about: String = ""): PendingIntent = PendingIntent.getBroadcast(
        context, (action + tag).hashCode(),
        Intent(context, NoticeReceiver::class.java).setAction(action).putExtra("tag", tag).putExtra("about", about),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        /** The progress notification belongs to the download service. */
        const val UPDATE_ID = 2
    }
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
                    ADD_USUAL -> usualAsked(app, about).forEach { app.dao.save(it) }
                    NOT_TODAY -> app.settings.refuseUsual(usualAsked(app, about))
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

/** What the notification listed and still isn't noted. A tap may come after midnight, so the day it was asked on counts. */
private suspend fun usualAsked(app: MoneyApp, keys: String): List<Txn> {
    val asked = keys.lines().toSet()
    val day = try { LocalDate.parse(keys.substringBefore(' ')) } catch (_: DateTimeParseException) { return emptyList() }
    return usualToday(day.atTime(LocalTime.MAX), app.dao.txns().first()).filter { it.usualKey in asked }
}

internal fun reminderText(spentCents: Long, usual: List<Txn> = emptyList()): Pair<String, String> = when {
    usual.isNotEmpty() -> "Same as usual today?" to
        "${usual.joinToString(", ") { it.note.ifBlank { it.category.label } }}. ${formatRupees(usual.sumOf { it.amountCents })}${if (usual.size > 1) " together" else ""}."
    spentCents == 0L -> "What did you spend today?" to "Nothing is noted yet. Tap to add it."
    else -> "Anything missing from today?" to "${formatRupees(spentCents)} noted so far. Tap to add more."
}
