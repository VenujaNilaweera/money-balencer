package com.moneybalancer.app.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.unit.dp
import com.moneybalancer.app.R
import com.moneybalancer.app.Scan
import com.moneybalancer.app.UiState
import com.moneybalancer.app.logic.Receipt
import com.moneybalancer.app.logic.formatRupees
import com.moneybalancer.app.model.Category
import com.moneybalancer.app.model.Txn
import com.moneybalancer.app.model.TxnType
import com.moneybalancer.app.settings.AppSettings
import com.moneybalancer.app.sorter.Suggestion
import com.moneybalancer.app.ui.budgets.BudgetScreen
import com.moneybalancer.app.ui.components.MonthSwitcher
import com.moneybalancer.app.ui.components.monthName
import com.moneybalancer.app.ui.entry.EntryScreen
import com.moneybalancer.app.ui.home.HomeScreen
import com.moneybalancer.app.ui.home.SetupCard
import com.moneybalancer.app.ui.motion.ADD_KEY
import com.moneybalancer.app.ui.motion.SCAN_KEY
import com.moneybalancer.app.ui.motion.SETTINGS_KEY
import com.moneybalancer.app.ui.motion.StretchingPages
import com.moneybalancer.app.ui.motion.entryKey
import com.moneybalancer.app.ui.motion.opensFrom
import com.moneybalancer.app.ui.motion.opensPage
import com.moneybalancer.app.ui.scan.CameraScreen
import com.moneybalancer.app.ui.scan.ReadingDialog
import com.moneybalancer.app.ui.scan.ScanFailedDialog
import com.moneybalancer.app.ui.settings.SettingsScreen
import com.moneybalancer.app.ui.summary.SummaryScreen
import com.moneybalancer.app.ui.theme.moneyColors
import com.moneybalancer.app.ui.voice.VoiceSheet
import java.io.File
import java.io.Serializable
import java.time.YearMonth
import kotlinx.coroutines.launch

private enum class Tab(val label: String, val icon: Int) {
    HOME("Home", R.drawable.ic_home),
    BUDGETS("Budgets", R.drawable.ic_savings),
    SUMMARY("Summary", R.drawable.ic_bar_chart),
}

private enum class Kind { TABS, ENTRY, CAMERA, SETTINGS }

/** One page of the app. Serializable, so the open one survives a restart. */
private data class Page(
    val kind: Kind,
    /** The key of the tile it stretches out of. */
    val from: String = "",
    /** The entry being edited; null while adding one. */
    val editId: Long? = null,
    /** What was said, to start a new entry with. */
    val spoken: String = "",
    /** Tells one new entry from the next, so each starts with empty fields. */
    val number: Int = 0,
) : Serializable

private val Home = Page(Kind.TABS)

@Composable
fun MoneyAppUi(
    state: UiState,
    scan: Scan,
    added: Txn?,
    settings: AppSettings,
    suggest: suspend (String, TxnType?, Receipt?) -> Suggestion,
    photoFile: () -> File,
    /** Opened from the reminder: go straight to a new entry. */
    addRequested: Boolean,
    onAddHandled: () -> Unit,
    onPhoto: (Uri) -> Unit,
    onEndScan: () -> Unit,
    onAddedSeen: () -> Unit,
    onMonth: (YearMonth) -> Unit,
    onSave: (Txn) -> Unit,
    onDelete: (Txn) -> Unit,
    onSetBudget: (Category, Long?) -> Unit,
) {
    val tabs = rememberPagerState { Tab.entries.size }
    val scope = rememberCoroutineScope()
    var page by rememberSaveable { mutableStateOf(Home) }
    var pagesOpened by rememberSaveable { mutableIntStateOf(0) }
    var isListening by rememberSaveable { mutableStateOf(false) }

    fun open(kind: Kind, from: String, editId: Long? = null, spoken: String = "") {
        page = Page(kind, from, editId, spoken, ++pagesOpened)
    }
    fun addEntry(spoken: String = "") = open(Kind.ENTRY, ADD_KEY, spoken = spoken)
    LaunchedEffect(scan) { if (scan is Scan.Read && page.kind != Kind.ENTRY) addEntry() }
    LaunchedEffect(addRequested) {
        if (addRequested) {
            if (page.kind != Kind.ENTRY) addEntry()
            onAddHandled()
        }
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
                CameraScreen(photoFile = photoFile, onPhoto = { close(); onPhoto(it) }, onClose = { close() })
            }
            Kind.SETTINGS -> Box(opened) { SettingsScreen(settings, onClose = { close() }) }
            Kind.ENTRY -> {
                // Held on to while the page shrinks away, after the entry or the bill itself is gone.
                val existing = remember { shown.editId?.let { id -> state.txns.find { it.id == id } } }
                val receipt = remember { (scan as? Scan.Read)?.receipt?.takeIf { shown.editId == null } }
                fun closeEntry() {
                    close()
                    onEndScan()
                }
                if (shown.editId != null && existing == null) {
                    LaunchedEffect(Unit) { close() }
                } else {
                    Box(opened) {
                        EntryScreen(
                            existing = existing,
                            receipt = receipt,
                            startText = shown.spoken,
                            month = state.month,
                            suggest = suggest,
                            onScan = { open(Kind.CAMERA, SCAN_KEY) },
                            onSpeak = { isListening = true },
                            onSave = {
                                onSave(it)
                                scope.launch { tabs.scrollToPage(Tab.HOME.ordinal) }
                                closeEntry()
                            },
                            onDelete = { onDelete(it); closeEntry() },
                            onClose = { closeEntry() },
                        )
                    }
                }
            }
            Kind.TABS -> {
                BackHandler(enabled = page == Home && tabs.currentPage != Tab.HOME.ordinal) {
                    scope.launch { tabs.animateScrollToPage(Tab.HOME.ordinal) }
                }
                Tabs(
                    state = state,
                    tabs = tabs,
                    settings = settings,
                    added = added,
                    onUndo = onDelete,
                    onAddedSeen = onAddedSeen,
                    onMonth = onMonth,
                    onSettings = { open(Kind.SETTINGS, SETTINGS_KEY) },
                    onAdd = { addEntry() },
                    onSpeak = { isListening = true },
                    onScan = { open(Kind.CAMERA, SCAN_KEY) },
                    onOpen = { open(Kind.ENTRY, entryKey(it.id), editId = it.id) },
                    onSetBudget = onSetBudget,
                )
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
        Scan.Reading -> ReadingDialog(onCancel = onEndScan)
        Scan.Failed -> ScanFailedDialog(
            onRetry = { onEndScan(); open(Kind.CAMERA, SCAN_KEY) },
            onType = { onEndScan(); addEntry() },
            onDismiss = onEndScan,
        )
        else -> Unit
    }
}

