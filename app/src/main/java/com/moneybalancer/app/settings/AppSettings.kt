package com.moneybalancer.app.settings

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import com.moneybalancer.app.logic.FIRST_BUTTONS
import com.moneybalancer.app.logic.Plan
import com.moneybalancer.app.logic.QuickButton
import com.moneybalancer.app.logic.usualKey
import com.moneybalancer.app.model.Category
import com.moneybalancer.app.model.Draft
import com.moneybalancer.app.model.Txn

enum class ThemeChoice(val label: String) { PHONE("Same as phone"), LIGHT("Light"), DARK("Dark") }

enum class FeelChoice(val label: String) { OFF("Off"), LIGHT("Light"), FULL("Full") }

/** The user's choices. Screens redraw by themselves when one changes. */
class AppSettings(context: Context) {
    private val saved = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var theme by mutableStateOf(oneOf(saved.getString("theme", null), ThemeChoice.PHONE)); private set
    var feel by mutableStateOf(oneOf(saved.getString("feel", null), FeelChoice.FULL)); private set
    var lockOn by mutableStateOf(saved.getBoolean("lock", false)); private set
    var reminderOn by mutableStateOf(saved.getBoolean("reminder", true)); private set
    /** Minutes after midnight. */
    var reminderAt by mutableStateOf(saved.getInt("reminderAt", 20 * 60)); private set
    /** The card on Home that offers the reminder and the lock was closed. */
    var setupDone by mutableStateOf(saved.getBoolean("setupDone", false)); private set
    var quickButtons by mutableStateOf(saved.getString("quick", null)?.let(::readButtons) ?: FIRST_BUTTONS); private set
    /** Names of repeats the user doesn't want as routines. */
    var notRoutines by mutableStateOf(saved.getStringSet("notRoutines", null).orEmpty().toSet()); private set
    var plan by mutableStateOf(Plan.read(saved.getString("plan", null).orEmpty())); private set
    /** The Analyzer's charts show the week or the month before beside each bar. */
    var compareWeeks by mutableStateOf(saved.getBoolean("compareWeeks", false)); private set
    var compareMonths by mutableStateOf(saved.getBoolean("compareMonths", false)); private set

    var messagesOn by mutableStateOf(saved.getBoolean("messages", false)); private set
    /** Adds what the bank reports without asking. */
    var messagesAddThemselves by mutableStateOf(saved.getBoolean("messagesAuto", false)); private set
    /** Messages up to this moment have been read. */
    var messagesReadUntil = saved.getLong("messagesUntil", 0)
        private set

    /** The older messages were looked through once, to find the accounts and what came and went. */
    var accountsFound = saved.getBoolean("accountsFound", false)
        private set

    /** An entry that was being typed when the app was left. */
    var draft by mutableStateOf(saved.getString("draft", null)?.let(Draft::read)); private set
    /** Usual expenses that the user said no to today. */
    var usualRefused by mutableStateOf(saved.getStringSet("usualRefused", null).orEmpty().toSet()); private set
    /** Usual expenses whose question was put away today. They stay on Home, but don't open by themselves again. */
    var usualSeen by mutableStateOf(saved.getStringSet("usualSeen", null).orEmpty().toSet()); private set
    /** The hint about Xiaomi's Autostart was followed or closed. */
    var autostartDone by mutableStateOf(saved.getBoolean("autostartDone", false)); private set

    /** The folder picked for backups, or null when there is none yet. */
    var backupFolder by mutableStateOf(saved.getString("backupFolder", null)); private set
    var lastBackup by mutableStateOf(saved.getLong("lastBackup", 0)); private set
    var backupFailed by mutableStateOf(saved.getBoolean("backupFailed", false)); private set

    init {
        // Gym used to be a quick button. It is paid once a month, so it is offered under Routines now.
        if (!saved.getBoolean("gymMoved", false)) {
            if (saved.contains("quick")) chooseButtons(quickButtons - QuickButton("Gym", Category.HEALTH))
            saved.edit { putBoolean("gymMoved", true) }
        }
    }

