package com.moneybalancer.app.widget

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.createBitmap
import com.moneybalancer.app.MainActivity
import com.moneybalancer.app.R
import com.moneybalancer.app.logic.QuickAdd
import com.moneybalancer.app.logic.formatRupees
import com.moneybalancer.app.model.Txn
import com.moneybalancer.app.ui.components.Look
import com.moneybalancer.app.ui.components.lookOf
import com.moneybalancer.app.ui.components.smallPicture
import kotlin.math.roundToInt

/** What the widget shows. */
internal data class WidgetState(
    val month: String,
    val spentCents: Long,
    val offers: List<QuickAdd>,
    /** Just added from the widget: shown for a moment, with Undo. */
    val added: Txn? = null,
    /** The app lock is on, so no amounts where anyone can see them. */
    val isPrivate: Boolean = false,
)

private const val TILE_WIDTH = 60
private const val LOW = 120 // dp; below this there is only room for the buttons
private const val TIGHT = 142 // dp; below this the symbols stand without names
private const val ROOMY = 148 // dp; from here the prices fit too

/** Draws the widget for a space of this many dp. */
internal fun widgetViews(context: Context, state: WidgetState, width: Int, height: Int) = RemoteViews(context.packageName, R.layout.widget).apply {
    val isLow = height < LOW
    val added = state.added
    setViewVisibility(R.id.top, if (isLow) View.GONE else View.VISIBLE)
    setTextViewText(R.id.label, if (added != null) "${added.note} added" else if (state.isPrivate) "Money Balancer" else "Spent in ${state.month}")
    setTextViewText(R.id.amount, if (state.isPrivate) "Tap to open" else formatRupees(added?.amountCents ?: state.spentCents))
    setOnClickPendingIntent(R.id.total, MainActivity.opening(context, Intent.ACTION_MAIN))
    setOnClickPendingIntent(R.id.add, MainActivity.opening(context, MainActivity.ADD_ENTRY))
    setViewVisibility(R.id.add, if (added == null) View.VISIBLE else View.GONE)
    setViewVisibility(R.id.undo, if (added == null) View.GONE else View.VISIBLE)
    if (added != null) setOnClickPendingIntent(R.id.undo, MoneyWidget.does(context, MoneyWidget.UNDO, "${added.id}"))

    val tiles = buildList {
        // Without the top row, Undo and Add need a place here.
        if (isLow && added != null) add(tile(context, "Undo", R.drawable.ic_undo, MoneyWidget.does(context, MoneyWidget.UNDO, "${added.id}")))
        else if (isLow) add(tile(context, "Add", R.drawable.ic_add, MainActivity.opening(context, MainActivity.ADD_ENTRY)))
        add(tile(context, "Scan", R.drawable.ic_photo_camera, MainActivity.opening(context, MainActivity.SCAN)))
        add(tile(context, "Say it", R.drawable.ic_mic, MainActivity.opening(context, MainActivity.SPEAK)))
        state.offers.forEach { offer ->
            val name = offer.button.name
            // Without an amount there is nothing to add yet, so the form opens instead.
            val tap = if (offer.amountCents == null) MainActivity.opening(context, MainActivity.FILL, name) else MoneyWidget.does(context, MoneyWidget.QUICK_ADD, name)
            val price = offer.amountCents?.takeIf { !state.isPrivate && height >= ROOMY }?.let(::formatRupees)
            add(tile(context, name, offer.button.category.icon, tap, price, lookOf(name)))
        }
    }
    removeAllViews(R.id.tiles)
    tiles.take(((width - 20) / TILE_WIDTH).coerceIn(3, 6)).forEach {
        if (height < TIGHT) it.setViewVisibility(R.id.name, View.GONE)
        addView(R.id.tiles, it)
    }
}

private fun tile(context: Context, name: String, icon: Int, tap: PendingIntent, price: String? = null, look: Look? = null) =
    RemoteViews(context.packageName, R.layout.widget_tile).apply {
        val logo = look?.takeIf { it !is Look.Symbol }?.let { logoOf(context, it) }
        if (logo != null) setImageViewBitmap(R.id.logo, logo)
        else setImageViewResource(R.id.symbol, (look as? Look.Symbol)?.picture ?: icon)
        setViewVisibility(R.id.logo, if (logo != null) View.VISIBLE else View.GONE)
        setViewVisibility(R.id.symbol, if (logo != null) View.GONE else View.VISIBLE)
        setTextViewText(R.id.name, name)
        setTextViewText(R.id.price, price.orEmpty())
        setViewVisibility(R.id.price, if (price == null) View.GONE else View.VISIBLE)
        setContentDescription(R.id.tile, if (price == null) name else "Add $name, $price")
        setOnClickPendingIntent(R.id.tile, tap)
    }

/** Logos keep their own colours in light and dark, so they can be sent as a finished picture. */
private fun logoOf(context: Context, look: Look): Bitmap {
    val size = (42 * context.resources.displayMetrics.density).roundToInt()
    val bitmap = createBitmap(size, size)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val middle = size / 2f
    fun circle(color: Int) { paint.color = color; canvas.drawCircle(middle, middle, middle, paint) }
    fun picture(id: Int, share: Float, ink: Int) = context.getDrawable(id)?.mutate()?.run {
        val edge = (size * (1 - share) / 2).roundToInt()
        setBounds(edge, edge, size - edge, size - edge)
        setTint(ink)
        draw(canvas)
    }
    when (look) {
        is Look.Logo -> { circle(look.paper.toArgb()); picture(look.picture, look.share, look.ink.toArgb()) }
        is Look.Picture -> {
            circle(android.graphics.Color.WHITE)
            val edge = size * 0.17f
            canvas.drawBitmap(smallPicture(context.resources, look.picture, (size * 0.66f).roundToInt()), edge, edge, null)
        }
        is Look.Letter -> {
            circle(look.paper.toArgb())
            paint.color = look.ink.toArgb()
            paint.textSize = size * 0.42f
            paint.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            paint.textAlign = Paint.Align.CENTER
            canvas.drawText(look.letter, middle, middle - (paint.ascent() + paint.descent()) / 2, paint)
        }
        is Look.Symbol -> Unit // drawn by the layout, in the colours of the theme
    }
    return bitmap
}
