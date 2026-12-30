package com.moneybalancer.app.ui.calculator

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.moneybalancer.app.R
import com.moneybalancer.app.logic.DAYS_A_MONTH
import com.moneybalancer.app.logic.NormalDay
import com.moneybalancer.app.logic.Value
import com.moneybalancer.app.logic.WORKDAYS_A_MONTH
import com.moneybalancer.app.logic.aMonth
import com.moneybalancer.app.logic.formatRupees
import com.moneybalancer.app.logic.verdict
import com.moneybalancer.app.logic.with
import com.moneybalancer.app.model.Category
import com.moneybalancer.app.model.Comparison
import com.moneybalancer.app.model.Cost
import com.moneybalancer.app.model.Petrol
import com.moneybalancer.app.model.Way
import com.moneybalancer.app.model.waysFromText
import com.moneybalancer.app.model.waysToText
import com.moneybalancer.app.ui.analyzer.Chip
import com.moneybalancer.app.ui.components.BigAmount
import com.moneybalancer.app.ui.components.Meter
import com.moneybalancer.app.ui.components.Panel
import com.moneybalancer.app.ui.components.tabular
import com.moneybalancer.app.ui.feel.LocalFeel
import com.moneybalancer.app.ui.feel.Touch
import com.moneybalancer.app.ui.feel.feelsTaps
import com.moneybalancer.app.ui.motion.PullToClose
import com.moneybalancer.app.ui.theme.moneyColors
import kotlinx.coroutines.delay

private val ComparisonSaver = listSaver<Comparison, Any>(
    { listOf(it.id, it.name, it.days, waysToText(it.ways)) },
    { Comparison(it[0] as Long, it[1] as String, it[2] as Int, waysFromText(it[3] as String)) },
)

private object NewWay
private object Bin

