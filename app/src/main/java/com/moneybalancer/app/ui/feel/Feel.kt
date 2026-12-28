package com.moneybalancer.app.ui.feel

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.VibrationEffect.Composition.PRIMITIVE_CLICK
import android.os.VibrationEffect.Composition.PRIMITIVE_LOW_TICK
import android.os.VibrationEffect.Composition.PRIMITIVE_THUD
import android.os.VibrationEffect.Composition.PRIMITIVE_TICK
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import androidx.compose.runtime.staticCompositionLocalOf
import com.moneybalancer.app.settings.AppSettings
import com.moneybalancer.app.settings.FeelChoice

/** What just happened under the finger. Each one feels different; scrolling and typing stay quiet. */
enum class Touch(
    /** For phones that can play fine-grained effects: which one, how strong, and the pause before it. */
    internal val fine: List<Triple<Int, Float, Int>>,
    /** For simpler phones: pause, buzz, pause, buzz… in milliseconds. */
    internal val simple: LongArray,
    internal val strength: Int,
    /** Skipped when the user chose the light setting. */
    internal val isExtra: Boolean = false,
) {
    /** A button or a row. */
    TAP(listOf(Triple(PRIMITIVE_TICK, 0.5f, 0)), longArrayOf(0, 8), 60, isExtra = true),
    /** Chosen or ticked. */
    PICK(listOf(Triple(PRIMITIVE_CLICK, 0.7f, 0)), longArrayOf(0, 14), 130),
    /** Unticked: the same, but softer. */
    UNPICK(listOf(Triple(PRIMITIVE_CLICK, 0.35f, 0)), longArrayOf(0, 9), 70),
    /** One step of plus or minus. */
    STEP(listOf(Triple(PRIMITIVE_LOW_TICK, 0.6f, 0)), longArrayOf(0, 6), 50),
    /** A page pulled far enough to close when let go. */
    THRESHOLD(listOf(Triple(PRIMITIVE_THUD, 0.4f, 0)), longArrayOf(0, 18), 90),
    /** Saved: two quick taps, the second firmer. */
    SAVED(listOf(Triple(PRIMITIVE_TICK, 0.6f, 0), Triple(PRIMITIVE_CLICK, 0.9f, 70)), longArrayOf(0, 10, 60, 18), 150),
    /** A bill has been read: soft, then firm. */
    READ(listOf(Triple(PRIMITIVE_LOW_TICK, 0.5f, 0), Triple(PRIMITIVE_TICK, 0.7f, 60), Triple(PRIMITIVE_CLICK, 1f, 80)), longArrayOf(0, 7, 60, 11, 70, 20), 150),
    /** Something is missing or wrong: two dull ones. */
    ERROR(listOf(Triple(PRIMITIVE_THUD, 0.6f, 0), Triple(PRIMITIVE_THUD, 0.6f, 110)), longArrayOf(0, 28, 90, 28), 140),
    /** Deleted: one heavy one. */
    DELETE(listOf(Triple(PRIMITIVE_THUD, 1f, 0)), longArrayOf(0, 40), 220),
    /** Close to a limit or over it: a slow double pulse. */
    LIMIT(listOf(Triple(PRIMITIVE_THUD, 0.8f, 0), Triple(PRIMITIVE_THUD, 1f, 260)), longArrayOf(0, 35, 220, 45), 190),
}

class Feel(private val context: Context, private val settings: AppSettings) {
    private val vibrator: Vibrator? =
        if (Build.VERSION.SDK_INT >= 31) context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        else context.getSystemService(Vibrator::class.java)

    operator fun invoke(touch: Touch) {
        val vibrator = vibrator?.takeIf { it.hasVibrator() } ?: return
        if (settings.feel == FeelChoice.OFF || touch.isExtra && settings.feel == FeelChoice.LIGHT) return
        // The phone's own switch for touch feedback counts for this app too.
        if (Settings.System.getInt(context.contentResolver, Settings.System.HAPTIC_FEEDBACK_ENABLED, 1) == 0) return
        val scale = if (settings.feel == FeelChoice.LIGHT) 0.55f else 1f
        vibrator.vibrate(effect(vibrator, touch, scale))
    }

    private fun effect(vibrator: Vibrator, touch: Touch, scale: Float): VibrationEffect {
        val kinds = touch.fine.map { it.first }.distinct().toIntArray()
        if (Build.VERSION.SDK_INT >= 31 && vibrator.areAllPrimitivesSupported(*kinds)) {
            return VibrationEffect.startComposition().apply {
                touch.fine.forEach { (kind, strength, pause) -> addPrimitive(kind, strength * scale, pause) }
            }.compose()
        }
        if (vibrator.hasAmplitudeControl()) {
            val strength = (touch.strength * scale).toInt().coerceIn(1, 255)
            return VibrationEffect.createWaveform(touch.simple, IntArray(touch.simple.size) { if (it % 2 == 1) strength else 0 }, -1)
        }
        // Without control over strength, a shorter buzz is the only way to feel lighter.
        val shorter = LongArray(touch.simple.size) { i -> if (i % 2 == 1) maxOf(5L, (touch.simple[i] * scale).toLong()) else touch.simple[i] }
        return VibrationEffect.createWaveform(shorter, -1)
    }
}

val LocalFeel = staticCompositionLocalOf<(Touch) -> Unit> { {} }