    fun chooseTheme(value: ThemeChoice) { theme = value; saved.edit { putString("theme", value.name) } }
    fun chooseFeel(value: FeelChoice) { feel = value; saved.edit { putString("feel", value.name) } }
    fun turnLock(on: Boolean) { lockOn = on; saved.edit { putBoolean("lock", on) } }
    fun turnReminder(on: Boolean) { reminderOn = on; saved.edit { putBoolean("reminder", on) } }
    fun remindAt(minuteOfDay: Int) { reminderAt = minuteOfDay; saved.edit { putInt("reminderAt", minuteOfDay) } }
    fun finishSetup() { setupDone = true; saved.edit { putBoolean("setupDone", true) } }
    fun chooseButtons(value: List<QuickButton>) { quickButtons = value; saved.edit { putString("quick", writeButtons(value)) } }
    fun notARoutine(name: String) {
        notRoutines = notRoutines + name.trim().lowercase()
        saved.edit { putStringSet("notRoutines", notRoutines) }
    }
    fun keepPlan(value: Plan) { plan = value; saved.edit { putString("plan", value.write()) } }
    fun compareWeeks(on: Boolean) { compareWeeks = on; saved.edit { putBoolean("compareWeeks", on) } }
    fun compareMonths(on: Boolean) { compareMonths = on; saved.edit { putBoolean("compareMonths", on) } }
    fun findAccounts(isDone: Boolean) { accountsFound = isDone; saved.edit { putBoolean("accountsFound", isDone) } }
    fun turnMessages(on: Boolean, from: Long) {
        messagesOn = on
        saved.edit { putBoolean("messages", on) }
        if (on) { messagesRead(from); findAccounts(isDone = false) }
    }
    fun addMessagesThemselves(on: Boolean) { messagesAddThemselves = on; saved.edit { putBoolean("messagesAuto", on) } }
    fun messagesRead(until: Long) { messagesReadUntil = until; saved.edit { putLong("messagesUntil", until) } }
    fun keepDraft(value: Draft?) { draft = value; saved.edit { putString("draft", value?.write()) } }
    fun refuseUsual(entries: List<Txn>) { usualRefused = todaysKeys(usualRefused, entries); saved.edit { putStringSet("usualRefused", usualRefused) } }
    fun usualSeen(entries: List<Txn>) { usualSeen = todaysKeys(usualSeen, entries); saved.edit { putStringSet("usualSeen", usualSeen) } }
    fun finishAutostart() { autostartDone = true; saved.edit { putBoolean("autostartDone", true) } }
    fun chooseBackupFolder(uri: String) { backupFolder = uri; saved.edit { putString("backupFolder", uri) } }
    fun backupDone(at: Long, worked: Boolean) {
        backupFailed = !worked
        if (worked) lastBackup = at
        saved.edit { putBoolean("backupFailed", !worked).putLong("lastBackup", lastBackup) }
    }

    /** What belongs in a backup. The lock, the folder and reading messages are set up per phone. */
    fun forBackup(): Map<String, String> = mapOf(
        "theme" to theme.name, "feel" to feel.name, "reminder" to "$reminderOn", "reminderAt" to "$reminderAt",
        "quick" to writeButtons(quickButtons), "notRoutines" to notRoutines.joinToString("\n"), "plan" to plan.write(),
        "compareWeeks" to "$compareWeeks", "compareMonths" to "$compareMonths",
    )

    fun restore(from: Map<String, String>) {
        from["theme"]?.let { chooseTheme(oneOf(it, theme)) }
        from["feel"]?.let { chooseFeel(oneOf(it, feel)) }
        from["reminder"]?.toBooleanStrictOrNull()?.let(::turnReminder)
        from["reminderAt"]?.toIntOrNull()?.takeIf { it in 0 until 24 * 60 }?.let(::remindAt)
        from["quick"]?.let { chooseButtons(readButtons(it)) }
        from["notRoutines"]?.lines()?.filter { it.isNotBlank() }?.forEach(::notARoutine)
        from["plan"]?.let { keepPlan(Plan.read(it)) }
        from["compareWeeks"]?.toBooleanStrictOrNull()?.let(::compareWeeks)
        from["compareMonths"]?.toBooleanStrictOrNull()?.let(::compareMonths)
    }
}

/** Adds [entries] and forgets those of earlier days, whose keys begin with another date. */
private fun todaysKeys(before: Set<String>, entries: List<Txn>): Set<String> {
    val day = entries.firstOrNull()?.date?.toString() ?: return before
    return before.filter { it.startsWith(day) }.toSet() + entries.map { it.usualKey }
}

private inline fun <reified T : Enum<T>> oneOf(name: String?, otherwise: T): T = enumValues<T>().find { it.name == name } ?: otherwise

private fun writeButtons(buttons: List<QuickButton>) = buttons.joinToString("\n") { "${it.category.name} ${it.name}" }
private fun readButtons(text: String) = text.lines().mapNotNull { line ->
    val category = Category.entries.find { it.name == line.substringBefore(' ') }
    category?.let { QuickButton(line.substringAfter(' '), it) }
}
