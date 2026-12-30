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
import androidx.compose.runtime.produceState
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
import com.moneybalancer.app.logic.DAYS_A_MONTH
import com.moneybalancer.app.logic.formatRupees
import com.moneybalancer.app.logic.lastPetrol
import com.moneybalancer.app.logic.normalDay
import com.moneybalancer.app.logic.quickAdd
import com.moneybalancer.app.logic.tripName
import com.moneybalancer.app.logic.usualKey
import com.moneybalancer.app.logic.usualToday
import com.moneybalancer.app.logic.yourValues
import com.moneybalancer.app.model.BankMessage
import com.moneybalancer.app.model.Category
import com.moneybalancer.app.model.Comparison
import com.moneybalancer.app.model.Draft
import com.moneybalancer.app.model.Guess
import com.moneybalancer.app.model.Routine
import com.moneybalancer.app.model.Txn
import com.moneybalancer.app.model.TxnType
import com.moneybalancer.app.model.Warning
import com.moneybalancer.app.model.Way
import com.moneybalancer.app.model.title
import com.moneybalancer.app.settings.AppSettings
import com.moneybalancer.app.ui.accounts.AccountForm
import com.moneybalancer.app.ui.accounts.AccountPage
import com.moneybalancer.app.ui.analyzer.AnalyzerScreen
import com.moneybalancer.app.ui.bar.BAR
import com.moneybalancer.app.ui.bar.TabBar
import com.moneybalancer.app.ui.bar.TabItem
import com.moneybalancer.app.ui.bar.behindGlass
import com.moneybalancer.app.ui.bar.rememberBackdrop
import com.moneybalancer.app.ui.budgets.BudgetScreen
import com.moneybalancer.app.ui.calculator.CalculatorScreen
import com.moneybalancer.app.ui.calculator.ComparePage
import com.moneybalancer.app.ui.components.MonthSwitcher
import com.moneybalancer.app.ui.components.SettingsButton
import com.moneybalancer.app.ui.entry.EntryScreen
import com.moneybalancer.app.ui.feel.LocalFeel
import com.moneybalancer.app.ui.feel.Touch
import com.moneybalancer.app.ui.home.HomeScreen
import com.moneybalancer.app.ui.home.NotMineDialog
import com.moneybalancer.app.ui.home.QuickPanel
import com.moneybalancer.app.ui.home.SetupCard
import com.moneybalancer.app.ui.home.Suggestions
import com.moneybalancer.app.ui.home.Waiting
import com.moneybalancer.app.ui.home.WaitingAnswers
import com.moneybalancer.app.ui.home.WaitingSheet
import com.moneybalancer.app.ui.motion.ADD_KEY
import com.moneybalancer.app.ui.motion.ADD_KOKO_KEY
import com.moneybalancer.app.ui.motion.ADD_ROUTINE_KEY
import com.moneybalancer.app.ui.motion.COMPARE_KEY
import com.moneybalancer.app.ui.motion.SCAN_KEY
import com.moneybalancer.app.ui.motion.SETTINGS_KEY
import com.moneybalancer.app.ui.motion.StretchingPages
import com.moneybalancer.app.ui.motion.TilesOnlyWhen
import com.moneybalancer.app.ui.motion.accountKey
import com.moneybalancer.app.ui.motion.comparisonKey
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
    CALCULATOR("Calculator", R.drawable.ic_calculate),
}

private enum class Kind { TABS, ENTRY, CAMERA, SETTINGS, ROUTINE, KOKO, ACCOUNT, ACCOUNT_FORM, COMPARISON }

/** One page of the app. Serializable, so the open one survives a restart. */
private data class Page(
    val kind: Kind,
    /** The key of the tile it stretches out of. */
    val from: String = "",
    /** The entry, routine or Koko buy being changed; null while adding one. */
    val editId: Long? = null,
    /** What a new one starts with: something said, or the name on a quick button. For an account, its digits. */
    val text: String = "",
    val category: Category? = null,
    val cents: Long = 0,
    val date: LocalDate? = null,
    /** Tells one new entry from the next, so each starts with empty fields. */
    val number: Int = 0,
    /** What the form of a new entry is filled in with. */
    val start: Draft? = null,
) : Serializable

