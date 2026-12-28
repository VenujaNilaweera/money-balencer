package com.moneybalancer.app.ui.analyzer

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.moneybalancer.app.logic.Slice
import com.moneybalancer.app.logic.formatRupees
import com.moneybalancer.app.logic.packBubbles
import com.moneybalancer.app.model.Category
import com.moneybalancer.app.ui.theme.colour

private val TALLEST = 300.dp

/** A bubble per category, its area standing for the money. Tapping one makes the others fade back. */
@Composable
internal fun Bubbles(slices: List<Slice>, chosen: Category?, modifier: Modifier = Modifier, onTap: (Category) -> Unit) {
    val bubbles = remember(slices) { packBubbles(slices) }
    if (bubbles.isEmpty()) return
    val left = bubbles.minOf { it.x - it.radius }
    val top = bubbles.minOf { it.y - it.radius }
    val width = bubbles.maxOf { it.x + it.radius } - left
    val height = bubbles.maxOf { it.y + it.radius } - top
    BoxWithConstraints(modifier.fillMaxWidth()) {
        // One category alone would otherwise fill the whole panel.
        val unit = minOf(maxWidth / width, TALLEST / height, 92.dp)
        val inset = (maxWidth - unit * width) / 2
        Box(Modifier.fillMaxWidth().height(unit * height)) {
            bubbles.forEach { bubble ->
                key(bubble.slice.category) {
                    val spot by animateFloatAsState(bubble.radius)
                    val x by animateFloatAsState(bubble.x)
                    val y by animateFloatAsState(bubble.y)
                    val isChosen = chosen == bubble.slice.category
                    val strength by animateFloatAsState(if (chosen == null || isChosen) 1f else 0.38f)
                    val size = unit * bubble.radius * 2 - 3.dp // a sliver of space between neighbours
                    val category = bubble.slice.category
                    Column(
                        // Moves and grows without being built again for every frame.
                        Modifier.layout { measurable, _ ->
                            val width = (unit * spot * 2 - 3.dp).roundToPx().coerceAtLeast(0)
                            val placeable = measurable.measure(Constraints.fixed(width, width))
                            layout(width, width) {
                                placeable.place((inset + unit * (x - spot - left)).roundToPx(), (unit * (y - spot - top)).roundToPx())
                            }
                        }
                            .graphicsLayer { alpha = strength }.clip(CircleShape).background(category.colour).clickable { onTap(category) }.padding(4.dp)
                            .clearAndSetSemantics {
                                contentDescription = "${category.label}, ${formatRupees(bubble.slice.cents)}"
                                role = Role.Button
                                selected = isChosen
                                onClick { onTap(category); true }
                            },
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(painterResource(category.icon), contentDescription = null, Modifier.size(minOf(size * 0.34f, 34.dp)), tint = Color.White)
                        if (size > 72.dp) {
                            Text(
                                category.label, color = Color.White, style = MaterialTheme.typography.labelMedium,
                                textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (size > 96.dp) Text("${bubble.slice.percent}%", color = Color.White, style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }
    }
}
