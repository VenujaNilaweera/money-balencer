package com.moneybalancer.app.ui.components

import androidx.annotation.DrawableRes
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moneybalancer.app.R
import com.moneybalancer.app.logic.BudgetState
import com.moneybalancer.app.model.Category
import com.moneybalancer.app.ui.theme.moneyColors

/** How a name is drawn in its circle. */
internal sealed interface Look {
    data class Logo(@param:DrawableRes val picture: Int, val paper: Color, val ink: Color = Color.White) : Look
    data class Symbol(@param:DrawableRes val picture: Int) : Look
    /** For names without a free logo: their first letter, in a colour close to their own. */
    data class Letter(val letter: String, val paper: Color, val ink: Color = Color.White) : Look
}

/** The first line with a word from the name decides, so particular names stand above general ones. */
private val LOOKS: List<Pair<String, Look>> = listOf(
    "claude|anthropic" to Look.Logo(R.drawable.logo_claude, Color(0xFFD97757)),
    "netflix" to Look.Logo(R.drawable.logo_netflix, Color(0xFF1B1B1B), Color(0xFFE5252C)),
    "spotify" to Look.Logo(R.drawable.logo_spotify, Color(0xFF1ED760), Color(0xFF10261A)),
    "youtube music" to Look.Logo(R.drawable.logo_youtubemusic, Color(0xFFE0231C)),
    "youtube" to Look.Logo(R.drawable.logo_youtube, Color(0xFFE0231C)),
    "google (drive|one)" to Look.Logo(R.drawable.logo_googledrive, Color(0xFF4285F4)),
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
    "koko" to Look.Letter("K", Color(0xFF6B4FA0)),
    "hnb" to Look.Letter("H", Color(0xFFF2B705), Color(0xFF1D2B57)),
    "dialog" to Look.Letter("D", Color(0xFFB1274F)),
    "mobitel|slt" to Look.Letter("M", Color(0xFF2468A8)),
    "hutch" to Look.Letter("H", Color(0xFFC65A1E)),
    "airtel" to Look.Letter("A", Color(0xFFC4242B)),
    "pick ?me" to Look.Letter("P", Color(0xFFF5C518), Color(0xFF2A2408)),
    "keells" to Look.Letter("K", Color(0xFF3C8D3A)),
    "cargills" to Look.Letter("C", Color(0xFFB5322A)),
    "daraz" to Look.Letter("D", Color(0xFFC4562A)),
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
        is Look.Logo -> Circle(look.paper, size) { Symbol(look.picture, look.ink, size) }
        is Look.Symbol -> Circle(scheme.primaryContainer, size) { Symbol(look.picture, scheme.onPrimaryContainer, size) }
        is Look.Letter -> Circle(look.paper, size) {
            Text(look.letter, Modifier.clearAndSetSemantics {}, color = look.ink, fontSize = (size.value * 0.42f).sp, fontWeight = FontWeight.SemiBold)
        }
        null -> CategoryTile(category, size = size)
    }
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

@Composable
private fun Circle(paper: Color, size: Dp, content: @Composable () -> Unit) =
    Box(Modifier.size(size).background(paper, CircleShape), contentAlignment = Alignment.Center) { content() }

/** The name is always written beside it, so it isn't read out as well. */
@Composable
private fun Symbol(picture: Int, ink: Color, size: Dp) =
    Icon(painterResource(picture), contentDescription = null, Modifier.size(size / 2), tint = ink)
