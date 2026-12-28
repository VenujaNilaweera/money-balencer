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
import com.moneybalancer.app.model.Category

/*
 * One palette, used everywhere.
 *   Green: the main card, money in, and whatever is fine. From deep forest to pale mint.
 *   Orange: what to press next, and the page that is open.
 *   Amber: close to a limit. Red: over it. Both always come with a word, never colour alone.
 *   Cream: backgrounds and text.
 * Charts need four colours that can be told apart, so they add a blue and a gold. They were checked
 * for contrast and colour blindness next to the orange and green; keep that order.
 */
private val Forest = Color(0xFF12312A)
private val Green = Color(0xFF1E7D58)
private val Mint = Color(0xFFD8EEE2)
private val Orange = Color(0xFFBF5520) // dark enough for white text on it
private val Peach = Color(0xFFD97435)
private val Amber = Color(0xFFC98A1B)
private val AmberPale = Color(0xFFF8E8C4)
private val AmberInk = Color(0xFF6B4A06)
private val Red = Color(0xFFA63A2E)
private val RedPale = Color(0xFFF7DEDA)
private val RedInk = Color(0xFF8C2F25)
private val Stone = Color(0xFFF6F2E8)
private val StoneDark = Color(0xFFE9E4D8)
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
private val AmberDark = Color(0xFF43351A)
private val AmberLight = Color(0xFFF3D592)
private val RedDark = Color(0xFF4A2320)
private val RedLight = Color(0xFFF2B3A9)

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
    outlineVariant = Color(0xFFD9D4C7),
    error = Red,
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
    /** The one thing to press, and the open page's tab. */
    val action: Color,
    val onAction: Color,
    /** Close to a limit: as a solid shape, as a background, and as text on that. */
    val attention: Color,
    val attentionPaper: Color,
    val attentionInk: Color,
    /** Over a limit, in the same three. */
    val over: Color,
    val overPaper: Color,
    val overInk: Color,
    /** The main card. */
    val hero: Color,
    val onHero: Color,
    val onHeroQuiet: Color,
    /** Progress on the main card while all is well. */
    val onHeroBar: Color,
    /** Bars that are not the point of the chart. */
    val quietBar: Color,
    /**
     * One matte colour per kind of spending, the same on every chart. White reads on all of them.
     * They are too many to tell apart by colour alone, so a symbol or a name always stands with them.
     */
    val categories: Map<Category, Color>,
    /** Money that went out, next to [good] for what came in. */
    val out: Color,
)

private val LightMoney = MoneyColors(
    good = Green,
    action = Orange,
    onAction = Color.White,
    attention = Amber,
    attentionPaper = AmberPale,
    attentionInk = AmberInk,
    over = Red,
    overPaper = RedPale,
    overInk = RedInk,
    hero = Forest,
    onHero = Color.White,
    onHeroQuiet = Color(0xFFB9CDC4),
    onHeroBar = Color(0xFFA9D3BE),
    quietBar = Color(0xFF468E6E),
    categories = mapOf(
        Category.FOOD to Color(0xFFBF5520), Category.GROCERIES to Color(0xFF667526), Category.TRANSPORT to Color(0xFF3A6A8C),
        Category.BILLS to Color(0xFF2B6650), Category.PHONE to Color(0xFF25787C), Category.EDUCATION to Color(0xFF5D5C98),
        Category.HEALTH to Color(0xFFAD4257), Category.SHOPPING to Color(0xFF8C4672), Category.FUN to Color(0xFF956612),
        Category.OTHER_EXPENSE to Color(0xFF6E665B),
    ),
    out = Peach,
)
private val DarkMoney = MoneyColors(
    good = GreenLight,
    action = Orange,
    onAction = Color.White,
    attention = Amber,
    attentionPaper = AmberDark,
    attentionInk = AmberLight,
    over = Color(0xFFD26A5C),
    overPaper = RedDark,
    overInk = RedLight,
    hero = Color(0xFF1D473B),
    onHero = Color.White,
    onHeroQuiet = Color(0xFFBCD2C8),
    onHeroBar = Color(0xFFA9D3BE),
    quietBar = Color(0xFF528C75),
    categories = mapOf(
        Category.FOOD to Color(0xFFBF5520), Category.GROCERIES to Color(0xFF69792A), Category.TRANSPORT to Color(0xFF3F749A),
        Category.BILLS to Color(0xFF33795F), Category.PHONE to Color(0xFF287F83), Category.EDUCATION to Color(0xFF6A69AB),
        Category.HEALTH to Color(0xFFB54A5F), Category.SHOPPING to Color(0xFFA05686), Category.FUN to Color(0xFF956612),
        Category.OTHER_EXPENSE to Color(0xFF766E63),
    ),
    out = Color(0xFFDB7638),
)

private val LocalMoneyColors = staticCompositionLocalOf { LightMoney }

/** Labels on the main card, which is dark in both themes, so these are the same in both. */
val PillGood = Mint to Forest
val PillAttention = AmberPale to AmberInk
val PillOver = RedPale to RedInk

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

val Category.colour: Color
    @Composable @ReadOnlyComposable get() = moneyColors.categories[this] ?: moneyColors.good
