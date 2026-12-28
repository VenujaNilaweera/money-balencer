package com.moneybalancer.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import com.moneybalancer.app.MoneyApp
import com.moneybalancer.app.logic.quickAdd
import com.moneybalancer.app.model.Txn
import com.moneybalancer.app.model.TxnType
import com.moneybalancer.app.ui.components.monthName
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private const val UNDO_MS = 7_000L

/** The home screen widget: what the month has cost, and the buttons that add more. */
class MoneyWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = work(context) { it.widgets.draw() }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) = work(context) { it.widgets.draw() }

    override fun onReceive(context: Context, intent: Intent) {
        val about = intent.getStringExtra("about").orEmpty()
        when (intent.action) {
            QUICK_ADD -> work(context) { it.widgets.add(about) }
            UNDO -> work(context) { app -> about.toLongOrNull()?.let { app.widgets.undo(it) } }
            else -> super.onReceive(context, intent)
        }
    }

    private fun work(context: Context, block: suspend CoroutineScope.(MoneyApp) -> Unit) {
        val app = context.applicationContext as MoneyApp
        val pending = goAsync()
        app.writeScope.launch {
            try {
                app.widgets.watch()
                block(app)
            } finally {
                pending?.finish()
            }
        }
    }

    companion object {
        internal const val QUICK_ADD = "com.moneybalancer.app.QUICK_ADD"
        internal const val UNDO = "com.moneybalancer.app.UNDO_QUICK_ADD"

        internal fun does(context: Context, action: String, about: String): PendingIntent = PendingIntent.getBroadcast(
            context, (action + about).hashCode(), Intent(context, MoneyWidget::class.java).setAction(action).putExtra("about", about),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}

/** Keeps every widget on the home screen up to date. */
class Widgets(private val app: MoneyApp) {
    private val manager by lazy { AppWidgetManager.getInstance(app) }
    private val me = ComponentName(app, MoneyWidget::class.java)
    private val ids get() = manager.getAppWidgetIds(me) ?: IntArray(0)
    private var watching: Job? = null
    private var added: Txn? = null
    private var forgetting: Job? = null

    val canAdd get() = manager.isRequestPinAppWidgetSupported

    /** Asks the home screen to place a widget. */
    fun offer() = manager.requestPinAppWidget(me, null, null)

    /** Draws again whenever the entries change. Does nothing while there is no widget. */
    fun watch() {
        if (watching != null || ids.isEmpty()) return
        watching = app.writeScope.launch { app.dao.txns().collect { draw(it) } }
    }

    suspend fun draw() {
        if (ids.isNotEmpty()) draw(app.dao.txns().first())
    }

    private fun draw(txns: List<Txn>) {
        val now = LocalDateTime.now()
        val month = YearMonth.from(now)
        val state = WidgetState(
            month = monthName(month),
            spentCents = txns.filter { it.category.type == TxnType.EXPENSE && YearMonth.from(it.date) == month }.sumOf { it.amountCents },
            offers = app.settings.quickButtons.map { quickAdd(it, now, txns) },
            added = added?.takeIf { last -> txns.any { it.id == last.id } },
            isPrivate = app.settings.lockOn,
        )
        ids.forEach { id ->
            val space = manager.getAppWidgetOptions(id)
            // The narrow width and the tall height are those of a phone held upright.
            val width = space.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).takeIf { it > 0 } ?: 320
            val height = space.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).takeIf { it > 0 } ?: 160
            manager.updateAppWidget(id, widgetViews(app, state, width, height))
        }
    }

    /** One tap on a quick button: the same as in the app. */
    suspend fun add(button: String) {
        val now = LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES)
        val quick = app.settings.quickButtons.find { it.name == button } ?: return draw()
        val offer = quickAdd(quick, now, app.dao.txns().first())
        val txn = Txn(0, offer.amountCents ?: return draw(), quick.category, offer.note, now.toLocalDate(), now.toLocalTime())
        added = txn.copy(id = app.dao.save(txn))
        draw()
        forgetting?.cancel()
        forgetting = app.writeScope.launch {
            delay(UNDO_MS)
            added = null
            draw()
        }
    }

    suspend fun undo(id: Long) {
        app.dao.deleteTxn(id)
        forgetting?.cancel()
        added = null
        draw()
    }
}
