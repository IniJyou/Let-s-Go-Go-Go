package app.letsgogogo

import android.app.Application
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.time.LocalDate
import java.time.DayOfWeek
import java.time.temporal.TemporalAdjusters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

sealed interface Screen {
    data object Today : Screen
    data object Home : Screen
    data object Plan : Screen
    data object History : Screen
    data object Settings : Screen
    data object Permissions : Screen
    data object About : Screen
    data class Records(val origin: Screen) : Screen
    data class Category(val kind: ArchiveKind, val span: Span = Span.WEEK) : Screen
    data class Quick(val origin: Screen) : Screen
    data class Entry(val kind: LogType, val origin: Screen) : Screen
    data class Editor(val item: PlanItem?, val origin: Screen = Plan,
                      val initial: PlanKind = PlanKind.SPORT) : Screen
    data class Prepare(val sport: Sport, val planId: Long?, val origin: Screen) : Screen
    data class Live(val id: Long) : Screen
    data class Detail(val id: Long, val origin: Screen) : Screen
}

// A saved detail can open the weekly list, which can then reopen the same workout.
private fun Screen.withoutWorkout(deletedId: Long): Screen = when (this) {
    is Screen.Records -> copy(origin = origin.withoutWorkout(deletedId))
    is Screen.Detail -> {
        val previous = origin.withoutWorkout(deletedId)
        if (id == deletedId) previous else copy(origin = previous)
    }
    else -> this
}

internal sealed interface RecordsState {
    data object Opening : RecordsState
    data object Waiting : RecordsState
    data object Failed : RecordsState
    data class Loaded(
        val today: LocalDate, val workouts: List<Workout>, val plans: List<PlanItem>,
        val journal: Journal, val walked: Double?, val meters: Double
    ) : RecordsState
}

@OptIn(ExperimentalCoroutinesApi::class)
class WorkoutViewModel(application: Application) : AndroidViewModel(application) {
    private val db = AppDatabase.open(application)
    private val store = WorkoutStore(db)
    private val routes = RouteStore(db)
    private val diary = db.journal()
    val archive = ArchiveReader(diary)
    internal var metricSaveRevision by mutableIntStateOf(0)
        private set
    private val date = MutableStateFlow(LocalDate.now())
    private val _records = MutableStateFlow<RecordsState>(RecordsState.Opening)
    internal val records = _records.asStateFlow()
    private val _screen = MutableStateFlow<Screen>(Screen.Today)
    val screen = _screen.asStateFlow()
    private val _countdown = MutableStateFlow<Int?>(null)
    val countdown = _countdown.asStateFlow()
    private val _message = MutableStateFlow<String?>(null)
    val message = _message.asStateFlow()
    var selectedSport by androidx.compose.runtime.mutableStateOf(Sport.RUN)
        private set
    private val goals = androidx.compose.runtime.mutableStateMapOf<Sport, WorkoutGoal>()

    fun selectSport(sport: Sport) {
        if (_countdown.value != null) return
        selectedSport = sport
    }

    fun goalFor(sport: Sport) = goals[sport] ?: WorkoutGoal()
    fun setGoal(sport: Sport, goal: WorkoutGoal) { goals[sport] = goal }

    private var action: Job? = null
    private var countdownJob: Job? = null
    private var recovered = false

    init {
        openRecords()
        // Observe a single goal per session even if the user temporarily leaves LivePage.
        viewModelScope.launch {
            records.map { state ->
                (state as? RecordsState.Loaded)?.workouts?.firstOrNull {
                    it.draftSlot != null && (it.phase == Phase.RUNNING || it.phase == Phase.PAUSED)
                }
            }.distinctUntilChanged { old, new -> old?.id == new?.id }.collectLatest { session ->
                if (session == null) return@collectLatest
                val meters = session.goalMeters
                val seconds = session.goalSeconds
                when {
                    meters != null -> db.routes().distance(session.id).first { it >= meters }
                    seconds != null -> {
                        while (true) {
                            val current = (_records.value as? RecordsState.Loaded)?.workouts?.firstOrNull { it.id == session.id }
                            if (current != null && current.activeAt(SystemClock.elapsedRealtime()) >= seconds * 1000L) break
                            delay(350)
                        }
                    }
                    else -> return@collectLatest
                }
                try {
                    @Suppress("DEPRECATION")
                    val vibrator = application.getSystemService(Vibrator::class.java)
                    vibrator?.vibrate(VibrationEffect.createOneShot(220, VibrationEffect.DEFAULT_AMPLITUDE))
                } catch (_: SecurityException) {
                    // The visual cue is still available if vibration is blocked.
                }
                _message.value = appText(R.string.goal_reached_recording_continues)
            }
        }
        viewModelScope.launch {
            while (true) {
                delay(2000)
                date.value = LocalDate.now()
                if (_records.value is RecordsState.Loaded) {
                    try {
                        store.checkpoint(LocationRecorderService.recordingKey)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.e("LetsGoGoGo", "Unable to checkpoint workout", e)
                    }
                }
            }
        }
    }

