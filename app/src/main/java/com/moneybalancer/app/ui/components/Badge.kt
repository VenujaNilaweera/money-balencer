package com.moneybalancer.app.ui.components

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.scale
import com.moneybalancer.app.R
import com.moneybalancer.app.logic.BudgetState
import com.moneybalancer.app.model.Category
import com.moneybalancer.app.ui.theme.moneyColors

/** How a name is drawn in its circle. */
internal sealed interface Look {
    data class Logo(@param:DrawableRes val picture: Int, val paper: Color, val ink: Color = Color.White, val share: Float = 0.52f) : Look
    /** A logo with several colours of its own. */
    data class Picture(@param:DrawableRes val picture: Int) : Look
    data class Symbol(@param:DrawableRes val picture: Int) : Look
    /** For names without a free logo: their first letter, in a colour close to their own. */
    data class Letter(val letter: String, val paper: Color, val ink: Color = Color.White) : Look
}

/** Logos drawn in lines need more room to be read. */
private const val LINES = 0.62f

/** The first line with a word from the name decides, so particular names stand above general ones. */
private val LOOKS: List<Pair<String, Look>> = listOf(
    "claude|anthropic" to Look.Logo(R.drawable.logo_claude, Color(0xFFD97757)),
    "netflix" to Look.Logo(R.drawable.logo_netflix, Color(0xFF1B1B1B), Color(0xFFE5252C)),
    "spotify" to Look.Logo(R.drawable.logo_spotify, Color(0xFF1ED760), Color(0xFF10261A)),
    "youtube music" to Look.Logo(R.drawable.logo_youtubemusic, Color(0xFFE0231C)),
    "youtube" to Look.Logo(R.drawable.logo_youtube, Color(0xFFE0231C)),
    "google (drive|one)" to Look.Logo(R.drawable.logo_googledrive, Color(0xFF4285F4)),
    "uber ?eats" to Look.Logo(R.drawable.logo_ubereats, Color(0xFF1F8A4C), share = 0.6f),
    "uber" to Look.Logo(R.drawable.logo_uber, Color(0xFF1B1B1B)),
    "icloud" to Look.Logo(R.drawable.logo_icloud, Color(0xFF3693F3)),
    "apple music" to Look.Logo(R.drawable.logo_applemusic, Color(0xFFFA243C)),
    "playstation|psn" to Look.Logo(R.drawable.logo_playstation, Color(0xFF0070D1)),
    "steam" to Look.Logo(R.drawable.logo_steam, Color(0xFF1B2838)),
    "github" to Look.Logo(R.drawable.logo_github, Color(0xFF24292F)),
    "kfc" to Look.Logo(R.drawable.logo_kfc, Color(0xFFC8102E)),
    "mc ?donald'?s" to Look.Logo(R.drawable.logo_mcdonalds, Color(0xFFFBC817), Color(0xFF7A1F12)),
    "burger king" to Look.Logo(R.drawable.logo_burgerking, Color(0xFFD62300)),
    "starbucks" to Look.Logo(R.drawable.logo_starbucks, Color(0xFF006241)),
    "koko" to Look.Picture(R.drawable.logo_koko),
    "chat ?gpt|open ?ai" to Look.Logo(R.drawable.logo_chatgpt, Color(0xFF1B1B1B)),
    "gemini" to Look.Logo(R.drawable.logo_gemini, Color(0xFF3F6FD8)),
    "canva" to Look.Logo(R.drawable.logo_canva, Color(0xFF12A5B0), share = 0.66f),
    "adobe|photoshop" to Look.Logo(R.drawable.logo_adobe, Color(0xFFD9231C)),
    "one ?drive" to Look.Logo(R.drawable.logo_onedrive, Color(0xFF1F6FC2)),
    "microsoft|office 365" to Look.Logo(R.drawable.logo_microsoft, Color(0xFF3B6EA5), share = 0.44f),
    "notion" to Look.Logo(R.drawable.logo_notion, Color(0xFF1B1B1B)),
    "linked ?in" to Look.Logo(R.drawable.logo_linkedin, Color(0xFF0A66C2), share = 0.46f),
    "duolingo" to Look.Logo(R.drawable.logo_duolingo, Color(0xFF4FA91B)),
    "dropbox" to Look.Logo(R.drawable.logo_dropbox, Color(0xFF0061FE)),
    "prime video|amazon prime" to Look.Logo(R.drawable.logo_primevideo, Color(0xFF1B6FC8), share = 0.72f),
    "telegram" to Look.Logo(R.drawable.logo_telegram, Color(0xFF2895CF), share = 0.66f),
    "paypal" to Look.Logo(R.drawable.logo_paypal, Color(0xFF123A82)),
    "hnb" to Look.Letter("H", Color(0xFFF2B705), Color(0xFF1D2B57)),
    "boc|bank of ceylon" to Look.Logo(R.drawable.logo_boc, Color(0xFFF2B705), Color(0xFF2A2408), LINES),
    "dialog" to Look.Logo(R.drawable.logo_dialog, Color(0xFF9C2A6B), share = LINES),
    "mobitel|slt" to Look.Logo(R.drawable.logo_slt, Color(0xFF1F62A8), share = LINES),
    "hutch" to Look.Letter("H", Color(0xFFC65A1E)),
    "airtel" to Look.Logo(R.drawable.logo_airtel, Color(0xFFC4242B)),
    "pick ?me" to Look.Logo(R.drawable.logo_pickme, Color(0xFFF5C518), Color(0xFF2A2408), LINES),
    "keells" to Look.Letter("K", Color(0xFF3C8D3A)),
    "cargills" to Look.Letter("C", Color(0xFFB5322A)),
    "daraz" to Look.Logo(R.drawable.logo_daraz, Color(0xFFE0601C), share = LINES),
    "pizza ?hut" to Look.Logo(R.drawable.logo_pizzahut, Color(0xFFC8202F), share = 0.7f),
    "domino'?s" to Look.Logo(R.drawable.logo_dominos, Color(0xFF1C5C97), share = LINES),
    "wi ?-?fi|fib(re|er)|router|broadband|internet" to Look.Symbol(R.drawable.ic_wifi),
    "season|train|railway" to Look.Symbol(R.drawable.ic_train),
    "gym|fitness" to Look.Symbol(R.drawable.ic_fitness_center),
    "petrol|diesel|fuel" to Look.Symbol(R.drawable.ic_local_gas_station),
    "bus" to Look.Symbol(R.drawable.ic_directions_bus),
    "phone|mobile|reload|sim" to Look.Symbol(R.drawable.ic_smartphone),
    "electricity|light bill|ceb|leco" to Look.Symbol(R.drawable.ic_bolt),
    "water" to Look.Symbol(R.drawable.ic_water_drop),
    "tv|peo" to Look.Symbol(R.drawable.ic_tv),
)
private val FINDERS = LOOKS.map { (words, look) -> Regex("\\b($words)\\b", RegexOption.IGNORE_CASE) to look }

