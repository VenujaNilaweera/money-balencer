package com.moneybalancer.app.ui.bar

import android.os.Build
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toIntSize

/** The blur works on a picture this much smaller. It looks the same and costs a slow phone far less. */
private const val COARSE = 4f

/** A picture of what lies behind the glass, kept up to date as it scrolls. */
class Backdrop internal constructor(internal val picture: GraphicsLayer) {
    internal var at by mutableStateOf(Offset.Zero)
}

@Composable
fun rememberBackdrop(): Backdrop {
    val picture = rememberGraphicsLayer()
    return remember(picture) { Backdrop(picture) }
}

/** Put on the page that scrolls underneath the glass. */
@Composable
fun Modifier.behindGlass(backdrop: Backdrop): Modifier {
    val paper = MaterialTheme.colorScheme.background
    return onGloballyPositioned { backdrop.at = it.positionInRoot() }.drawWithContent {
        backdrop.picture.record {
            drawRect(paper)
            this@drawWithContent.drawContent()
        }
        drawLayer(backdrop.picture)
    }
}

/**
 * A see-through surface that blurs what is behind it. Phones before Android 12 can't blur, so there
 * it is only slightly see-through.
 */
@Composable
fun Glass(backdrop: Backdrop, shape: Shape, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val canBlur = Build.VERSION.SDK_INT >= 31
    val tint = if (isDark) Color(0xFF2A312E).copy(alpha = if (canBlur) 0.66f else 0.95f)
    else Color(0xFFFFFDF8).copy(alpha = if (canBlur) 0.68f else 0.95f)
    // A faint light edge is what makes glass read as glass on a dark page.
    val edge = Color.White.copy(alpha = if (isDark) 0.16f else 0.8f)
    val blurred = rememberGraphicsLayer()
    val blur = with(LocalDensity.current) { (22.dp.toPx() / COARSE).let { BlurEffect(it, it, TileMode.Clamp) } }
    var at by remember { mutableStateOf(Offset.Zero) }
    Box(
        modifier
            .shadow(if (isDark) 0.dp else 10.dp, shape, ambientColor = Color(0x33302810), spotColor = Color(0x33302810))
            .clip(shape)
            .onGloballyPositioned { at = it.positionInRoot() }
            .drawBehind {
                if (canBlur) {
                    blurred.renderEffect = blur
                    blurred.record(size = (size / COARSE).toIntSize()) {
                        scale(1 / COARSE, Offset.Zero) {
                            translate(backdrop.at.x - at.x, backdrop.at.y - at.y) { drawLayer(backdrop.picture) }
                        }
                    }
                    scale(COARSE, Offset.Zero) { drawLayer(blurred) }
                }
                drawRect(tint)
            }
            .border(1.dp, edge, shape),
        content = content,
    )
}
