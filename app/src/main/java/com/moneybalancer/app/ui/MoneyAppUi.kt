package com.moneybalancer.app.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.moneybalancer.app.Added
import com.moneybalancer.app.MoneyActions
import com.moneybalancer.app.R
import com.moneybalancer.app.Scan
import com.moneybalancer.app.UiState
import com.moneybalancer.app.logic.BudgetState
import com.moneybalancer.app.logic.formatRupees
import com.moneybalancer.app.logic.quickAdd
import com.moneybalancer.app.logic.tripName
import com.moneybalancer.app.model.Category
import com.moneybalancer.app.model.Routine
import com.moneybalancer.app.model.Txn
import com.moneybalancer.app.model.TxnType
import com.moneybalancer.app.settings.AppSettings
import com.moneybalancer.app.ui.analyzer.AnalyzerScreen
import com.moneybalancer.app.ui.bar.BAR
import com.moneybalancer.app.ui.bar.TabBar
import com.moneybalancer.app.ui.bar.TabItem
import com.moneybalancer.app.ui.bar.behindGlass
import com.moneybalancer.app.ui.bar.rememberBackdrop
import com.moneybalancer.app.ui.budgets.BudgetScreen
import com.moneybalancer.app.ui.components.MonthSwitcher
import com.moneybalancer.app.ui.components.SettingsButton
import com.moneybalancer.app.ui.entry.EntryScreen
import com.moneybalancer.app.ui.feel.LocalFeel
import com.moneybalancer.app.ui.feel.Touch
import com.moneybalancer.app.ui.home.HomeScreen
import com.moneybalancer.app.ui.home.QuickPanel
import com.moneybalancer.app.ui.home.SetupCard
import com.moneybalancer.app.ui.home.Suggestions
import com.moneybalancer.app.ui.motion.ADD_KEY
import com.moneybalancer.app.ui.motion.ADD_KOKO_KEY
import com.moneybalancer.app.ui.motion.ADD_ROUTINE_KEY
import com.moneybalancer.app.ui.motion.SCAN_KEY
import com.moneybalancer.app.ui.motion.SETTINGS_KEY
import com.moneybalancer.app.ui.motion.StretchingPages
import com.moneybalancer.app.ui.motion.TilesOnlyWhen
import com.moneybalancer.app.ui.motion.entryKey
import com.moneybalancer.app.ui.motion.kokoKey
import com.moneybalancer.app.ui.motion.opensFrom
import com.moneybalancer.app.ui.motion.opensPage
import com.moneybalancer.app.ui.motion.routineKey
import com.moneybalancer.app.ui.routines.KokoPage
import com.moneybalancer.app.ui.routines.RoutinePage
import com.moneybalancer.app.ui.routines.RoutinesScreen
import com.moneybalancer.app.ui.scan.CameraScreen
import com.moneybalancer.app.ui.scan.ReadingDialog
import com.moneybalancer.app.ui.scan.ScanFailedDialog
import com.moneybalancer.app.ui.settings.SettingsScreen
import com.moneybalancer.app.ui.theme.moneyColors
import com.moneybalancer.app.ui.voice.VoiceSheet
import java.io.Serializable
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class Tab(val label: String, val icon: Int) {
    HOME("Home", R.drawable.ic_home),
    ROUTINES("Routines", R.drawable.ic_event_repeat),
    ANALYZER("Analyzer", R.drawable.ic_bubble_chart),
    BUDGETS("Budgets", R.drawable.ic_savings),
}

private enum class Kind { TABS, ENTRY, CAMERA, SETTINGS, ROUTINE, KOKO }

/** One page of the app. Serializable, so the open one survives a restart. */
private data class Page(
    val kind: Kind,
    /** The key of the tile it stretches out of. */
    val from: String = "",
    /** The entry, routine or Koko buy being changed; null while adding one. */
    val editId: Long? = null,
    /** What a new one starts with: something said, or the name on a quick button. */
    val text: String = "",
    val category: Category? = null,
    val cents: Long = 0,
    val date: LocalDate? = null,
    /** Tells one new entry from the next, so each starts with empty fields. */
    val number: Int = 0,
) : Serializable

