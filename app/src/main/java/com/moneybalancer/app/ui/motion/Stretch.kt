package com.moneybalancer.app.ui.motion

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.moneybalancer.app.ui.feel.LocalFeel
import com.moneybalancer.app.ui.feel.Touch
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/*
 * Pages stretch open out of the tile that was tapped, and shrink back into it when closed. A page can
 * also be pulled down with a finger: it follows the finger, and closes or springs back on release.
 * A page whose tile isn't on the screen slides up from the bottom edge instead.
 */

private const val OPEN_MS = 380
private const val TILE_FADE_MS = 70
private const val PAGE_FADE_MS = 200
private val PageShape = RoundedCornerShape(28.dp)
private val Glide = CubicBezierEasing(0.2f, 0f, 0f, 1f)
/** How dark the home page gets behind an open one, which makes the open one's edges stand out. */
private const val DIM = 0.35f
/** Part of the screen's height that has to be pulled for the page to close. */
private const val CLOSE_AT = 0.16f
/** How far the page shrinks during a full back swipe. The rest happens on release. */
private const val BACK_REACH = 0.5f

@OptIn(ExperimentalSharedTransitionApi::class)
private class Motion(
    val shared: SharedTransitionScope,
    val page: AnimatedVisibilityScope,
    val pull: Pull<*>,
    val isSettled: Boolean,
)

private val LocalMotion = compositionLocalOf<Motion?> { null }

/** Tabs are built before they are shown. A tile on a hidden one must not be what a page grows out of. */
private val LocalIsInFront = compositionLocalOf { { true } }

@Composable
fun TilesOnlyWhen(isInFront: () -> Boolean, content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalIsInFront provides isInFront, content = content)

/** False while the page is still stretching open. Heavy work, such as the keyboard, waits for true. */
val isPageSettled: Boolean
    @Composable get() = LocalMotion.current?.isSettled ?: true

/** Shows [page], stretching between pages. [home] is what a page shrinks back to when pulled. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun <T : Any> StretchingPages(page: T, home: T, content: @Composable (T) -> Unit) {
    val state = remember { SeekableTransitionState(page) }
    val transition = rememberTransition(state)
    val scope = rememberCoroutineScope()
    val feel by rememberUpdatedState(LocalFeel.current)
    val pull = remember { Pull(state, home, scope) { feel(it) } }
    // Keeps scroll positions and half-typed text while another page is in front.
    val kept = rememberSaveableStateHolder()
    LaunchedEffect(page) {
        val before = state.currentState
        if (before != page && before == state.targetState) {
            // Building the page can take longer than a frame. It is built first, so the movement starts smoothly.
            state.seekTo(0f, page)
            withFrameNanos {}
        }
        state.animateTo(page)
        if (before != home && before != page) kept.removeState(before)
    }

    SharedTransitionLayout(
        Modifier.onSizeChanged { pull.height = it.height.coerceAtLeast(1) }.pointerInput(pull) {
            awaitPointerEventScope {
                while (true) {
                    // Seen on the way down to the page, so it is known before the page handles it.
                    awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull()?.let { pull.fingerY = it.position.y }
                }
            }
        },
    ) {
        transition.AnimatedContent(
            // Only the stretching tile moves; what is behind it stays put.
            transitionSpec = {
                (EnterTransition.None togetherWith ExitTransition.KeepUntilTransitionsFinished)
                    .apply { targetContentZIndex = if (targetState == home) 0f else 1f }
            },
        ) { shown ->
            val isSettled = !transition.isRunning && state.currentState == state.targetState
            CompositionLocalProvider(
                LocalMotion provides Motion(this@SharedTransitionLayout, this, pull, isSettled),
            ) {
                kept.SaveableStateProvider(shown) {
                    Box(if (shown == home) Modifier.coveredWhileAway(Color.Black, DIM, 0, OPEN_MS) else Modifier) {
                        content(shown)
                    }
                }
            }
        }
    }
}

/** For a tile: tapping it opens the page that has [opensFrom] with the same [key]. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.opensPage(key: String, shape: Shape): Modifier {
    val motion = LocalMotion.current ?: return this
    // Lies on top of its page and fades away first, uncovering a plain card that is still growing.
    return sharedWith(motion, sharedState(motion, key), shape, onTop = 1f, fadeIn(tween(TILE_FADE_MS, OPEN_MS / 4)), fadeOut(tween(TILE_FADE_MS)))
}

/** For a page: it stretches out of the tile that [opensPage] with the same [key]. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.opensFrom(key: String, background: Color): Modifier {
    val motion = LocalMotion.current ?: return this
    val tile = sharedState(motion, key)
    val away by motion.page.transition.animateFloat({ tween(OPEN_MS, easing = Glide) }) { if (it == EnterExitState.Visible) 0f else 1f }
    // Solid from the first frame, so nothing behind it shows through; only its content fades in.
    return sharedWith(motion, tile, PageShape, onTop = 0f, EnterTransition.None, ExitTransition.None)
        .graphicsLayer {
            translationY = if (tile.isMatchFound) 0f else away * size.height
            // The clip that the shared bounds bring trails a finger by a frame, which would leave the top corners square.
            shape = PageShape
            clip = away > 0f
        }
        .coveredWhileAway(background, 1f, TILE_FADE_MS, PAGE_FADE_MS) { tile.isMatchFound }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun sharedState(motion: Motion, key: String): SharedTransitionScope.SharedContentState {
    val isInFront = LocalIsInFront.current
    val config = remember(isInFront) {
        object : SharedTransitionScope.SharedContentConfig {
            override val SharedTransitionScope.SharedContentState.isEnabled get() = isInFront()
        }
    }
    return with(motion.shared) { rememberSharedContentState(key, config) }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun Modifier.sharedWith(
    motion: Motion, state: SharedTransitionScope.SharedContentState,
    shape: Shape, onTop: Float, enter: EnterTransition, exit: ExitTransition,
): Modifier =
    with(motion.shared) {
        this@sharedWith.sharedBounds(
            state,
            motion.page,
            enter = enter,
            exit = exit,
            boundsTransform = { _, _ -> tween(OPEN_MS, easing = Glide) },
            // Scales a picture of the page instead of laying it out again for every frame.
            resizeMode = SharedTransitionScope.ResizeMode.scaleToBounds(ContentScale.FillWidth, Alignment.TopCenter),
            clipInOverlayDuringTransition = OverlayClip(shape),
            zIndexInOverlay = onTop,
        )
    }

/** Lays [color] over the content, clearing as it comes to the front and returning as it leaves. */
@Composable
private fun Modifier.coveredWhileAway(color: Color, strength: Float, delay: Int, duration: Int, isOn: () -> Boolean = { true }): Modifier {
    val motion = LocalMotion.current ?: return this
    val cover by motion.page.transition.animateFloat({ tween(duration, delay, Glide) }) {
        if (it == EnterExitState.Visible) 0f else strength
    }
    return drawWithContent {
        drawContent()
        if (cover > 0f && isOn()) drawRect(color, alpha = cover)
    }
}

