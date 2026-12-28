package com.moneybalancer.app

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.View.MeasureSpec.EXACTLY
import android.view.View.MeasureSpec.makeMeasureSpec
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.graphics.createBitmap
import androidx.test.core.app.ApplicationProvider
import com.moneybalancer.app.logic.FIRST_BUTTONS
import com.moneybalancer.app.logic.QuickAdd
import com.moneybalancer.app.logic.QuickButton
import com.moneybalancer.app.model.Category
import com.moneybalancer.app.model.Txn
import com.moneybalancer.app.widget.MoneyWidget
import com.moneybalancer.app.widget.WidgetState
import com.moneybalancer.app.widget.widgetViews
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w393dp-h873dp-440dpi")
class WidgetTest {
    private val app = ApplicationProvider.getApplicationContext<MoneyApp>()
    private val state = WidgetState(
        "December", 18_430_00,
        listOf(
            QuickAdd(FIRST_BUTTONS[0], "Bus to office", 50_00), QuickAdd(FIRST_BUTTONS[1], "Petrol", 1_500_00),
            QuickAdd(QuickButton("KFC", Category.FOOD), "KFC", null), QuickAdd(QuickButton("Koko", Category.SHOPPING), "Koko", 990_00),
        ),
    )
    private val bus = Txn(7, 50_00, Category.TRANSPORT, "Bus to office", LocalDate.now(), LocalTime.of(7, 40))

    private fun view(state: WidgetState, width: Int, height: Int): View {
        val density = app.resources.displayMetrics.density
        val w = (width * density).roundToInt()
        val h = (height * density).roundToInt()
        return widgetViews(app, state, width, height).apply(app, FrameLayout(app)).apply {
            measure(makeMeasureSpec(w, EXACTLY), makeMeasureSpec(h, EXACTLY))
            layout(0, 0, w, h)
        }
    }

    private fun shoot(name: String, state: WidgetState, width: Int, height: Int) {
        val view = view(state, width, height)
        val bitmap = createBitmap(view.width, view.height).also { view.draw(Canvas(it)) }
        File("build/screens").mkdirs()
        File("build/screens/widget-$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        // Nothing may stick out at the bottom.
        val tiles = view.findViewById<View>(R.id.tiles)
        assertTrue("$name: ${tiles.bottom} of ${view.height}", tiles.bottom <= view.height)
        val top = view.findViewById<View>(R.id.top)
        val add = view.findViewById<View>(R.id.add)
        assertTrue("$name: + needs ${add.height} of ${top.height}", height < 120 || add.visibility != View.VISIBLE || add.top >= 0 && add.bottom <= top.height && add.height == add.width)
    }

    private fun allSizes(prefix: String) {
        shoot("$prefix-full", state, 360, 170)
        shoot("$prefix-tight", state, 340, 120)
        shoot("$prefix-low", state, 340, 74)
        shoot("$prefix-narrow", state, 200, 160)
        shoot("$prefix-tall", state, 400, 260)
        shoot("$prefix-added", state.copy(added = bus), 360, 170)
        shoot("$prefix-low-added", state.copy(added = bus), 340, 74)
        shoot("$prefix-private", state.copy(isPrivate = true), 360, 170)
    }

    @Test fun light() = allSizes("light")
    @Test @Config(qualifiers = "+night") fun dark() = allSizes("dark")
    @Test @Config(fontScale = 1.5f) fun largeText() = shoot("large", state, 360, 170)

    @Test fun noAmountsWhileTheAppIsLocked() {
        val texts = mutableListOf<String>()
        fun read(view: View) {
            if (view is TextView && view.visibility == View.VISIBLE) texts += "${view.text}"
            view.contentDescription?.let { texts += "$it" }
            if (view is android.view.ViewGroup) for (i in 0 until view.childCount) read(view.getChildAt(i))
        }
        read(view(state.copy(isPrivate = true, added = bus), 360, 170))
        assertTrue("$texts", texts.none { "Rs" in it })
    }

    @Test fun oneTapAddsAndUndoTakesItBack() = runBlocking {
        val manager = AppWidgetManager.getInstance(app as Context)
        shadowOf(manager).addInstalledProvider(AppWidgetProviderInfo().apply { provider = ComponentName(app, MoneyWidget::class.java) })
        shadowOf(manager).createWidget(MoneyWidget::class.java, R.layout.widget)
        app.widgets.add("Petrol") // no amount yet: nothing to add
        assertEquals(0, app.dao.txns().first().size)
        app.dao.save(Txn(0, 1_500_00, Category.TRANSPORT, "Petrol", LocalDate.now().minusDays(9), null))
        app.widgets.add("Petrol")
        val added = app.dao.txns().first().single { it.date == LocalDate.now() }
        assertEquals(1_500_00L, added.amountCents)
        assertEquals("Petrol", added.note)
        app.widgets.undo(added.id)
        assertEquals(1, app.dao.txns().first().size)
    }
}