private val Home = Page(Kind.TABS)
private const val BUILD_AHEAD_MS = 600L

@Composable
fun MoneyAppUi(
    state: UiState,
    scan: Scan,
    added: Added?,
    settings: AppSettings,
    actions: MoneyActions,
    /** What it was opened for, such as a new entry from the reminder. */
    asked: Ask? = null,
    onAskHandled: () -> Unit = {},
    /** A picture sent here from another app: a bill, or a Koko screenshot. */
    sharedPicture: Uri? = null,
    onPictureHandled: () -> Unit = {},
) {
    val tabs = rememberPagerState { Tab.entries.size }
    val scope = rememberCoroutineScope()
    val feel = LocalFeel.current
    var page by rememberSaveable { mutableStateOf(Home) }
    var pagesOpened by rememberSaveable { mutableIntStateOf(0) }
    var isListening by rememberSaveable { mutableStateOf(false) }

    fun open(to: Page) { page = to.copy(number = ++pagesOpened) }
    fun addEntry(text: String = "", category: Category? = null) = open(Page(Kind.ENTRY, ADD_KEY, text = text, category = category))
    LaunchedEffect(scan) {
        when (scan) {
            is Scan.Read -> { feel(Touch.READ); if (page.kind != Kind.ENTRY) addEntry() }
            is Scan.Koko -> { feel(Touch.READ); if (page.kind != Kind.KOKO || page.editId != null) open(Page(Kind.KOKO, ADD_KOKO_KEY)) }
            is Scan.Failed, Scan.NoText -> feel(Touch.ERROR)
            else -> Unit
        }
    }
    LaunchedEffect(sharedPicture) {
        if (sharedPicture != null) {
            actions.readBill(sharedPicture)
            onPictureHandled()
        }
    }
    LaunchedEffect(asked) {
        when (asked) {
            // An entry that is being typed stays.
            Ask.Add -> if (page.kind != Kind.ENTRY) addEntry()
            Ask.Scan -> if (page.kind != Kind.CAMERA) open(Page(Kind.CAMERA, SCAN_KEY))
            Ask.Speak -> isListening = true
            Ask.ShowUpdate -> if (page.kind != Kind.SETTINGS) open(Page(Kind.SETTINGS, SETTINGS_KEY))
            is Ask.Fill -> settings.quickButtons.find { it.name == asked.button }?.let {
                addEntry(quickAdd(it, LocalDateTime.now(), state.txns).note, it.category)
            }
            null -> return@LaunchedEffect
        }
        onAskHandled()
    }

    StretchingPages(page, home = Home) { shown ->
        // Closing can arrive twice, from a tap and a pull; only the page in front may close.
        fun close() {
            if (page == shown) page = Home
        }
        val background = if (shown.kind == Kind.CAMERA) moneyColors.hero else MaterialTheme.colorScheme.background
        val opened = Modifier.opensFrom(shown.from, background)
        when (shown.kind) {
            Kind.CAMERA -> Box(opened) {
                CameraScreen(photoFile = actions::photoFile, onPhoto = { close(); actions.readBill(it) }, onClose = { close() })
            }
            Kind.SETTINGS -> Box(opened) { SettingsScreen(settings, actions, onClose = { close() }) }
            Kind.ROUTINE -> Box(opened) {
                val routine = remember {
                    state.routines.find { it.id == shown.editId } ?: Routine(
                        0, shown.text, shown.cents, shown.category ?: Category.BILLS, shown.date ?: state.today.plusDays(1),
                    )
                }
                RoutinePage(
                    routine, actions::suggest, onSave = { actions.save(it); close() }, onDelete = { actions.delete(it); close() },
                    onClose = { close() }, startCategory = if (routine.id > 0) routine.category else shown.category,
                )
            }
            Kind.KOKO -> Box(opened) {
                val rounds = remember { state.rounds.filter { it.purchase == shown.editId }.sortedBy { it.number } }
                KokoPage(
                    rounds, actions::suggest, onSave = { actions.saveKoko(it); close() }, onDelete = { actions.deleteKoko(it); close() },
                    onClose = { close() }, shot = (scan as? Scan.Koko)?.shot?.takeIf { shown.editId == null },
                    onShotUsed = actions::endScan, onScreenshot = { actions.readBill(it, isKoko = true) },
                )
            }
            Kind.ENTRY -> {
                // Held on to while the page shrinks away, after the entry or the bill itself is gone.
                val existing = remember { shown.editId?.let { id -> state.txns.find { it.id == id } } }
                val receipt = remember { (scan as? Scan.Read)?.receipt?.takeIf { shown.editId == null } }
                fun closeEntry() {
                    close()
                    actions.endScan()
                }
                if (shown.editId != null && existing == null) {
                    LaunchedEffect(Unit) { close() }
                } else {
                    Box(opened) {
                        EntryScreen(
                            existing = existing,
                            receipt = receipt,
                            twin = receipt?.let { bill ->
                                state.txns.find { it.amountCents == bill.cents && it.date == bill.date && it.category.type == TxnType.EXPENSE }
                            },
                            startText = shown.text,
                            startCategory = shown.category,
                            month = state.month,
                            suggest = actions::suggest,
                            tripName = { tripName("Bus", it, state.txns) },
                            onScan = { open(Page(Kind.CAMERA, SCAN_KEY)) },
                            onSpeak = { isListening = true },
                            onSave = {
                                feel(Touch.SAVED)
                                actions.save(it)
                                closeEntry()
                            },
                            onDelete = { feel(Touch.DELETE); actions.delete(it); closeEntry() },
                            onClose = { closeEntry() },
                        )
                    }
                }
            }
            Kind.TABS -> {
                BackHandler(enabled = page == Home && tabs.currentPage != Tab.HOME.ordinal) {
                    scope.launch { tabs.animateScrollToPage(Tab.HOME.ordinal) }
                }
                Tabs(state, tabs, settings, added, actions, onAdd = { text, category -> addEntry(text, category) }, onSpeak = { isListening = true }) { open(it) }
            }
        }
    }

    if (isListening) {
        VoiceSheet(
            onText = { isListening = false; addEntry(it) },
            onDismiss = { isListening = false; if (page.kind != Kind.ENTRY) addEntry() },
        )
    }
    when (scan) {
        Scan.Reading -> ReadingDialog(isKoko = page.kind == Kind.KOKO, onCancel = actions::endScan)
        is Scan.Failed, Scan.NoText -> ScanFailedDialog(
            reason = (scan as? Scan.Failed)?.reason,
            isKoko = page.kind == Kind.KOKO,
            onRetry = { actions.endScan(); if (page.kind != Kind.KOKO) open(Page(Kind.CAMERA, SCAN_KEY)) },
            onType = { actions.endScan(); if (page.kind != Kind.KOKO) addEntry() },
            onDismiss = actions::endScan,
        )
        else -> Unit
    }
}