    fun show(destination: Screen) {
        _message.value = null
        _screen.value = destination
    }

    fun back() {
        if (countdownJob?.isActive == true) {
            countdownJob?.cancel()
            return
        }
        val destination = when (val current = _screen.value) {
            is Screen.Editor -> current.origin
            is Screen.Quick -> current.origin
            is Screen.Entry -> current.origin
            is Screen.Prepare -> current.origin
            is Screen.Detail -> current.origin
            is Screen.Records -> current.origin
            is Screen.Category, Screen.Settings -> Screen.History
            Screen.About, Screen.Permissions -> Screen.Settings
            Screen.Home, Screen.History, Screen.Plan -> Screen.Today
            else -> Screen.Home
        }
        show(destination)
    }

    fun prepare(sport: Sport, planId: Long? = null, origin: Screen = Screen.Home) = submit {
        val existing = store.draft()
        if (existing == null) show(Screen.Prepare(sport, planId, origin)) else showWorkout(existing)
    }

    fun start(sport: Sport, recordTrack: Boolean, goal: WorkoutGoal) {
        val page = _screen.value
        if (countdownJob?.isActive == true || (page !is Screen.Prepare && page != Screen.Home)) return
        val plan = page as? Screen.Prepare
        if (plan != null && plan.sport != sport) return
        val app = getApplication<Application>()
        countdownJob = viewModelScope.launch {
            var token: String? = null
            var attached = false
            try {
                _countdown.value = 3
                store.draft()?.let { showWorkout(it); return@launch }
                if (recordTrack && sport.outdoor) token = LocationRecorderService.begin(app)
                for (number in 3 downTo 1) {
                    _countdown.value = number
                    delay(1000)
                }
                val readyToken = token?.takeIf { LocationRecorderService.recordingKey == it }
                val workout = store.start(sport, plan?.planId, readyToken, goal)
                attached = readyToken != null && workout.trackingKey == readyToken
                showWorkout(workout)
                if (recordTrack && !attached) _message.value = if (goal.meters != null)
                    appText(R.string.gps_unavailable_timer_only_distance_goal) else appText(R.string.gps_unavailable_timer_only)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                report(e)
            } finally {
                if (token != null && !attached) LocationRecorderService.cancel(app)
                _countdown.value = null
            }
        }
    }

    fun showWorkout(workout: Workout, origin: Screen = Screen.Home) {
        val destination = when (workout.phase) {
            Phase.RUNNING, Phase.PAUSED -> Screen.Live(workout.id)
            else -> Screen.Detail(workout.id, origin)
        }
        show(destination)
    }

    fun togglePause(id: Long) = submit { store.togglePause(id) }

    fun route(id: Long) = routes.observe(id)

    fun openActiveWorkout() = submit { store.draft()?.let { showWorkout(it) } }

    fun finish(id: Long) = submit {
        store.finish(id)
        show(Screen.Detail(id, Screen.Home))
    }

    fun save(id: Long) = submit { store.save(id) }

    fun removeWorkout(id: Long, origin: Screen) = submit {
        store.removeWorkout(id)
        show(origin.withoutWorkout(id))
    }

