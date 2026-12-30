package com.moneybalancer.app.ui.calculator

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.moneybalancer.app.logic.Value
import com.moneybalancer.app.ui.feel.LocalFeel
import com.moneybalancer.app.ui.feel.Touch
import kotlin.math.roundToInt

/** What is under the finger while something is dragged, and the places it can be let go on. */
class DragBoard {
    var held by mutableStateOf<Value?>(null)
        private set
    /** The way a row was picked up from, or null for one of the values below. */
    var from by mutableStateOf<Int?>(null)
        private set
    /** The finger, on the screen. */
    var at by mutableStateOf(Offset.Zero)
        private set
    private var start = Offset.Zero
    internal val places = mutableStateMapOf<Any, Rect>()

    /** The place under the finger, once it has really moved. */
    val over: Any? get() = if (held == null || (at - start).getDistance() < 24) null else places.entries.find { at in it.value }?.key

    internal fun pick(value: Value, from: Int?, at: Offset) {
        this.at = at
        start = at
        this.from = from
        held = value
    }
    internal fun move(to: Offset) { at = to }
    internal fun letGo() { held = null }
}

/** Held down, it lifts off and follows the finger. [onDrop] gets the place it was let go on. */
@Composable
fun Modifier.holdToDrag(board: DragBoard, value: Value, from: Int? = null, onDrop: (Any) -> Unit): Modifier {
    val feel = LocalFeel.current
    val latest by rememberUpdatedState(value)
    val drop by rememberUpdatedState(onDrop)
    val coordinates = remember { arrayOfNulls<LayoutCoordinates>(1) }
    fun onScreen(place: Offset) = coordinates[0]?.takeIf { it.isAttached }?.localToRoot(place)
    return onGloballyPositioned { coordinates[0] = it }.pointerInput(board, from) {
        detectDragGesturesAfterLongPress(
            onDragStart = { place ->
                onScreen(place)?.let { feel(Touch.PICK); board.pick(latest, from, it) }
            },
            onDrag = { change, _ ->
                change.consume()
                onScreen(change.position)?.let(board::move)
            },
            onDragEnd = {
                val place = board.over
                board.letGo()
                if (place != null) drop(place)
            },
            onDragCancel = { board.letGo() },
        )
    }
}

/** Something can be let go here. */
@Composable
fun Modifier.dropPlace(board: DragBoard, key: Any): Modifier {
    DisposableEffect(board, key) { onDispose { board.places.remove(key) } }
    return onGloballyPositioned { board.places[key] = it.boundsInRoot() }
}

/** Draws what is dragged just above the finger, so that it isn't hidden under it. Lies over everything else. */
@Composable
fun BoxScope.Dragged(board: DragBoard) {
    val feel = LocalFeel.current
    val over = board.over
    LaunchedEffect(over) { if (over != null) feel(Touch.STEP) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    Box(Modifier.matchParentSize().onGloballyPositioned { origin = it.positionInRoot() }) {
        val value = board.held ?: return@Box
        var isUp by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { isUp = true }
        val lift by animateFloatAsState(if (isUp) 1.06f else 0.95f)
        ValueChip(
            value,
            Modifier.offset {
                val place = board.at - origin
                IntOffset((place.x - size.width / 2f).roundToInt(), (place.y - size.height - 12.dp.toPx()).roundToInt())
            }.onSizeChanged { size = it }.graphicsLayer {
                scaleX = lift; scaleY = lift; alpha = if (size == IntSize.Zero) 0f else 1f
            }.widthIn(max = 260.dp),
            color = MaterialTheme.colorScheme.primaryContainer, elevation = 8.dp,
        )
    }
}