/** Ways next to each other. Everything is saved as it is changed; there is no button for it. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ComparePage(
    start: Comparison,
    isNew: Boolean,
    values: List<Value>,
    normalDay: NormalDay?,
    /** What was filled in for petrol the last time. */
    lastPetrol: Petrol,
    onSave: (Comparison) -> Unit,
    onDelete: (Comparison) -> Unit,
    onClose: () -> Unit,
) {
    val feel = LocalFeel.current
    var comparison by rememberSaveable(stateSaver = ComparisonSaver) { mutableStateOf(start) }
    var isSaved by rememberSaveable { mutableStateOf(!isNew) }
    /** The way that a tapped value goes to. */
    var chosen by rememberSaveable { mutableIntStateOf(if (start.ways.first().costs.isEmpty()) 0 else start.ways.lastIndex) }
    var openCost by rememberSaveable { mutableIntStateOf(0) }
    var asksDelete by rememberSaveable { mutableStateOf(false) }
    val before = remember { mutableStateListOf<Comparison>() }
    val board = remember { DragBoard() }

    /** [isStep] for what can be taken back in one go; typing isn't. */
    fun change(new: Comparison, isStep: Boolean = false) {
        if (isStep) { before += comparison; if (before.size > 30) before.removeAt(0) }
        comparison = new
        chosen = chosen.coerceIn(new.ways.indices)
        // Opened and closed again without anything in it, it leaves nothing behind.
        if (isSaved || new.ways.any { it.costs.isNotEmpty() }) { isSaved = true; onSave(new) }
    }
    fun changeWay(at: Int, isStep: Boolean = false, new: (Way) -> Way) =
        change(comparison.copy(ways = comparison.ways.mapIndexed { i, way -> if (i == at) new(way) else way }), isStep)
    fun add(cost: Cost, place: Any) {
        feel(Touch.PICK)
        val id = comparison.nextId()
        val new = cost.copy(id = id)
        if (place == NewWay) {
            chosen = comparison.ways.size
            change(comparison.copy(ways = comparison.ways + Way(newName(comparison.ways), listOf(new))), isStep = true)
        } else {
            chosen = place as Int
            changeWay(place, isStep = true) { it.with(new) }
        }
        // What still has to be filled in opens by itself.
        openCost = if (new.cents == 0L) id else 0
    }
    fun add(value: Value, place: Any) = add(
        if (value.isPetrol) Cost(value.name, lastPetrol.cents, petrol = lastPetrol) else Cost(value.name, value.cents, every = value.every), place,
    )

    PullToClose(onClose = onClose) {
        Box {
            Scaffold(
                topBar = {
                    TopAppBar(
                        title = { QuietField(comparison.name, "Name of this comparison", MaterialTheme.typography.titleLarge) { change(comparison.copy(name = it)) } },
                        navigationIcon = { IconButton(onClick = onClose) { Icon(painterResource(R.drawable.ic_close), "Close") } },
                        actions = {
                            if (before.isNotEmpty()) IconButton(onClick = { feel(Touch.UNPICK); openCost = 0; change(before.removeAt(before.lastIndex)) }) {
                                Icon(painterResource(R.drawable.ic_undo), "Undo")
                            }
                            if (isSaved) IconButton(onClick = { asksDelete = true }) {
                                Icon(painterResource(R.drawable.ic_delete), "Delete")
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(scrolledContainerColor = MaterialTheme.colorScheme.background),
                    )
                },
                bottomBar = {
                    if (!WindowInsets.isImeVisible) Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                        Tray(
                            "Tap to add to “${comparison.ways[chosen].title}”, or hold and drag", listOf(PETROL) + values, board,
                            onTap = { add(it, chosen) }, onDrop = { value, place -> add(value, place) }, Modifier.fillMaxWidth().navigationBarsPadding().padding(vertical = 10.dp),
                            onType = { add(Cost("", 0), chosen) },
                        )
                    }
                },
            ) { padding ->
                Box(Modifier.padding(padding).consumeWindowInsets(padding).fillMaxSize()) {
                    Column(
                        Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Result(comparison)
                        Days(comparison.days) { change(comparison.copy(days = it)) }
                        comparison.ways.forEachIndexed { i, way ->
                            WayCard(
                                way, comparison.days, isChosen = i == chosen, openCost, board, i,
                                normalDay = normalDay.takeIf { i == 0 }, mayScroll = before.isNotEmpty() || openCost != 0,
                                onChoose = { feel(Touch.PICK); chosen = i },
                                onOpenCost = { openCost = if (openCost == it) 0 else it; chosen = i },
                                onChange = { new -> changeWay(i) { new } },
                                onRemoveCost = { cost -> feel(Touch.UNPICK); changeWay(i, isStep = true) { it.copy(costs = it.costs - cost) } },
                                onDrop = { cost, place ->
                                    when (place) {
                                        Bin -> { feel(Touch.UNPICK); changeWay(i, isStep = true) { it.copy(costs = it.costs - cost) } }
                                        i -> Unit
                                        else -> add(cost, place)
                                    }
                                },
                                onNormalDay = { feel(Touch.PICK); normalDay?.let { day -> changeWay(i, isStep = true) { it.copy(costs = day.costs.mapIndexed { at, cost -> cost.copy(id = comparison.nextId() + at) }) } } },
                                onCopy = {
                                    feel(Touch.PICK)
                                    var id = comparison.nextId()
                                    val copy = Way(newName(comparison.ways), way.costs.map { it.copy(id = id++) })
                                    chosen = comparison.ways.size
                                    change(comparison.copy(ways = comparison.ways + copy), isStep = true)
                                },
                                onRemove = if (comparison.ways.size < 2) null else ({ feel(Touch.DELETE); change(comparison.copy(ways = comparison.ways.filterIndexed { at, _ -> at != i }), isStep = true) }),
                            )
                        }
                        TextButton(onClick = {
                            chosen = comparison.ways.size
                            change(comparison.copy(ways = comparison.ways + Way(newName(comparison.ways))), isStep = true)
                        }) {
                            Icon(painterResource(R.drawable.ic_add), null)
                            Text("Add another way", Modifier.padding(start = 8.dp))
                        }
                    }
                    AnimatedVisibility(board.held != null, Modifier.fillMaxSize(), fadeIn(tween(120)), fadeOut(tween(120))) { Places(comparison, board) }
                }
            }
            Dragged(board)
        }
    }
    if (asksDelete) AlertDialog(
        modifier = Modifier.feelsTaps(),
        onDismissRequest = { asksDelete = false },
        title = { Text("Delete this?") },
        text = { Text("The comparison is removed. Your entries stay as they are.") },
        confirmButton = { TextButton(onClick = { feel(Touch.DELETE); onDelete(comparison); onClose() }) { Text("Delete", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = { asksDelete = false }) { Text("Keep") } },
    )
}

val Way.title get() = name.ifBlank { "No name" }

private fun newName(ways: List<Way>) = generateSequence(1) { it + 1 }.map { if (it == 1) "New way" else "New way $it" }.first { name -> ways.none { it.name == name } }

/** While something is dragged, every place it can go is on the screen at once, so nothing has to be scrolled to. */
@Composable
private fun Places(comparison: Comparison, board: DragBoard) = Column(
    Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
) {
    val places = comparison.ways.mapIndexed { i, way -> Triple<Any, String, String>(i, way.title, formatRupees(way.aMonth(comparison.days)) + " a month") } +
        Triple(NewWay, "Another way", "Starts a new one") +
        // Remembered while it fades away, when nothing is held any more.
        if (board.from != null) listOf(Triple(Bin, "Remove", "")) else emptyList()
    places.forEach { (key, title, detail) ->
        val isOver = board.over == key
        val scale by animateFloatAsState(if (isOver) 1.02f else 1f)
        Surface(
            Modifier.fillMaxWidth().weight(1f).dropPlace(board, key).graphicsLayer { scaleX = scale; scaleY = scale },
            shape = MaterialTheme.shapes.large,
            color = if (isOver) moneyColors.action else if (key is Int) MaterialTheme.colorScheme.surfaceContainerLowest else MaterialTheme.colorScheme.surfaceVariant,
            contentColor = if (isOver) moneyColors.onAction else MaterialTheme.colorScheme.onSurface,
        ) {
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                if (detail.isNotEmpty()) Text(detail, style = MaterialTheme.typography.bodyMedium.tabular, maxLines = 1)
            }
        }
    }
}

/** Which way costs least, and the ways as bars. */
@Composable
private fun Result(comparison: Comparison) = Surface(
    Modifier.fillMaxWidth(), color = moneyColors.hero, contentColor = moneyColors.onHero, shape = RoundedCornerShape(24.dp),
) {
    val verdict = comparison.verdict()
    val totals = comparison.ways.map { it.aMonth(comparison.days) }
    val most = totals.max()
    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(Modifier.semantics(mergeDescendants = true) {}) {
            when {
                verdict == null && most == 0L -> Text("Add what each way costs, and the cheaper one shows up here.", style = MaterialTheme.typography.bodyLarge)
                verdict == null -> {
                    Text("${comparison.ways[totals.indexOf(most)].title} costs", style = MaterialTheme.typography.bodyLarge)
                    BigAmount(most, MaterialTheme.typography.displaySmall, quiet = moneyColors.onHeroQuiet)
                    Text("a month. Add what another way costs to compare.", style = MaterialTheme.typography.bodyMedium, color = moneyColors.onHeroQuiet)
                }
                verdict.cents == 0L -> Text("${verdict.cheapest.title} and ${verdict.other.title} cost the same", style = MaterialTheme.typography.titleMedium)
                else -> {
                    Text(if (verdict.isFirst) "${verdict.cheapest.title} is cheapest, by" else "${verdict.cheapest.title} saves you", style = MaterialTheme.typography.bodyLarge)
                    BigAmount(verdict.cents, MaterialTheme.typography.displaySmall, quiet = moneyColors.onHeroQuiet)
                    Text("a month, or ${formatRupees(verdict.cents * 12)} a year, compared to ${verdict.other.title}", style = MaterialTheme.typography.bodyMedium, color = moneyColors.onHeroQuiet)
                }
            }
        }
        if (verdict != null) comparison.ways.forEachIndexed { i, way ->
            if (totals[i] > 0) Column(Modifier.semantics(mergeDescendants = true) {}) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(way.title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Text(formatRupees(totals[i]), style = MaterialTheme.typography.bodyMedium.tabular)
                }
                val part by animateFloatAsState((totals[i].toDouble() / most).toFloat())
                Meter(part, if (way === verdict.cheapest) moneyColors.onHeroBar else moneyColors.onHeroQuiet, track = moneyColors.onHero.copy(alpha = 0.12f))
            }
        }
    }
}