    fun savePlan(item: PlanItem?, minute: Int, wakeMinute: Int?, kind: PlanKind, sport: Sport, name: String) = submit {
        val editor = _screen.value as? Screen.Editor ?: return@submit
        val sleepEnd = wakeMinute.takeIf { kind == PlanKind.SLEEP }
        if (item == null) {
            val title = when (kind) {
                PlanKind.SPORT -> sport.storageTitle
                PlanKind.SLEEP -> name.trim().ifEmpty { baseText(R.string.sleep_plan) }
                PlanKind.MEAL, PlanKind.MEDICATION -> name.trim()
            }
            if (title.isEmpty()) throw ActionDenied(appText(R.string.enter_a_name))
            store.addPlan(
                PlanItem(
                    date = LocalDate.now().toString(),
                    minuteOfDay = minute,
                    kind = kind,
                    title = title,
                    sport = sport.takeIf { kind == PlanKind.SPORT },
                    wakeMinute = sleepEnd
                )
            )
        } else {
            store.editPlan(item.id, minute, sleepEnd)
        }
        complete(editor.origin, if (item == null) appText(R.string.plan_added) else appText(R.string.time_updated))
    }

    fun removePlan(id: Long) = submit {
        val editor = _screen.value as? Screen.Editor ?: return@submit
        store.removePlan(id)
        complete(editor.origin, appText(R.string.plan_deleted_alt))
    }

    private fun complete(origin: Screen, message: String) {
        show(if (origin is Screen.Quick) origin.origin else origin)
        _message.value = message
    }

    fun record(entry: Screen.Entry, value: LogValue) = submit {
        if (_screen.value != entry) return@submit
        val day = LocalDate.now().toString()
        val message = when (value) {
            is LogValue.Water -> {
                diary.add(Drink(day, value.ml))
                appText(R.string.logged_water, value.ml)
            }
            is LogValue.Weight -> {
                diary.add(WeighIn(day, value.kg, value.cm))
                appText(R.string.weight_logged)
            }
            is LogValue.Feeling -> {
                diary.add(Mood(day, value.label, value.level))
                appText(R.string.mood_logged)
            }
            is LogValue.Rest -> {
                diary.put(SleepLog(day, value.bed, value.wake))
                appText(R.string.sleep_logged_alt)
            }
        }
        if (entry.origin is Screen.Category) metricSaveRevision++
        complete(entry.origin, message)
    }

    fun sampleSteps(reading: Int, boot: Int) {
        val day = LocalDate.now().toString()
        viewModelScope.launch {
            try {
                diary.sample(day, reading, boot)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("LetsGoGoGo", "Cannot save steps", e)
            }
        }
    }

    fun checkPlan(id: Long) = submit { store.checkPlan(id) }

    fun clearMessage() { _message.value = null }

    private fun openRecords() {
        // A single collection owns the first read and later updates. An empty list
        // is meaningful only after Room has emitted it, including on a fresh install.
        viewModelScope.launch {
            val slow = launch {
                delay(600)
                if (_records.value == RecordsState.Opening) _records.value = RecordsState.Waiting
            }
            try {
                if (!recovered) {
                    store.recover(LocationRecorderService.recordingKey)?.let { showWorkout(it) }
                    recovered = true
                }
                date.flatMapLatest { day ->
                    val monday = day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                    combine(store.workouts, store.plans(day.toString()), diary.entries(day),
                        db.routes().walked(day.toString()),
                        routes.weeklyDistance(monday.toString(), monday.plusDays(6).toString())
                    ) { workouts, plans, journal, walked, meters ->
                        RecordsState.Loaded(day, workouts, plans, journal, walked, meters)
                    }
                }.collect {
                    slow.cancel()
                    _records.value = it
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("LetsGoGoGo", "Cannot read local records", e)
                _records.value = RecordsState.Failed
            } finally {
                slow.cancel()
            }
        }
    }

    fun reportRetry() {
        if (!_records.compareAndSet(RecordsState.Failed, RecordsState.Waiting)) return
        openRecords()
    }

    private fun submit(block: suspend () -> Unit) {
        if (action?.isActive == true) return
        action = viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                report(e)
            }
        }
    }

    private fun report(error: Exception) {
        if (error !is ActionDenied) Log.e("LetsGoGoGo", "Workout action failed", error)
        _message.value = if (error is ActionDenied) error.message else appText(R.string.couldn_t_read_or_save_please)
    }
}
