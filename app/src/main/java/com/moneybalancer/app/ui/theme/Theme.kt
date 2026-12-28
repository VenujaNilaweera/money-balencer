package com.moneybalancer.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moneybalancer.app.R

/*
 * One palette, used everywhere.
 *   Green: fine, money in, and the main actions. From deep forest to pale mint.
 *   Peach: something needs attention, such as a limit nearly used up. Never decoration.
 *   Stone: backgrounds and text.
 * The ring on Home needs four colours that can be told apart, so it adds a blue and a gold. They
 * were checked for contrast and colour blindness next to the peach and green; keep that order.
 */
private val Forest = Color(0xFF12312A)
private val Green = Color(0xFF1E7D58)
private val Mint = Color(0xFFD8EEE2)
private val Peach = Color(0xFFD97435)
private val PeachPale = Color(0xFFFCE5D5)
private val PeachInk = Color(0xFF8A3B0E)
private val Stone = Color(0xFFF4F2EC)
private val StoneDark = Color(0xFFE6E3DA)
private val Ink = Color(0xFF14211D)
private val InkQuiet = Color(0xFF56625D)

private val Charcoal = Color(0xFF151817)
private val CharcoalCard = Color(0xFF1F2422)
private val CharcoalHigh = Color(0xFF2C3330)
private val Chalk = Color(0xFFE8ECEA)
private val ChalkQuiet = Color(0xFFABB5B0)
private val GreenLight = Color(0xFF6CC9A0)
private val MintDark = Color(0xFF234438)
private val MintInk = Color(0xFFC3EAD6)
private val PeachDark = Color(0xFF4B2F1D)
private val PeachLight = Color(0xFFFBD0B2)

private val Light = lightColorScheme(
    primary = Forest,
    onPrimary = Color.White,
    primaryContainer = Mint,
    onPrimaryContainer = Forest,
    secondaryContainer = Mint,
    onSecondaryContainer = Forest,
    background = Stone,
    onBackground = Ink,
    surface = Stone,
    onSurface = Ink,
    surfaceVariant = StoneDark,
    onSurfaceVariant = InkQuiet,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Stone,
    surfaceContainerHigh = Color.White,
    surfaceContainerHighest = StoneDark,
    outline = Color(0xFF77827D),
    outlineVariant = Color(0xFFD5D3CA),
    error = Color(0xFFA82A1F),
    // The message bar at the bottom, with "Undo".
    inverseSurface = Ink,
    inverseOnSurface = Stone,
    inversePrimary = GreenLight,
)

private val Dark = darkColorScheme(
    primary = GreenLight,
    onPrimary = Color(0xFF0A2219),
    primaryContainer = MintDark,
    onPrimaryContainer = MintInk,
    secondaryContainer = MintDark,
    onSecondaryContainer = MintInk,
    background = Charcoal,
    onBackground = Chalk,
    surface = Charcoal,
    onSurface = Chalk,
    surfaceVariant = CharcoalHigh,
    onSurfaceVariant = ChalkQuiet,
    surfaceContainerLowest = CharcoalCard,
    surfaceContainerLow = CharcoalCard,
    surfaceContainer = Charcoal,
    surfaceContainerHigh = CharcoalCard,
    surfaceContainerHighest = CharcoalHigh,
    outline = Color(0xFF87928C),
    outlineVariant = Color(0xFF3B4440),
    error = Color(0xFFFFB4A8),
    inverseSurface = Chalk,
    inverseOnSurface = Ink,
    inversePrimary = Green,
)

/** Meanings Material has no slot for. Each is always paired with a sign, icon or words. */
@Immutable
data class MoneyColors(
    /** Money in and healthy limits. */
    val good: Color,
    /** A warning, as a solid shape. */
    val attention: Color,
    /** The same warning as a background, and as text on it. */
    val attentionPaper: Color,
    val attentionInk: Color,
    /** The main card and the selected tab. */
    val hero: Color,
    val onHero: Color,
    val onHeroQuiet: Color,
    /** Progress on the main card while all is well. */
    val onHeroBar: Color,
    /** Bars that are not the point of the chart. */
    val quietBar: Color,
    /** The parts of the ring on Home, largest first. */
    val ring: List<Color>,
)

private val LightMoney = MoneyColors(
    good = Green,
    attention = Peach,
    attentionPaper = PeachPale,
    attentionInk = PeachInk,
    hero = Forest,
    onHero = Color.White,
    onHeroQuiet = Color(0xFFB9CDC4),
    onHeroBar = Color(0xFFA9D3BE),
    quietBar = Color(0xFF468E6E),
    ring = listOf(Peach, Color(0xFF3585C6), Green, Color(0xFFB88C1A)),
)
private val DarkMoney = MoneyColors(
    good = GreenLight,
    attention = Peach,
    attentionPaper = PeachDark,
    attentionInk = PeachLight,
    hero = Color(0xFF1D473B),
    onHero = Color.White,
    onHeroQuiet = Color(0xFFBCD2C8),
    onHeroBar = Color(0xFFA9D3BE),
    quietBar = Color(0xFF528C75),
    ring = listOf(Color(0xFFDB7638), Color(0xFF4A93D0), Color(0xFF3A9E72), Color(0xFFB98E1F)),
)

private val LocalMoneyColors = staticCompositionLocalOf { LightMoney }

/** Labels on the main card, which is dark in both themes, so these are the same in both. */
val PillGood = Mint to Forest
val PillAttention = PeachPale to PeachInk

/** Text enlarged enough that names and amounts no longer fit side by side. */
val isLargeText: Boolean
    @Composable @ReadOnlyComposable get() = LocalDensity.current.fontScale > 1.3f

val moneyColors: MoneyColors
    @Composable @ReadOnlyComposable get() = LocalMoneyColors.current

@OptIn(ExperimentalTextApi::class)
private fun manrope(weight: FontWeight) = Font(
    R.font.manrope,
    weight,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)),
)

private val Manrope = FontFamily(
    manrope(FontWeight.Normal),
    manrope(FontWeight.Medium),
    manrope(FontWeight.SemiBold),
)

private fun style(size: Int, line: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = Manrope, fontSize = size.sp, lineHeight = line.sp, fontWeight = weight)

private val MoneyType = Typography(
    displayMedium = style(40, 48, FontWeight.SemiBold).copy(letterSpacing = (-1).sp),
    headlineLarge = style(36, 44, FontWeight.SemiBold).copy(letterSpacing = (-0.7).sp),
    headlineSmall = style(24, 32, FontWeight.SemiBold),
    titleLarge = style(20, 28, FontWeight.SemiBold),
    titleMedium = style(17, 24, FontWeight.SemiBold),
    titleSmall = style(15, 20, FontWeight.SemiBold),
    bodyLarge = style(16, 24),
    bodyMedium = style(14, 20),
    bodySmall = style(13, 18),
    labelLarge = style(15, 20, FontWeight.SemiBold),
    labelMedium = style(13, 18, FontWeight.Medium),
    labelSmall = style(12, 16, FontWeight.Medium),
)

private val MoneyShapes = Shapes(
    extraSmall = RoundedCornerShape(5.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(20.dp),
)

@Composable
fun MoneyTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalMoneyColors provides if (dark) DarkMoney else LightMoney) {
        MaterialTheme(
            colorScheme = if (dark) Dark else Light,
            typography = MoneyType,
            shapes = MoneyShapes,
            content = content,
        )
    }
}
