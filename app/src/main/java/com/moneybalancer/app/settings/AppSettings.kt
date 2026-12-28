package com.moneybalancer.app.settings

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import com.moneybalancer.app.model.minuteOfDay

enum class ThemeChoice(val label: String) { PHONE("Same as phone"), LIGHT("Light"), DARK("Dark") }

/** The user's choices. Screens redraw by themselves when one changes. */
class AppSettings(context: Context) {
    private val saved = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var theme by mutableStateOf(ThemeChoice.valueOf(saved.getString("theme", null) ?: ThemeChoice.PHONE.name))
        private set
    var lockOn by mutableStateOf(saved.getBoolean("lock", false))
        private set
    var reminderOn by mutableStateOf(saved.getBoolean("reminder", true))
        private set
    /** Minutes after midnight. */
    var reminderAt by mutableStateOf(saved.getInt("reminderAt", 20 * 60))
        private set
    /** The card on Home that offers the reminder and the lock was closed. */
    var setupDone by mutableStateOf(saved.getBoolean("setupDone", false))
        private set

    fun chooseTheme(value: ThemeChoice) { theme = value; saved.edit { putString("theme", value.name) } }
    fun turnLock(on: Boolean) { lockOn = on; saved.edit { putBoolean("lock", on) } }
    fun turnReminder(on: Boolean) { reminderOn = on; saved.edit { putBoolean("reminder", on) } }
    fun remindAt(minuteOfDay: Int) { reminderAt = minuteOfDay; saved.edit { putInt("reminderAt", minuteOfDay) } }
    fun finishSetup() { setupDone = true; saved.edit { putBoolean("setupDone", true) } }
}
