package com.moneybalancer.app

import android.app.Application
import android.util.Log
import com.moneybalancer.app.bank.MessageWatch
import com.moneybalancer.app.data.AppDatabase
import com.moneybalancer.app.lock.AppLock
import com.moneybalancer.app.reminder.scheduleMorning
import com.moneybalancer.app.reminder.scheduleReminder
import com.moneybalancer.app.settings.AppSettings
import com.moneybalancer.app.sorter.CategorySorter
import com.moneybalancer.app.sorter.MeaningModel
import com.moneybalancer.app.update.Updater
import com.moneybalancer.app.widget.Widgets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Holds what lives as long as the app does. */
class MoneyApp : Application() {
    val dao by lazy { AppDatabase.open(this).dao() }
    val settings by lazy { AppSettings(this) }
    val lock by lazy { AppLock(settings) }
    val sorter = CategorySorter {
        try {
            MeaningModel.load(this)
        } catch (e: Exception) {
            Log.e("MoneyApp", "The sorting model didn't load; categories are ranked by use only", e)
            null
        }
    }

    val bookkeeper by lazy { Bookkeeper(this) }
    val updater by lazy { Updater(this) }
    val widgets by lazy { Widgets(this) }

    /** Outlives the screens, so a save still finishes if the app is closed right after it. */
    val writeScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** While it is, the app asks on its own pages instead of with a notification. */
    var isOnScreen = false

    override fun onCreate() {
        super.onCreate()
        scheduleReminder(this, settings)
        scheduleMorning(this)
        MessageWatch.update(this)
        widgets.watch()
    }
}