/**
 * Lets the page inside be pulled down to close it, and handles Back. With [asksFirst], letting go
 * springs the page back before [onClose], which then shows its question.
 *
 * Pass [onClose] as a lambda, not as `::close`: Compose takes two references to the same local function
 * as equal, and would keep calling the first one with its old values.
 */
@Composable
fun PullToClose(asksFirst: Boolean = false, onClose: () -> Unit, content: @Composable () -> Unit) {
    val pull = LocalMotion.current?.pull
    val close by rememberUpdatedState(onClose)
    val asks by rememberUpdatedState(asksFirst)
    PredictiveBackHandler { back ->
        try {
            back.collect { if (!asks) pull?.follow(it.progress * BACK_REACH) }
            pull?.stopFollowing()
            close()
        } catch (e: CancellationException) {
            pull?.springBack()
            throw e
        }
    }
    if (pull == null) return content()

    val fast = with(LocalDensity.current) { 600.dp.toPx() }
    fun letGo(speed: Float) = pull.letGo(speed > fast, asks) { close() }
    val scroll = remember(pull) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset =
                // Pushing back up first undoes the pull, and only then scrolls the page.
                if (available.y < 0 && pull.by(available.y)) available else Offset.Zero

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
                if (source == NestedScrollSource.UserInput && available.y > 0 && pull.by(available.y)) available else Offset.Zero

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (!pull.isPulled) return Velocity.Zero
                letGo(available.y)
                return available
            }
        }
    }
    Box(
        Modifier.nestedScroll(scroll).draggable(
            rememberDraggableState { pull.by(it) },
            Orientation.Vertical,
            onDragStopped = { letGo(it) },
        ),
    ) { content() }
}

/** The finger's hold on the open page. */
private class Pull<T : Any>(
    private val state: SeekableTransitionState<T>,
    private val home: T,
    private val scope: CoroutineScope,
    private val feel: (Touch) -> Unit,
) {
    /** Where the finger is on the screen. The page moves under it, so distances on the page mislead. */
    var fingerY = 0f
    var height = 1
    private var startY = 0f

    /** Part of the screen's height the page has been pulled down by. */
    private var pulled = 0f
    private var shrunk by mutableFloatStateOf(0f)
    private var following: Job? = null
    val isPulled get() = pulled > 0f
    private val canStart get() = state.currentState != home && state.targetState == state.currentState

    /** The finger moved by [change]. Returns whether that moved the page. */
    fun by(change: Float): Boolean {
        if (!isPulled) {
            if (change <= 0f || !canStart) return false
            startY = fingerY - change
        }
        val before = pulled
        pulled = ((fingerY - startY) / height).coerceIn(0f, 1f)
        if (pulled > CLOSE_AT && before <= CLOSE_AT) feel(Touch.THRESHOLD) // letting go now closes the page
        follow(pulled)
        return true
    }

    /** Shows the page shrunk by [part] of the way to its tile. */
    fun follow(part: Float) {
        if (state.currentState == home) return
        shrunk = part.coerceIn(0f, 1f)
        if (following?.isActive == true) return
        following = scope.launch {
            // Page and tile must have found each other before time moves, or the page trails the finger.
            state.seekTo(0f, home)
            repeat(2) { withFrameNanos {} }
            snapshotFlow { shrunk }.collect { state.seekTo(timeFor(it), home) }
        }
    }

    fun letGo(isFast: Boolean, asksFirst: Boolean, close: () -> Unit) {
        if (!isPulled) return
        val closes = pulled > CLOSE_AT || isFast
        if (!closes || asksFirst) springBack() else stopFollowing()
        if (closes) close()
    }

    fun springBack() {
        stopFollowing()
        scope.launch { state.animateTo(state.currentState) }
    }

    /** Whatever happens next starts from where the finger left the page. */
    fun stopFollowing() {
        pulled = 0f
        following?.cancel()
    }
}

/** The animation glides, so its time is not its distance. This finds the time for a distance. */
internal fun timeFor(distance: Float): Float {
    var low = 0f
    var high = 1f
    repeat(16) {
        val middle = (low + high) / 2
        if (Glide.transform(middle) < distance) low = middle else high = middle
    }
    return if (distance <= 0f) 0f else high
}