@Composable
private fun Tabs(
    state: UiState,
    tabs: PagerState,
    settings: AppSettings,
    added: Txn?,
    onUndo: (Txn) -> Unit,
    onAddedSeen: () -> Unit,
    onMonth: (YearMonth) -> Unit,
    onSettings: () -> Unit,
    onAdd: () -> Unit,
    onSpeak: () -> Unit,
    onScan: () -> Unit,
    onOpen: (Txn) -> Unit,
    onSetBudget: (Category, Long?) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val messages = remember { SnackbarHostState() }
    LaunchedEffect(added) {
        if (added == null) return@LaunchedEffect
        val answer = messages.showSnackbar(
            "${formatRupees(added.amountCents)} saved in ${added.category.label}", "Undo", duration = SnackbarDuration.Short,
        )
        if (answer == SnackbarResult.ActionPerformed) onUndo(added)
        onAddedSeen()
    }
    Scaffold(
        snackbarHost = { SnackbarHost(messages) },
        topBar = {
            Column(Modifier.statusBarsPadding()) { MonthSwitcher(state.month, onMonth, onSettings) }
        },
        bottomBar = {
            Column {
                AnimatedVisibility(
                    visible = tabs.targetPage == Tab.HOME.ordinal,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut(),
                ) { AddBar(state.month, onAdd, onSpeak, onScan) }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                    tonalElevation = 0.dp,
                ) {
                    Tab.entries.forEach {
                        NavigationBarItem(
                            selected = tabs.targetPage == it.ordinal,
                            onClick = { scope.launch { tabs.animateScrollToPage(it.ordinal) } },
                            icon = { Icon(painterResource(it.icon), contentDescription = null) },
                            label = { Text(it.label) },
                            colors = NavigationBarItemDefaults.colors(
                                indicatorColor = moneyColors.hero,
                                selectedIconColor = moneyColors.onHero,
                                selectedTextColor = MaterialTheme.colorScheme.onSurface,
                            ),
                        )
                    }
                }
            }
        },
    ) { padding ->
        HorizontalPager(tabs, Modifier.padding(padding), key = { Tab.entries[it] }) { index ->
            when (Tab.entries[index]) {
                Tab.HOME -> HomeScreen(state, onOpen) { SetupCard(settings) }
                Tab.BUDGETS -> BudgetScreen(state, onSetBudget)
                Tab.SUMMARY -> SummaryScreen(state)
            }
        }
    }
}

/** The main thing the app does: one big button to add an entry, with voice and camera on its end. */
@Composable
private fun AddBar(month: YearMonth, onAdd: () -> Unit, onSpeak: () -> Unit, onScan: () -> Unit) {
    val colours = MaterialTheme.colorScheme
    Surface(
        onClick = onAdd,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)
            .opensPage(ADD_KEY, MaterialTheme.shapes.large),
        color = colours.primary,
        contentColor = colours.onPrimary,
        shape = MaterialTheme.shapes.large,
    ) {
        Row(
            Modifier.heightIn(min = 64.dp).padding(start = 20.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(painterResource(R.drawable.ic_add), contentDescription = null)
            Text(
                if (month == YearMonth.now()) "Add entry" else "Add to ${monthName(month)}",
                Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
            )
            BarButton(R.drawable.ic_mic, "Say an entry", Modifier, onSpeak)
            BarButton(
                R.drawable.ic_photo_camera, "Scan a bill",
                Modifier.opensPage(SCAN_KEY, MaterialTheme.shapes.medium), onScan,
            )
        }
    }
}

@Composable
private fun BarButton(icon: Int, label: String, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = modifier.size(48.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        shape = MaterialTheme.shapes.medium,
    ) { Icon(painterResource(icon), label, Modifier.padding(12.dp)) }
}