private val LETTER_PAPERS = listOf(Color(0xFF2F6F8F), Color(0xFF7A5C2E), Color(0xFF8A4B6B), Color(0xFF4F6B3A), Color(0xFF5B5E9C))

internal fun lookOf(name: String): Look? = FINDERS.find { (words, _) -> words.containsMatchIn(name) }?.second

internal fun letterOf(name: String): Look? = name.trim().firstOrNull { it.isLetterOrDigit() }?.let {
    Look.Letter(it.uppercase(), LETTER_PAPERS[Math.floorMod(name.trim().lowercase().hashCode(), LETTER_PAPERS.size)])
}

/** A round picture for an entry: the shop's or service's own when it is known, else its category's. */
@Composable
fun EntryBadge(name: String, category: Category, size: Dp = 44.dp) = LookBadge(remember(name) { lookOf(name) }, category, size)

/** The same for something with a name of its own, such as a routine, which falls back to its first letter. */
@Composable
fun NameBadge(name: String, category: Category, size: Dp = 44.dp) = LookBadge(remember(name) { lookOf(name) ?: letterOf(name) }, category, size)

@Composable
private fun LookBadge(look: Look?, category: Category, size: Dp) {
    val scheme = MaterialTheme.colorScheme
    when (look) {
        is Look.Logo -> Circle(look.paper, size) { Symbol(look.picture, look.ink, size, look.share) }
        is Look.Picture -> Circle(Color.White, size) { SmoothPicture(look.picture, size * 0.66f) }
        is Look.Symbol -> Circle(scheme.primaryContainer, size) { Symbol(look.picture, scheme.onPrimaryContainer, size) }
        is Look.Letter -> Circle(look.paper, size) {
            Text(look.letter, Modifier.clearAndSetSemantics {}, color = look.ink, fontSize = (size.value * 0.42f).sp, fontWeight = FontWeight.SemiBold)
        }
        null -> CategoryTile(category, size = size)
    }
}

/**
 * A picture made smaller in steps of half, where every step takes all pixels into account.
 * In one go, thin lines would break up.
 */
internal fun smallPicture(resources: Resources, picture: Int, size: Int): Bitmap {
    var bitmap = BitmapFactory.decodeResource(resources, picture)
    while (bitmap.width >= size * 2) bitmap = bitmap.scale(bitmap.width / 2, bitmap.height / 2)
    return bitmap.scale(size, size)
}

@Composable
private fun SmoothPicture(picture: Int, size: Dp) {
    val resources = LocalContext.current.resources
    val pixels = with(LocalDensity.current) { size.roundToPx() }
    val bitmap = remember(picture, pixels) { smallPicture(resources, picture, pixels).asImageBitmap() }
    Image(bitmap, contentDescription = null, Modifier.size(size))
}

/** The category's symbol. Amber or red when its limit needs attention, mint otherwise. */
@Composable
fun CategoryTile(category: Category, limit: BudgetState = BudgetState.OK, size: Dp = 44.dp) {
    val scheme = MaterialTheme.colorScheme
    val (paper, ink) = when (limit) {
        BudgetState.OK -> scheme.primaryContainer to scheme.onPrimaryContainer
        BudgetState.NEAR -> moneyColors.attentionPaper to moneyColors.attentionInk
        BudgetState.OVER -> moneyColors.overPaper to moneyColors.overInk
    }
    Circle(paper, size) { Symbol(category.icon, ink, size) }
}

/** A symbol for something that isn't a category, such as an account. */
@Composable
fun RoundIcon(@DrawableRes picture: Int, size: Dp = 44.dp) =
    Circle(MaterialTheme.colorScheme.primaryContainer, size) { Symbol(picture, MaterialTheme.colorScheme.onPrimaryContainer, size) }

@Composable
private fun Circle(paper: Color, size: Dp, content: @Composable () -> Unit) =
    Box(Modifier.size(size).background(paper, CircleShape), contentAlignment = Alignment.Center) { content() }

/** The name is always written beside it, so it isn't read out as well. */
@Composable
private fun Symbol(picture: Int, ink: Color, size: Dp, share: Float = 0.5f) =
    Icon(painterResource(picture), contentDescription = null, Modifier.size(size * share), tint = ink)
