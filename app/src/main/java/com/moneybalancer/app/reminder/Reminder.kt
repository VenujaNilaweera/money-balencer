package com.moneybalancer.app.reminder

import android.app.AlarmManager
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
import com.moneybalancer.app.logic.formatRupees
import com.moneybalancer.app.model.TxnType
import com.moneybalancer.app.model.minuteOfDay
import com.moneybalancer.app.model.timeAt
import com.moneybalancer.app.settings.AppSettings
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.launch

private const val CHANNEL = "daily"
private const val REMIND = "com.moneybalancer.app.REMIND"

/** Sets the next daily reminder, or clears it when reminders are off. Safe to call at any time. */
fun scheduleReminder(context: Context, settings: AppSettings) {
    val alarms = context.getSystemService(AlarmManager::class.java)
    val alarm = PendingIntent.getBroadcast(
        context, 0, Intent(context, ReminderReceiver::class.java).setAction(REMIND),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    if (!settings.reminderOn) return alarms.cancel(alarm)
    val at = nextReminder(LocalDateTime.now(), settings.reminderAt)
        .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    // Not exact: the phone may group it with other work and be some minutes late, which saves battery.
    alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarm)
}

internal fun nextReminder(now: LocalDateTime, minuteOfDay: Int): LocalDateTime {
    val today = now.toLocalDate().atTime(timeAt(minuteOfDay))
    return if (today > now) today else today.plusDays(1)
}

/** Shows the reminder and sets the next one. Also runs after a restart, which clears alarms. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as MoneyApp
        scheduleReminder(app, app.settings)
        if (intent.action != REMIND || !app.settings.reminderOn) return
        val pending = goAsync()
        app.writeScope.launch {
            try {
                val spent = app.dao.on(LocalDate.now())
                    .filter { it.category.type == TxnType.EXPENSE }.sumOf { it.amountCents }
                show(app, spent)
            } finally {
                pending.finish()
            }
        }
    }

    private fun show(context: Context, spentCents: Long) {
        val notifications = NotificationManagerCompat.from(context)
        if (!notifications.areNotificationsEnabled()) return
        notifications.createNotificationChannel(
            NotificationChannel(CHANNEL, "Daily reminder", NotificationManager.IMPORTANCE_DEFAULT),
        )
        val open = PendingIntent.getActivity(
            context, 1,
            Intent(context, MainActivity::class.java).setAction(MainActivity.ADD_ENTRY)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val (title, text) = reminderText(spentCents)
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_balance)
            .setColor(context.getColor(R.color.launcher_background))
            .setContentTitle(title)
            .setContentText(text)
            // The amount stays hidden on the lock screen when the phone hides private content.
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            notifications.notify(1, notification)
        } catch (_: SecurityException) {
            // The permission was taken away in between; there is nothing to show then.
        }
    }
}

internal fun reminderText(spentCents: Long): Pair<String, String> =
    if (spentCents == 0L) "What did you spend today?" to "Nothing is noted yet. Tap to add it."
    else "Anything missing from today?" to "${formatRupees(spentCents)} noted so far. Tap to add more."
