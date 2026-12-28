package com.moneybalancer.app.ui.feel

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput

val LocalFeel = staticCompositionLocalOf<(Touch) -> Unit> { {} }

private val LocalTaps = staticCompositionLocalOf<Taps?> { null }

/** Knows whether a tap was already answered with a feeling of its own. */
private class Taps(private val feel: (Touch) -> Unit) {
    var played = 0
        private set

    fun play(touch: Touch) {
        played++
        feel(touch)
    }
}

/** Everything inside answers to touch. A button with no feeling of its own gets a plain tap. */
@Composable
fun FeelsTouch(feel: (Touch) -> Unit, content: @Composable () -> Unit) {
    val taps = remember(feel) { Taps(feel) }
    CompositionLocalProvider(LocalTaps provides taps, LocalFeel provides taps::play) {
        Box(Modifier.fillMaxSize().feelsTaps()) { content() }
    }
}

/** For dialogs and sheets, which lie in a window of their own and so outside [FeelsTouch]'s reach. */
@Composable
fun Modifier.feelsTaps(): Modifier {
    val taps = LocalTaps.current ?: return this
    return pointerInput(taps) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val before = taps.played
            while (true) {
                // Last in line, so whatever was tapped has had its turn.
                val change = awaitPointerEvent(PointerEventPass.Final).changes.find { it.id == down.id } ?: break
                if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) break
                if (change.pressed) continue
                val isTap = change.uptimeMillis - down.uptimeMillis < viewConfiguration.longPressTimeoutMillis
                if (isTap && change.isConsumed && taps.played == before) taps.play(Touch.TAP)
                break
            }
        }
    }
}
