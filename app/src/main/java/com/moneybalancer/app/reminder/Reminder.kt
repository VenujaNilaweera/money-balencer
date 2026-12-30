package com.moneybalancer.app.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.moneybalancer.app.MoneyApp
import com.moneybalancer.app.logic.usualKey
import com.moneybalancer.app.logic.usualToday
import com.moneybalancer.app.model.MessageState
import com.moneybalancer.app.model.TxnType
import com.moneybalancer.app.model.timeAt
import com.moneybalancer.app.settings.AppSettings
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private const val REMIND = "com.moneybalancer.app.REMIND"
private const val MORNING = "com.moneybalancer.app.MORNING"
private const val MORNING_AT = 8 * 60

/** Sets the next evening reminder, or clears it when reminders are off. Safe to call at any time. */
fun scheduleReminder(context: Context, settings: AppSettings) =
    schedule(context, REMIND, settings.reminderAt.takeIf { settings.reminderOn })

/** The morning's work, such as booking routines, goes on whether reminders are on or not. */
fun scheduleMorning(context: Context) = schedule(context, MORNING, MORNING_AT)

/** A null time clears the alarm. */
private fun schedule(context: Context, action: String, minuteOfDay: Int?) {
    val alarms = context.getSystemService(AlarmManager::class.java)
    val alarm = PendingIntent.getBroadcast(
        context, 0, Intent(context, ReminderReceiver::class.java).setAction(action),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    if (minuteOfDay == null) return alarms.cancel(alarm)
    val at = nextReminder(LocalDateTime.now(), minuteOfDay).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    // Not exact: the phone may group it with other work and be some minutes late, which saves battery.
    alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarm)
}

internal fun nextReminder(now: LocalDateTime, minuteOfDay: Int): LocalDateTime {
    val today = now.toLocalDate().atTime(timeAt(minuteOfDay))
    return if (today > now) today else today.plusDays(1)
}

/** Does what the alarm was for and sets the next one. Also runs after a restart, which clears alarms. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as MoneyApp
        scheduleReminder(app, app.settings)
        scheduleMorning(app)
        val pending = goAsync()
        app.writeScope.launch {
            try {
                when (intent.action) {
                    REMIND -> if (app.settings.reminderOn) remind(app)
                    MORNING -> app.bookkeeper.everyMorning()
                }
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun remind(app: MoneyApp) {
        app.bookkeeper.readInbox() // a payment the bank told about isn't missing
        val now = LocalDateTime.now()
        val txns = app.dao.txns().first()
        val spent = txns.filter { it.date == now.toLocalDate() && it.category.type == TxnType.EXPENSE }.sumOf { it.amountCents }
        val waiting = app.dao.bankMessages().first().filter { it.state == MessageState.NEW }
        Notices(app).daily(spent, usualToday(now, txns, waiting).filter { it.usualKey !in app.settings.usualRefused })
    }
}
