package com.moneybalancer.app.ui.feel

import android.content.Context
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.VibrationEffect.Composition.PRIMITIVE_CLICK
import android.os.VibrationEffect.Composition.PRIMITIVE_LOW_TICK
import android.os.VibrationEffect.Composition.PRIMITIVE_THUD
import android.os.VibrationEffect.Composition.PRIMITIVE_TICK
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.util.Log
import com.moneybalancer.app.settings.AppSettings
import com.moneybalancer.app.settings.FeelChoice
import java.util.concurrent.Executors

/** What just happened under the finger. Each one feels different; scrolling and typing stay quiet. */
enum class Touch(
    /** For phones that can play fine-grained effects: which one, how strong, and the pause before it. */
    internal val fine: List<Triple<Int, Float, Int>>,
    /**
     * For simpler phones: pause, buzz, pause, buzz… in milliseconds. Their motor is a small weight that
     * needs about 20 ms to get going, so anything shorter isn't felt at all.
     */
    internal val simple: LongArray,
    internal val strength: Int,
    /** Skipped when the user chose the light setting. */
    internal val isExtra: Boolean = false,
) {
    /** A button or a row. */
    TAP(listOf(Triple(PRIMITIVE_TICK, 0.8f, 0)), longArrayOf(0, 22), 200, isExtra = true),
    /** Chosen or ticked. */
    PICK(listOf(Triple(PRIMITIVE_CLICK, 0.9f, 0)), longArrayOf(0, 32), 255),
    /** Unticked: the same, but softer. */
    UNPICK(listOf(Triple(PRIMITIVE_CLICK, 0.5f, 0)), longArrayOf(0, 24), 180),
    /** One step of plus or minus. */
    STEP(listOf(Triple(PRIMITIVE_LOW_TICK, 0.9f, 0)), longArrayOf(0, 20), 190),
    /** A page pulled far enough to close when let go. */
    THRESHOLD(listOf(Triple(PRIMITIVE_THUD, 0.6f, 0)), longArrayOf(0, 38), 230),
    /** Saved: two quick taps, the second firmer. */
    SAVED(listOf(Triple(PRIMITIVE_TICK, 0.8f, 0), Triple(PRIMITIVE_CLICK, 1f, 70)), longArrayOf(0, 24, 80, 42), 255),
    /** A bill has been read: soft, then firm. */
    READ(
        listOf(Triple(PRIMITIVE_LOW_TICK, 0.7f, 0), Triple(PRIMITIVE_TICK, 0.8f, 60), Triple(PRIMITIVE_CLICK, 1f, 80)),
        longArrayOf(0, 20, 80, 28, 80, 48), 255,
    ),
    /** Something is missing or wrong: two dull ones. */
    ERROR(listOf(Triple(PRIMITIVE_THUD, 0.8f, 0), Triple(PRIMITIVE_THUD, 0.8f, 110)), longArrayOf(0, 55, 90, 55), 255),
    /** Deleted: one heavy one. */
    DELETE(listOf(Triple(PRIMITIVE_THUD, 1f, 0)), longArrayOf(0, 85), 255),
    /** Close to a limit or over it: a slow double pulse. */
    LIMIT(listOf(Triple(PRIMITIVE_THUD, 0.9f, 0), Triple(PRIMITIVE_THUD, 1f, 260)), longArrayOf(0, 65, 200, 95), 255),
}

class Feel(private val context: Context, private val settings: AppSettings) {
    private val vibrator: Vibrator? =
        if (Build.VERSION.SDK_INT >= 31) context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        else context.getSystemService(Vibrator::class.java)

    /** Asking the motor takes a few milliseconds, which would make an animation that starts now stumble. */
    private val aside = Executors.newSingleThreadExecutor()

    operator fun invoke(touch: Touch) {
        val choice = settings.feel
        if (choice == FeelChoice.OFF || touch.isExtra && choice == FeelChoice.LIGHT) return
        aside.execute {
            try {
                play(touch, isLight = choice == FeelChoice.LIGHT)
            } catch (e: RuntimeException) {
                Log.w("Feel", "The phone refused to vibrate", e)
            }
        }
    }

    private fun play(touch: Touch, isLight: Boolean) {
        val vibrator = vibrator?.takeIf { it.hasVibrator() } ?: return
        val effect = effect(vibrator, touch, if (isLight) 0.6f else 1f)
        // The app has a vibration setting of its own, so the phone's switch for keys and touches doesn't decide here.
        if (Build.VERSION.SDK_INT >= 33) vibrator.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_MEDIA))
        else vibrator.vibrate(effect)
    }

    private fun effect(vibrator: Vibrator, touch: Touch, scale: Float): VibrationEffect {
        val kinds = touch.fine.map { it.first }.distinct().toIntArray()
        if (Build.VERSION.SDK_INT >= 31 && vibrator.areAllPrimitivesSupported(*kinds)) {
            return VibrationEffect.startComposition().apply {
                touch.fine.forEach { (kind, strength, pause) -> addPrimitive(kind, strength * scale, pause) }
            }.compose()
        }
        if (vibrator.hasAmplitudeControl()) {
            val strength = (touch.strength * scale).toInt().coerceIn(WEAKEST, 255)
            return VibrationEffect.createWaveform(touch.simple, IntArray(touch.simple.size) { if (it % 2 == 1) strength else 0 }, -1)
        }
        // Without control over strength, a shorter buzz is the only way to feel lighter.
        return VibrationEffect.createWaveform(buzzes(touch, scale), -1)
    }
}

/** Weaker than this, a simple motor may not start at all. */
private const val WEAKEST = 130

/** Shortest buzz a simple motor turns into something that can be felt. */
internal const val SHORTEST_BUZZ = 18L

internal fun buzzes(touch: Touch, scale: Float) =
    LongArray(touch.simple.size) { i -> if (i % 2 == 1) maxOf(SHORTEST_BUZZ, (touch.simple[i] * scale).toLong()) else touch.simple[i] }

/** Why nothing would be felt although vibration is on in the app, or null when all is well. */
fun whyStill(context: Context): String? {
    val vibrator = context.getSystemService(Vibrator::class.java)
    return when {
        vibrator?.hasVibrator() != true -> "This phone has no vibration motor"
        // From Android 13 on the app can tell the phone that this is its own vibration.
        Build.VERSION.SDK_INT < 33 && Settings.System.getInt(context.contentResolver, Settings.System.HAPTIC_FEEDBACK_ENABLED, 1) == 0 ->
            "Turn on touch vibration in your phone's sound settings first"
        else -> null
    }
}
