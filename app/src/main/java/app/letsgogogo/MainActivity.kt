package app.letsgogogo

import android.os.Bundle
import android.content.Intent
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import kotlinx.coroutines.launch
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

class MainActivity : ComponentActivity() {
    private val model by lazy { ViewModelProvider(this)[WorkoutViewModel::class.java] }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = androidx.activity.SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT
            ),
            navigationBarStyle = androidx.activity.SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT
            )
        )
        val workoutModel = model
        setContent {
            val dark = darkUi
            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
            GoTheme { Startup(workoutModel) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(LocationRecorderService.EXTRA_OPEN_WORKOUT, false)) model.openActiveWorkout()
    }
}

private val historyDateFormat get() = DateTimeFormatter.ofPattern(appText(R.string.date_time), DisplayOptions.locale)

@Composable
private fun Startup(model: WorkoutViewModel) {
    val records by model.records.collectAsStateWithLifecycle()
    when (val state = records) {
        RecordsState.Opening -> {
            if (android.os.Build.VERSION.SDK_INT >= 31) {
                // Keep the system splash only until data, slow-read UI or failure is ready.
                val view = LocalView.current
                DisposableEffect(view) {
                    val hold = ViewTreeObserver.OnPreDrawListener { false }
                    val observer = view.viewTreeObserver
                    observer.addOnPreDrawListener(hold)
                    onDispose {
                        if (observer.isAlive) observer.removeOnPreDrawListener(hold)
                        else view.viewTreeObserver.removeOnPreDrawListener(hold)
                        view.invalidate()
                    }
                }
            } else {
                Surface(Modifier.fillMaxSize(), color = CanvasGray) {
                    Box(contentAlignment = Alignment.Center) {
                        AppMark(64.dp)
                    }
                }
            }
        }
        is RecordsState.Loaded -> WorkoutApp(model, state)
        RecordsState.Waiting, RecordsState.Failed -> Surface(Modifier.fillMaxSize(), color = CanvasGray) {
            Column(Modifier.safeDrawingPadding().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically)) {
                if (state == RecordsState.Waiting) {
                    CircularProgressIndicator(Modifier.size(28.dp), color = Coral, strokeWidth = 3.dp)
                    Text(appText(R.string.loading_records), color = Muted, fontSize = 14.sp)
                } else {
                    Text(appText(R.string.couldn_t_read_local_records), color = Ink, fontWeight = FontWeight.SemiBold)
                    Button(model::reportRetry, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)) {
                        Text(appText(R.string.retry), Modifier.padding(horizontal = 18.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkoutApp(model: WorkoutViewModel, records: RecordsState.Loaded) {
    val (today, workouts, plans, journal, walked, meters) = records
    val screen by model.screen.collectAsStateWithLifecycle()
    val countdown by model.countdown.collectAsStateWithLifecycle()
    val message by model.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var weeksBack by rememberSaveable { mutableIntStateOf(0) }
    val saved = workouts.filter { it.phase == Phase.SAVED }
    val draft = workouts.firstOrNull { it.draftSlot != null }
    val thisMonday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    // Read the current week from state inside the retained transition content.
    // Both a week button and a midnight date change can move the visible range.
    val monday by rememberUpdatedState(thisMonday.minusWeeks(weeksBack.toLong()))

    val scope = rememberCoroutineScope()
    var selectedDay by rememberSaveable { mutableStateOf<String?>(null) }
    val recordsScroll = rememberScrollState()
    LaunchedEffect(monday) {
        selectedDay = selectedDay?.takeIf { it in weekDates(monday) }
        recordsScroll.scrollTo(0)
    }
    fun openHistory() {
        val current = model.screen.value
        if (current is Screen.Detail && current.origin is Screen.Records) {
            model.back()
            return
        }
        weeksBack = 0
        selectedDay = null
        scope.launch { recordsScroll.scrollTo(0) }
        model.show(Screen.Records(current))
    }

    val entry = screen as? Screen.Entry
    val underlying = entry?.origin ?: screen
    val page = (underlying as? Screen.Quick)?.origin ?: underlying
    val tabPage = if (page is Screen.Prepare) Screen.Home else page
    val mainScreen = countdown == null && (tabPage == Screen.Today || tabPage == Screen.Home || tabPage == Screen.History)
    val todayScroll = rememberScrollState()
    val todayState = rememberSaveableStateHolder()
    val homeScroll = rememberScrollState()
    val historyScroll = rememberScrollState()
    // Keep the summary ready across tab changes, without keeping hidden pages or GPS active.
    val trends by key(today) {
        remember { model.archive.trends(today) }.collectAsStateWithLifecycle(initialValue = null)
    }
    val sensor = rememberStepSensor(model)

    fun selectTab(tab: Screen) {
        // A remembered tab callback may survive several page changes.
        if (tab == Screen.Home && draft != null) model.showWorkout(draft)
        else if (tab != model.screen.value && !(tab == Screen.Home && model.screen.value is Screen.Prepare)) model.show(tab)
        else scope.launch {
            when (tab) {
                Screen.Home -> homeScroll
                Screen.History -> historyScroll
                else -> todayScroll
            }.animateScrollTo(0)
        }
    }

    BackHandler(screen != Screen.Today) { model.back() }
    LaunchedEffect(message) {
        message?.let { shown ->
            val action = if (shown.undo != null) appText(R.string.shift_undo) else null
            val result = snackbar.showSnackbar(shown.text, actionLabel = action, duration = SnackbarDuration.Short)
            model.finishMessage(shown, result == SnackbarResult.ActionPerformed)
        }
    }

    Scaffold(
        containerColor = CanvasGray,
        snackbarHost = {
            val bottomSpace = when {
                mainScreen -> 82.dp
                page is Screen.Live -> 122.dp
                else -> 16.dp
            }
            SnackbarHost(snackbar, Modifier.padding(bottom = bottomSpace)) { data ->
                Surface(shape = RoundedCornerShape(24.dp), color = CardSurface, shadowElevation = 6.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(data.visuals.message, Modifier.weight(1f, fill = false).padding(horizontal = 20.dp, vertical = 11.dp),
                            color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        data.visuals.actionLabel?.let { label ->
                            TextButton(data::performAction) { Text(label, color = Sky) }
                        }
                    }
                }
            }
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()) {
            val backdrop = if (mainScreen && android.os.Build.VERSION.SDK_INT >= 31) rememberGraphicsLayer() else null
            val body = if (backdrop == null) Modifier else Modifier.drawWithContent {
                backdrop.record { this@drawWithContent.drawContent() }
                drawLayer(backdrop)
            }
            Box(Modifier.fillMaxSize().then(body)) {
                if (countdown != null) {
                    CountdownPage((page as? Screen.Prepare)?.sport ?: model.selectedSport, countdown!!, model::back)
                } else PageTransition(page) { visible ->
                    when (visible) {
                        Screen.Today -> todayState.SaveableStateProvider("today") {
                            TodayPage(today, todayScroll, journal, sensor, plans, workouts, weekRecords(saved, thisMonday),
                                walked, meters, model, ::openHistory, records.previousPlans)
                        }
                        is Screen.Quick, is Screen.Entry -> Unit
                        Screen.Home, is Screen.Prepare -> SportPage(
                            homeScroll, weekRecords(saved, thisMonday), meters, draft, visible as? Screen.Prepare,
                            model, ::openHistory
                        )
                        Screen.Plan -> todayState.SaveableStateProvider("plans") {
                            PlanPage(
                                today, plans, workouts, model::back,
                                add = { model.show(Screen.Editor(null)) },
                                edit = { model.show(Screen.Editor(it)) },
                                check = model::checkPlan,
                                start = { item -> item.sport?.let { model.prepare(it, item.id, Screen.Plan) } },
                                returnTo = { model.showWorkout(it, Screen.Plan) },
                                night = journal.night, previousPlans = records.previousPlans,
                                adjust = { model.show(Screen.AdjustPlans) }
                            )
                        }
                        Screen.AdjustPlans -> PlanShiftPage(today, plans, workouts, journal.night, records.previousPlans,
                            model::back, model::shiftPlans)
                        Screen.Settings -> SettingsPage(model)
                        Screen.Permissions -> PermissionsPage(model::back)
                        Screen.About -> AboutPage(model::back)
                        Screen.History -> ArchivePage(historyScroll, today, thisMonday,
                            weekRecords(saved, thisMonday), meters, trends, model, ::openHistory)
                        is Screen.Category -> when (visible.kind) {
                            ArchiveKind.PLANS, ArchiveKind.MOOD -> ArchiveCalendar(visible.kind, today, saved, model)
                            else -> MetricPage(visible, today, model)
                        }
                        is Screen.Records -> HistoryPage(
                            recordsScroll, monday, weekRecords(saved, monday),
                            selectedDay?.takeIf { it in weekDates(monday) }, weeksBack > 0, model,
                            changeWeek = { delta -> weeksBack = (weeksBack + delta).coerceAtLeast(0) },
                            select = { selectedDay = it },
                            open = { model.showWorkout(it, visible) }
                        )
                        is Screen.Editor -> PlanEditor(visible.item, model::back, model::savePlan, model::removePlan, visible.initial,
                            hasSavedWorkout = visible.item != null && saved.any { it.planItemId == visible.item.id })
                        is Screen.Live -> workouts.firstOrNull { it.id == visible.id }?.let {
                            val route = activeRoute(it, model, live = true)
                            LivePage(it, route, model::back, { model.togglePause(it.id) }, { model.finish(it.id) })
                        }
                        is Screen.Detail -> workouts.firstOrNull { it.id == visible.id }?.let {
                            DetailPage(
                                it, activeRoute(it, model), model::back, { model.save(it.id) },
                                { model.removeWorkout(it.id, visible.origin) },
                                ::openHistory,
                                { model.show(Screen.Plan) },
                                fromRecords = visible.origin is Screen.Records
                            )
                        }
                    }
                }
            }
            if (mainScreen) {
                Box(Modifier.align(Alignment.BottomCenter)) {
                    FloatingDock(tabPage, backdrop, { selectTab(it) }) { model.show(Screen.Quick(page)) }
                }
            }
            if (entry != null) {
                JournalEditor(entry.kind, today, journal, model::back, openedOn = entry.openedOn) {
                    model.record(entry, it)
                }
            }
            (screen as? Screen.Quick)?.let { menu ->
                QuickMenu(model::back, { model.show(Screen.Editor(null, menu)) }) {
                    model.show(Screen.Entry(it, menu))
                }
            }
        }
    }
}

@Composable
private fun activeRoute(workout: Workout, model: WorkoutViewModel, live: Boolean = false): RouteSnapshot? {
    if (workout.trackingKey == null) return null
    return key(workout.id) {
        // A live session can show the GPS search UI immediately. Details must wait
        // for Room to distinguish a real empty route from one still being read.
        val initial = remember(live) { if (live) RouteSnapshot() else null }
        remember { model.route(workout.id) }.collectAsStateWithLifecycle(initialValue = initial).value
    }
}

@Composable
fun BackButton(back: () -> Unit) {
    TextButton(onClick = back, contentPadding = PaddingValues(start = 0.dp, end = 14.dp)) {
        LineIcon(Symbol.BACK, DeepCoral, Modifier.size(18.dp))
        Spacer(Modifier.width(3.dp))
        Text(appText(R.string.back))
    }
}

private fun weekDates(monday: LocalDate) = monday.toString()..monday.plusDays(6).toString()

private fun weekRecords(all: List<Workout>, monday: LocalDate): List<Workout> {
    val dates = weekDates(monday)
    return all.filter { it.startDate in dates }
}

fun dateLabel(workout: Workout): String = Instant.ofEpochMilli(workout.startedAt)
    .atZone(ZoneId.of(workout.startZone)).format(historyDateFormat)

fun status(phase: Phase): String = when (phase) {
    Phase.RUNNING -> appText(R.string.workout_in_progress)
    Phase.PAUSED -> appText(R.string.paused_alt)
    Phase.FINISHED -> appText(R.string.ready_to_save)
    Phase.INTERRUPTED -> appText(R.string.workout_interrupted)
    Phase.SAVED -> appText(R.string.saved)
}
