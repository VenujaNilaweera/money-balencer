package com.moneybalancer.app.ui.bar

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.moneybalancer.app.ui.feel.LocalFeel
import com.moneybalancer.app.ui.feel.Touch
import com.moneybalancer.app.ui.theme.isLargeText
import com.moneybalancer.app.ui.theme.moneyColors
import kotlin.math.abs
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

class TabItem(val label: String, val icon: Int)

/**
 * The floating tabs. Only the open one shows its name, on an orange pill that stretches towards the
 * next tab while a page is swiped, and can be dragged along the bar as well.
 */
@Composable
fun TabBar(tabs: List<TabItem>, pages: PagerState, backdrop: Backdrop, modifier: Modifier = Modifier, onReturn: () -> Unit = {}) {
    val scope = rememberCoroutineScope()
    val feel = LocalFeel.current
    val scheme = MaterialTheme.colorScheme
    val onPill = moneyColors.onAction
    // On a narrow phone the name would leave the other tabs too little room to be hit.
    val showsName = !isLargeText && LocalConfiguration.current.screenWidthDp >= 380
    fun place() = pages.currentPage + pages.currentPageOffsetFraction
    /** 1 for the open tab, 0 for those further than one page away. */
    fun openness(i: Int) = (1f - abs(place() - i)).coerceIn(0f, 1f)

    LaunchedEffect(pages) { snapshotFlow { pages.targetPage }.drop(1).collect { feel(Touch.PICK) } }

    Glass(backdrop, CircleShape, modifier.height(BAR)) {
        Layout(
            content = {
                Box(Modifier.background(moneyColors.action, CircleShape))
                tabs.forEachIndexed { i, tab ->
                    Box(
                        Modifier.selectable(
                            selected = pages.targetPage == i, role = Role.Tab, indication = null,
                            interactionSource = remember { MutableInteractionSource() },
                        ) {
                            if (pages.settledPage == i && !pages.isScrollInProgress) onReturn()
                            else scope.launch { pages.animateScrollToPage(i) }
                        }.semantics { contentDescription = tab.label },
                    )
                }
                tabs.forEachIndexed { i, tab ->
                    Icon(painterResource(tab.icon), tint = { lerp(scheme.onSurface, onPill, (openness(i) * 2).coerceAtMost(1f)) }, contentDescription = null, Modifier.size(24.dp))
                }
                if (showsName) tabs.forEachIndexed { i, tab ->
                    BasicText(
                        tab.label,
                        Modifier.graphicsLayer { alpha = ((openness(i) - 0.45f) / 0.55f).coerceIn(0f, 1f) }.clearAndSetSemantics {},
                        style = MaterialTheme.typography.labelLarge, color = { onPill }, maxLines = 1, softWrap = false,
                    )
                }
            },
            modifier = Modifier.fillMaxWidth().height(BAR).selectableGroup().pointerInput(pages, tabs.size) {
                fun settle() { scope.launch { pages.animateScrollToPage(pages.currentPage) } }
                detectHorizontalDragGestures(onDragEnd = ::settle, onDragCancel = ::settle) { change, by ->
                    change.consume()
                    // One tab's width along the bar is one page.
                    pages.dispatchRawDelta(by * tabs.size * pages.layoutInfo.pageSize / size.width)
                }
            },
        ) { parts, space ->
            val n = tabs.size
            val edge = 6.dp.roundToPx()
            val height = BAR.roundToPx()
            val gap = 6.dp.roundToPx()
            val side = 12.dp.roundToPx()
            val any = Constraints()
            val icons = parts.subList(1 + n, 1 + 2 * n).map { it.measure(any) }
            val names = parts.drop(1 + 2 * n).map { it.measure(any) }
            val open = icons.indices.map { i -> side * 2 + icons[i].width + (names.getOrNull(i)?.let { it.width + gap } ?: 0) }
            val part = (0 until n).map(::openness)
            val whole = part.sum()
            // The closed tabs share what the open one leaves.
            val closed = (space.maxWidth - 2 * edge - (0 until n).sumOf { (part[it] * open[it]).toDouble() }.toFloat()) / (n - whole)
            val widths = (0 until n).map { lerp(closed, open[it].toFloat(), part[it]) }
            val starts = widths.runningFold(edge.toFloat()) { x, w -> x + w }

            val at = place().coerceIn(0f, n - 1f)
            val from = at.toInt().coerceAtMost(n - 1)
            val to = minOf(from + 1, n - 1)
            val t = at - from
            // The front edge runs ahead and the back edge follows, so the pill stretches on its way.
            fun left(i: Int) = starts[i]
            fun right(i: Int) = starts[i] + widths[i]
            val pillLeft = lerp(left(from), left(to), t * t)
            val pillRight = lerp(right(from), right(to), 1 - (1 - t) * (1 - t))
            val pill = parts[0].measure(Constraints.fixed((pillRight - pillLeft).toInt().coerceAtLeast(0), height - 2 * edge))
            val touches = (0 until n).map { parts[1 + it].measure(Constraints.fixed(widths[it].toInt().coerceAtLeast(0), height)) }
            layout(space.maxWidth, height) {
                pill.place(pillLeft.toInt(), edge)
                for (i in 0 until n) {
                    touches[i].place(starts[i].toInt(), 0)
                    val x = starts[i] + lerp((widths[i] - icons[i].width) / 2, side.toFloat(), part[i])
                    icons[i].place(x.toInt(), (height - icons[i].height) / 2)
                    names.getOrNull(i)?.let { if (part[i] > 0.45f) it.place((x + icons[i].width + gap).toInt(), (height - it.height) / 2) }
                }
            }
        }
    }
}

val BAR = 60.dp

/** Room to leave at the end of a page, so its last lines can be scrolled out from under the bar. */
val barSpace: Dp
    @Composable get() = BAR + 36.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