private val Home = Page(Kind.TABS)
private const val WITH_NORMAL_DAY = "normal day"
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
    /** Which time the app is open. What waits for an answer is asked once each time; 0 asks nothing. */
    opening: Int = 0,
    onPictureHandled: () -> Unit = {},
) {
    val tabs = rememberPagerState { Tab.entries.size }
    val scope = rememberCoroutineScope()
    val feel = LocalFeel.current
    var page by rememberSaveable { mutableStateOf(Home) }
    var pagesOpened by rememberSaveable { mutableIntStateOf(0) }
    var isListening by rememberSaveable { mutableStateOf(false) }

    fun open(to: Page) { page = to.copy(number = ++pagesOpened) }
    // Put away without an answer. It is asked again when the app is opened the next time.
    var putAway by rememberSaveable(opening) { mutableStateOf(listOf<String>()) }
    var isTyping by remember { mutableStateOf(false) }
    val usual = remember(state.txns, state.today, state.inbox, opening, settings.usualRefused) {
        usualToday(LocalDateTime.now(), state.txns, state.inbox).filter { it.usualKey !in settings.usualRefused }
    }
    // Shown once the reason is worked out, so that a question never changes under the finger.
    val guesses by produceState(emptyMap<String, Guess>(), state.inbox, state.txns) {
        value = state.inbox.associate { it.key to actions.guess(it) }
    }
    val payments = state.inbox.mapNotNull { message -> guesses[message.key]?.let { message to it } }
    var choosesUsual by remember(opening) { mutableStateOf(false) }
    // The payment that isn't the user's: what happened, and whether HNB let it through.
    var notMine by rememberSaveable { mutableStateOf<Pair<String, Boolean>?>(null) }
    fun reportNotMine(message: BankMessage) {
        feel(Touch.UNPICK)
        notMine = message.title to (message.warning == Warning.REFUSED)
        actions.ignore(message)
    }

    fun fill(draft: Draft) = open(Page(Kind.ENTRY, ADD_KEY, start = draft))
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
            Ask.Usual -> choosesUsual = true
            // One that is being typed is finished first; the payment is asked about right after it.
            is Ask.Payment -> if (page.kind != Kind.ENTRY || !isTyping) actions.draftOf(asked.key)?.let(::fill)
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
            Kind.ACCOUNT -> Box(opened) {
                // Held on to while the page shrinks away, after the account was removed.
                val first = remember { state.accounts.find { it.digits == shown.text } }
                val account = state.accounts.find { it.digits == shown.text } ?: first
                if (account == null) LaunchedEffect(Unit) { close() }
                else AccountPage(
                    account, state.accounts, state.messages,
                    onChange = { open(Page(Kind.ACCOUNT_FORM, shown.from, text = shown.text)) },
                    onOpen = { message ->
                        val entry = state.txns.find { it.id == message.entryId }
                        if (entry != null) open(Page(Kind.ENTRY, entryKey(entry.id), entry.id))
                        else scope.launch { fill(actions.guess(message).toDraft()) }
                    },
                    onClose = { close() },
                )
            }
            Kind.ACCOUNT_FORM -> Box(opened) {
                val account = remember { state.accounts.find { it.digits == shown.text } }
                if (account == null) LaunchedEffect(Unit) { close() }
                else AccountForm(account, onSave = { actions.save(it); close() }, onRemove = { actions.remove(account); close() }, onClose = { close() })
            }
            Kind.COMPARISON -> Box(opened) {
                val saved = remember { state.comparisons.find { it.id == shown.editId } }
                val day = remember(state.txns) { normalDay(state.txns, state.today) }
                val start = remember {
                    saved ?: Comparison(
                        System.currentTimeMillis(), "Getting to work", DAYS_A_MONTH,
                        listOf(Way("Now", if (shown.text == WITH_NORMAL_DAY) day?.costs.orEmpty() else emptyList()), Way("New way")),
                    )
                }
                ComparePage(
                    start, isNew = saved == null, remember(state.txns, state.routines, state.sums) { yourValues(state.txns, state.routines, state.sums, state.today) },
                    day, remember { lastPetrol(state.comparisons) }, onSave = actions::save, onDelete = actions::delete, onClose = { close() },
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
                var isKept by rememberSaveable { mutableStateOf(false) }
                fun closeEntry() {
                    if (isKept) settings.keepDraft(null)
                    isKept = false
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
                            start = shown.start,
                            month = state.month,
                            suggest = actions::suggest,
                            tripName = { tripName("Bus", it, state.txns) },
                            onScan = { open(Page(Kind.CAMERA, SCAN_KEY)) },
                            onSpeak = { isListening = true },
                            onTyping = { if (page == shown) isTyping = it },
                            onLeave = { if (page == shown) { isKept = true; settings.keepDraft(it) } },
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
                Tabs(state, tabs, settings, added, actions, usual, payments, ::reportNotMine, onAdd = { text, category -> addEntry(text, category) }, onSpeak = { isListening = true },
                    onFill = ::fill, onChooseUsual = { choosesUsual = true },
                ) { open(it) }
            }
        }
    }

    val waiting = buildList {
        val draft = settings.draft
        if (draft != null) add(Waiting.Unfinished(draft))
        // The half-finished entry may be for one of the payments already.
        payments.filter { it.first.key != draft?.messageKey }.forEach { add(Waiting.Payment(it.first, it.second)) }
        if (usual.any { it.usualKey !in settings.usualSeen }) add(Waiting.Usual(usual))
    }.filter { it.key !in putAway }
    val question = if (choosesUsual && usual.isNotEmpty()) Waiting.Usual(usual) else waiting.firstOrNull()
    if (question != null && payments.size == state.inbox.size && opening > 0 && page == Home && scan == Scan.None && !isListening && asked == null && notMine == null) {
        WaitingSheet(
            question, more = if (choosesUsual) 0 else waiting.size - 1,
            answers = WaitingAnswers(
                fill = {
                    choosesUsual = false
                    // It lives on in the form from here, and is kept again if the app is left.
                    if (question is Waiting.Unfinished) settings.keepDraft(null)
                    fill(it)
                },
                dropDraft = {
                    settings.draft?.messageKey?.let { key -> state.inbox.find { it.key == key } }?.let(actions::ignore)
                    settings.keepDraft(null)
                },
                addPayment = { feel(Touch.SAVED); actions.add(it) },
                leavePayment = { feel(Touch.UNPICK); actions.ignore(it) },
                makeRoutine = { message, guess ->
                    feel(Touch.SAVED)
                    actions.add(message)
                    open(Page(Kind.ROUTINE, text = guess.entry.note, category = guess.entry.category, cents = message.amountCents, date = message.date.plusMonths(1)))
                },
                notMine = ::reportNotMine,
                addUsual = { ticked, others ->
                    choosesUsual = false
                    if (ticked.isNotEmpty()) { feel(Touch.SAVED); actions.saveAll(ticked) }
                    settings.refuseUsual(others)
                },
            ),
            onPutAway = {
                choosesUsual = false
                settings.usualSeen(usual)
                putAway = putAway + waiting.map { it.key }
            },
        )
    }
    notMine?.let { (what, wasRefused) -> NotMineDialog(what, wasRefused) { notMine = null } }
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
    usual: List<Txn>,
    payments: List<Pair<BankMessage, Guess>>,
    onNotMine: (BankMessage) -> Unit,
    onAdd: (String, Category?) -> Unit,
    onSpeak: () -> Unit,
    onFill: (Draft) -> Unit,
    onChooseUsual: () -> Unit,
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
                        onAccount = { onOpen(Page(if (it.name.isBlank()) Kind.ACCOUNT_FORM else Kind.ACCOUNT, accountKey(it.digits), text = it.digits)) },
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
                                state, settings, usual, payments, onFill,
                                onAddMessage = { feel(Touch.SAVED); actions.add(it) },
                                onIgnoreMessage = { feel(Touch.UNPICK); actions.ignore(it) },
                                onNotMine = onNotMine,
                                onAddUsual = { feel(Touch.SAVED); actions.saveAll(it) },
                                onChooseUsual = onChooseUsual,
                                onNotToday = { feel(Touch.UNPICK); settings.refuseUsual(it) },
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
                    Tab.CALCULATOR -> CalculatorScreen(
                        state, onOpen = { onOpen(Page(Kind.COMPARISON, comparisonKey(it.id), it.id)) },
                        onNew = { withNormalDay -> onOpen(Page(Kind.COMPARISON, COMPARE_KEY, text = if (withNormalDay) WITH_NORMAL_DAY else "")) },
                        onSave = actions::save, onDelete = actions::delete,
                    )
                } }
            }
        }
        Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal = 12.dp, vertical = 12.dp)) {
            SnackbarHost(messages)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