@Composable
private fun Days(days: Int, onChange: (Int) -> Unit) = Panel {
    Column(Modifier.padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 6.dp)) {
        Stepper("Days a month", days, 1..31, onChange = onChange)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(WORKDAYS_A_MONTH to "$WORKDAYS_A_MONTH workdays", DAYS_A_MONTH to "All $DAYS_A_MONTH days").forEach { (number, label) -> Chip(label, days == number) { onChange(number) } }
        }
    }
}

@Composable
private fun WayCard(
    way: Way, days: Int, isChosen: Boolean, openCost: Int, board: DragBoard, number: Int,
    normalDay: NormalDay?,
    /** False until something was touched, so that the page opens at its top. */
    mayScroll: Boolean,
    onChoose: () -> Unit,
    onOpenCost: (Int) -> Unit,
    onChange: (Way) -> Unit,
    onRemoveCost: (Cost) -> Unit,
    onDrop: (Cost, Any) -> Unit,
    onNormalDay: () -> Unit,
    onCopy: () -> Unit,
    onRemove: (() -> Unit)?,
) = Surface(
    Modifier.fillMaxWidth().staysInView(isChosen && mayScroll, way.costs.size, openCost), color = MaterialTheme.colorScheme.surfaceContainerLowest, shape = MaterialTheme.shapes.large,
    border = if (isChosen) BorderStroke(2.dp, moneyColors.action) else null,
) {
    Column {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(onClickLabel = "Add to this way", onClick = onChoose).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.weight(1f, fill = false).onFocusChanged { if (it.hasFocus && !isChosen) onChoose() }) {
                    QuietField(way.name, "Name of this way", MaterialTheme.typography.titleMedium, Modifier.width(IntrinsicSize.Min)) { onChange(way.copy(name = it)) }
                }
                Icon(painterResource(R.drawable.ic_edit), null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(formatRupees(way.aMonth(days)), style = MaterialTheme.typography.titleMedium.tabular)
        }
        way.costs.forEach { cost ->
            key(cost.id) {
                val value = Value(cost.name, cost.cents, Category.TRANSPORT, cost.every, cost.petrol != null)
                CostRow(
                    cost, days, isOpen = openCost == cost.id, onOpen = { onOpenCost(cost.id) },
                    onChange = { new -> onChange(way.copy(costs = way.costs.map { if (it.id == new.id) new else it })) },
                    onRemove = { onRemoveCost(cost) },
                    drag = Modifier.holdToDrag(board, value, from = number) { onDrop(cost, it) },
                )
            }
        }
        if (way.costs.isEmpty()) {
            Text(
                "Tap a value below, or drag it here", Modifier.padding(horizontal = 16.dp).padding(bottom = 12.dp),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (normalDay != null) TextButton(onClick = onNormalDay, Modifier.padding(horizontal = 4.dp)) { Text("Use my normal day, ${formatRupees(normalDay.cents)}") }
        }
        if (isChosen && (way.costs.isNotEmpty() || onRemove != null)) Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            if (way.costs.isNotEmpty()) TextButton(onClick = onCopy) { Text("Copy this way") }
            if (onRemove != null) TextButton(onClick = onRemove) { Text("Remove way") }
        }
    }
}

/** Until a row has unfolded its fields; before that it is too small to scroll to. */
private const val ROW_OPENS_MS = 260L

/** Scrolls to the way that something was just added to, or opened in. */
@Composable
private fun Modifier.staysInView(isOn: Boolean, vararg changes: Any): Modifier {
    val view = remember { BringIntoViewRequester() }
    LaunchedEffect(isOn, *changes) {
        if (isOn) {
            delay(ROW_OPENS_MS)
            view.bringIntoView()
        }
    }
    return bringIntoViewRequester(view)
}

/** A name that can be typed over right where it stands. */
@Composable
private fun QuietField(text: String, label: String, style: TextStyle, modifier: Modifier = Modifier.fillMaxWidth(), onChange: (String) -> Unit) {
    val focus = LocalFocusManager.current
    BasicTextField(
        text, { onChange(it.replace("\n", " ").take(30)) }, modifier.semantics { contentDescription = label },
        textStyle = style.copy(color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold), singleLine = true,
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done), keyboardActions = KeyboardActions { focus.clearFocus() },
        decorationBox = { field ->
            if (text.isEmpty()) Text("Name", style = style, color = MaterialTheme.colorScheme.onSurfaceVariant)
            field()
        },
    )
}