@Composable
private fun Tabs(
    state: UiState,
    tabs: PagerState,
    settings: AppSettings,
    added: Added?,
    actions: MoneyActions,
    onAdd: (String, Category?) -> Unit,
    onSpeak: () -> Unit,
    onOpen: (Page) -> Unit,
) {
    val feel = LocalFeel.current
    val messages = remember { SnackbarHostState() }
    val backdrop = rememberBackdrop()
    // The other tabs are built once Home stands, so the first swipe to them is as smooth as the next.
    var buildsAhead by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(BUILD_AHEAD_MS); buildsAhead = true }
    LaunchedEffect(added) {
        if (added == null) return@LaunchedEffect
        if (added.limit != BudgetState.OK) feel(Touch.LIMIT)
        val answer = messages.showSnackbar(messageFor(added), "Undo", duration = SnackbarDuration.Short)
        if (answer == SnackbarResult.ActionPerformed) added.txns.forEach(actions::delete)
        actions.addedSeen()
    }
    fun openEntry(txn: Txn) = onOpen(Page(Kind.ENTRY, entryKey(txn.id), txn.id))
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().behindGlass(backdrop).statusBarsPadding()) {
            // The old title is gone before the new one comes, since they'd lie on top of each other.
            AnimatedContent(Tab.entries[tabs.targetPage], transitionSpec = { fadeIn(tween(140, 90)) togetherWith fadeOut(tween(90)) }) { tab ->
                val onSettings = { onOpen(Page(Kind.SETTINGS, SETTINGS_KEY)) }
                if (tab == Tab.HOME || tab == Tab.BUDGETS) MonthSwitcher(state.month, actions::showMonth, onSettings) else TabTitle(tab.label, onSettings)
            }
            HorizontalPager(tabs, Modifier.weight(1f), beyondViewportPageCount = if (buildsAhead) Tab.entries.size - 1 else 0, key = { Tab.entries[it] }) { index ->
                val isInFront = remember(index) { { tabs.currentPage == index } }
                TilesOnlyWhen(isInFront) { when (Tab.entries[index]) {
                    Tab.HOME -> HomeScreen(
                        state, onOpen = ::openEntry,
                        quick = {
                            QuickPanel(
                                settings.quickButtons, state.txns,
                                onScan = { onOpen(Page(Kind.CAMERA, SCAN_KEY)) }, onSpeak = onSpeak,
                                onAdd = { feel(Touch.SAVED); actions.save(it) },
                                onFill = { onAdd(it.note, it.button.category) },
                                onButtons = settings::chooseButtons,
                            )
                        },
                        notice = {
                            Suggestions(
                                state, settings.notRoutines, actions::entryOf,
                                onAddMessage = { feel(Touch.SAVED); actions.add(it) },
                                onIgnoreMessage = { feel(Touch.UNPICK); actions.ignore(it) },
                                onAddTrips = { feel(Touch.SAVED); actions.saveAll(it) },
                                onRoutine = { onOpen(Page(Kind.ROUTINE, text = it.name, category = it.category, cents = it.amountCents, date = it.nextDate)) },
                                onNotARoutine = { settings.notARoutine(it.name) },
                            )
                            SetupCard(settings)
                        },
                    )
                    Tab.ROUTINES -> RoutinesScreen(
                        state,
                        onOpenRoutine = { onOpen(Page(Kind.ROUTINE, routineKey(it.id), it.id)) },
                        onNewRoutine = { name, category -> onOpen(Page(Kind.ROUTINE, ADD_ROUTINE_KEY, text = name, category = category)) },
                        onOpenKoko = { onOpen(Page(Kind.KOKO, kokoKey(it), it)) },
                        onNewKoko = { onOpen(Page(Kind.KOKO, ADD_KOKO_KEY)) },
                    )
                    Tab.ANALYZER -> AnalyzerScreen(state, settings.plan, settings::keepPlan, actions::usePlan, ::openEntry)
                    Tab.BUDGETS -> BudgetScreen(state, actions::setBudget)
                } }
            }
        }
        Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp)) {
            SnackbarHost(messages)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TabBar(Tab.entries.map { TabItem(it.label, it.icon) }, tabs, backdrop, Modifier.weight(1f))
                AddButton { feel(Touch.TAP); onAdd("", null) }
            }
        }
    }
}

private fun messageFor(added: Added): String {
    val first = added.txns.first()
    val what = if (added.txns.size > 1) "${added.txns.size} entries added, ${formatRupees(added.txns.sumOf { it.amountCents })}"
    else "${formatRupees(first.amountCents)} saved, ${first.note.ifBlank { first.category.label }}"
    return what + when (added.limit) {
        BudgetState.OK -> ""
        BudgetState.NEAR -> ". ${first.category.label} is close to its limit."
        BudgetState.OVER -> ". ${first.category.label} is over its limit."
    }
}

@Composable
private fun TabTitle(title: String, onSettings: () -> Unit) = Row(
    Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically,
) {
    Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
    SettingsButton(onSettings)
}

/** The main thing the app does. */
@Composable
private fun AddButton(onClick: () -> Unit) = Surface(
    onClick = onClick,
    modifier = Modifier.size(BAR).opensPage(ADD_KEY, CircleShape),
    color = moneyColors.action, contentColor = moneyColors.onAction, shape = CircleShape,
) {
    Box(contentAlignment = Alignment.Center) { Icon(painterResource(R.drawable.ic_add), "Add entry", Modifier.size(28.dp)) }
}
