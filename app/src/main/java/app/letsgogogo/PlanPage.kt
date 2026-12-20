package app.letsgogogo

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import java.time.LocalDate

internal val PlanKind.tint: Color get() = when (this) {
    PlanKind.SPORT -> Coral
    PlanKind.MEAL -> if (darkUi) Green else Color(0xff208851)
    PlanKind.SLEEP -> Cyan
    PlanKind.MEDICATION -> Rose
}

internal val PlanKind.icon: Symbol get() = when (this) {
    PlanKind.SPORT -> Symbol.RUN
    PlanKind.MEAL -> Symbol.MEAL
    PlanKind.SLEEP -> Symbol.SLEEP
    PlanKind.MEDICATION -> Symbol.CALENDAR
}

internal val Workout.draftActionLabel: String get() = when (phase) {
    Phase.RUNNING, Phase.PAUSED -> appText(R.string.back_to_sport, sport.title)
    else -> appText(R.string.review_sport, sport.title)
}

@Composable
internal fun PlanPage(
    day: LocalDate, items: List<PlanItem>, workouts: List<Workout>,
    back: () -> Unit, add: () -> Unit, edit: (PlanItem) -> Unit,
    check: (Long) -> Unit, start: (PlanItem) -> Unit, returnTo: (Workout) -> Unit,
    night: SleepLog?, previousPlans: List<PlanItem>, adjust: () -> Unit
) {
    val draft = workouts.firstOrNull { it.draftSlot != null }
    val events = rememberRhythmEvents(day, items, workouts, night, previousPlans)
    val canAdjust = rememberShiftOptions(items, workouts).available.isNotEmpty()
    val done = events.count { it.todayPlan != null && it.completed }
    val next = events.firstOrNull { it.pending }
        ?: events.firstOrNull { it.todayPlan != null && !it.completed }
    var selectedKey by rememberSaveable(day) { mutableStateOf<String?>(null) }
    var expanded by rememberSaveable(day) { mutableStateOf(true) }
    var groupKeys by remember(day) { mutableStateOf(emptyList<String>()) }
    val selected = events.firstOrNull { it.key == selectedKey }
    val options = events.filter { it.key in groupKeys }
    val scope = rememberCoroutineScope()
    val scroll = rememberLazyListState()

    Column {
        DetailBar(appText(R.string.plans), back, appText(R.string.add_alt_199), submit = add)
        BoxWithConstraints(Modifier.fillMaxSize()) {
            // Keep the dial visible while browsing the timeline. On short screens let it scroll away.
            val pinned = maxHeight >= 606.dp && LocalDensity.current.fontScale <= 1.25f
            val headerCount = if (pinned) 0 else 1

            fun select(entry: RhythmEvent, row: Boolean = false, force: Boolean = false) {
                if (row) expanded = true
                selectedKey = entry.key.takeUnless { !force && selectedKey == entry.key }
                if (selectedKey == null || (row && pinned)) return
                val target = if (row) 0 else events.indexOf(entry) + headerCount + 1
                scope.launch { scroll.animateScrollToItem(target) }
            }

            if (options.isNotEmpty()) {
                AlertDialog(
                    onDismissRequest = { groupKeys = emptyList() },
                    title = { Text(appText(R.string.rhythm_overlap)) },
                    text = {
                        Column(Modifier.verticalScroll(rememberScrollState())) {
                            for (e in options) {
                                Row(Modifier.fillMaxWidth().pressClick {
                                    groupKeys = emptyList()
                                    select(e, force = true)
                                }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    EventBadge(e)
                                    Column {
                                        Text(e.title, fontWeight = FontWeight.Bold)
                                        Text(e.timing(), fontSize = 13.sp, color = Muted)
                                    }
                                }
                            }
                        }
                    },
                    confirmButton = {
                        TextButton({ groupKeys = emptyList() }) { Text(appText(R.string.cancel)) }
                    }
                )
            }

            @Composable
            fun Header() {
                Column(Modifier.padding(start = DashboardInset, end = DashboardInset, top = 4.dp)) {
                    RhythmSummary(day, events, done, items.size, selected, next, expanded,
                        fold = { expanded = !expanded },
                        pick = {
                            if (it.size == 1) select(it.first())
                            else {
                                groupKeys = it.map { entry -> entry.key }
                            }
                        },
                        locate = { select(it, force = true) },
                        detail = returnTo, add = add)
                }
            }

            Column(Modifier.fillMaxSize()) {
                if (pinned) Header()
                LazyColumn(Modifier.fillMaxWidth().weight(1f), state = scroll,
                    contentPadding = PaddingValues(bottom = 28.dp)) {
                    if (!pinned) item("clock") { Header() }
                    item("schedule") {
                        Row(Modifier.fillMaxWidth().padding(horizontal = DashboardInset).heightIn(min = 48.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Text(appText(R.string.rhythm_schedule), Modifier.weight(1f),
                                fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            if (canAdjust) {
                                TextButton(adjust, contentPadding = PaddingValues(horizontal = 4.dp)) {
                                    Text(appText(R.string.rhythm_adjust), color = Sky, fontSize = 14.sp)
                                }
                            }
                        }
                    }
                    if (events.isEmpty()) item("empty") {
                        Box(Modifier.padding(horizontal = DashboardInset)) {
                            DetailCard {
                                Text(appText(R.string.plan_workouts_meals_sleep_and_medication), color = Muted, fontSize = 14.sp)
                                ActionPill(appText(R.string.new_plan), add, Modifier.fillMaxWidth())
                            }
                        }
                    }
                    itemsIndexed(events, key = { _, event -> event.key }) { index, event ->
                        TimelineRow(event, index, events.lastIndex, selected == event, draft,
                            { select(event, row = true) }, edit, check, start, returnTo)
                    }
                }
            }
        }
    }
}

private fun RhythmEvent.timing() = listOfNotNull(
    planned?.let { appText(R.string.rhythm_plan_at, it.caption()) },
    actual?.let { appText(R.string.rhythm_actual_at, it.caption()) }
).joinToString("  ")

private fun rhythmDuration(ms: Long) =
    if (ms % 60_000 < 1_000 && ms >= 60_000) appText(R.string.minutes_short, ms / 60_000) else duration(ms)

@Composable
private fun RhythmSummary(
    day: LocalDate, events: List<RhythmEvent>, done: Int, count: Int, selected: RhythmEvent?,
    next: RhythmEvent?, expanded: Boolean, fold: () -> Unit,
    pick: (List<RhythmEvent>) -> Unit, locate: (RhythmEvent) -> Unit, detail: (Workout) -> Unit, add: () -> Unit
) {
    Column(Modifier.fillMaxWidth().dashboardCard().padding(horizontal = 14.dp, vertical = 4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(appText(R.string.rhythm_title), fontWeight = FontWeight.Bold,
                fontSize = 16.sp, lineHeight = 19.sp, modifier = Modifier.weight(1f))
            if (count > 0) Text(appText(R.string.rhythm_count, done, count), color = Rose,
                fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 16.sp)
            TextButton(fold, contentPadding = PaddingValues(0.dp)) {
                Text(appText(if (expanded) R.string.rhythm_collapse else R.string.rhythm_expand),
                    color = Muted, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            }
        }
        AnimatedVisibility(expanded) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                RhythmDial(day, events, selected = selected?.key, onPick = pick)
                Row(verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Legend(appText(R.string.rhythm_outer), true)
                    Legend(appText(R.string.rhythm_inner), false)
                }
                Spacer(Modifier.height(10.dp))
            }
        }
        HorizontalDivider(color = Hairline, thickness = .5.dp)
        val event = selected ?: next
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (event == null) {
                TopicIcon(Topic.PLAN, 20.dp)
                Text(appText(if (count == 0) R.string.no_plans_yet else R.string.all_done_today),
                    Modifier.weight(1f), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                TextButton(add, contentPadding = PaddingValues(0.dp)) {
                    Text(appText(R.string.add_alt_199), color = Sky)
                }
            } else {
                val session = event.workout
                val label = when {
                    event.pending -> status(requireNotNull(session).phase) + " · " + event.title
                    selected == null -> appText(R.string.rhythm_next, event.title)
                    else -> event.title
                }
                EventBadge(event)
                Column(Modifier.weight(1f).pressClick { locate(event) }) {
                    Text(label, color = Ink, fontWeight = FontWeight.Bold,
                        fontSize = 15.sp, lineHeight = 20.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(event.timing(), color = Muted, fontSize = 12.sp, lineHeight = 17.sp, letterSpacing = 0.sp)
                    if (session != null) {
                        val active = appText(R.string.rhythm_active, rhythmDuration(event.activeMs))
                        val pause = if (event.pausedMs > 0)
                            appText(R.string.rhythm_paused, rhythmDuration(event.pausedMs)) else ""
                        Text(active + pause, color = Muted, fontSize = 12.sp, lineHeight = 17.sp)
                    } else if (event.kind == PlanKind.SLEEP) {
                        val span = event.planned ?: event.actual
                        span?.end?.let { end ->
                            Text(SleepPeriod(span.start, end).durationText(), color = Muted,
                                fontSize = 12.sp, lineHeight = 17.sp)
                        }
                    }
                }
                TextButton({ if (session != null) detail(session) else locate(event) },
                    contentPadding = PaddingValues(0.dp)) {
                    val caption = when {
                        session == null -> R.string.rhythm_locate
                        event.pending -> R.string.rhythm_resume
                        else -> R.string.rhythm_details
                    }
                    Text(appText(caption), color = Sky, fontSize = 14.sp)
                }
            }
        }
    }
}

@Composable
private fun Legend(label: String, hollow: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(16.dp, 8.dp).then(if (hollow) Modifier.border(1.5.dp, Coral, CircleShape)
            else Modifier.background(ActivityGradient, CircleShape)))
        Text(label, color = Muted, fontSize = 12.sp, lineHeight = 18.sp)
    }
}

@Composable
private fun EventBadge(event: RhythmEvent) {
    val color = event.kind.tint
    Box(Modifier.size(30.dp).background(color.copy(.12f), CircleShape), contentAlignment = Alignment.Center) {
        if (event.kind == PlanKind.SLEEP) TopicIcon(Topic.SLEEP, 18.dp)
        else LineIcon(event.plan?.sport?.symbol() ?: event.workout?.sport?.symbol() ?: event.kind.icon, color, Modifier.size(18.dp))
    }
}

@Composable
private fun TimelineRow(
    event: RhythmEvent, index: Int, lastIndex: Int, selected: Boolean, draft: Workout?,
    select: () -> Unit, edit: (PlanItem) -> Unit, check: (Long) -> Unit,
    start: (PlanItem) -> Unit, returnTo: (Workout) -> Unit
) {
    val tint = event.kind.tint
    val plan = event.todayPlan
    val session = event.workout
    Row(Modifier.fillMaxWidth().padding(horizontal = DashboardInset).height(IntrinsicSize.Min)) {
        Column(Modifier.width(62.dp).fillMaxHeight().drawBehind {
            val x = 24.dp.toPx()
            if (index > 0) drawLine(Hairline, Offset(x, 0f), Offset(x, 8.dp.toPx()), 1.dp.toPx())
            if (index < lastIndex) drawLine(Hairline, Offset(x, 56.dp.toPx()), Offset(x, size.height), 1.dp.toPx())
        }.padding(top = 12.dp)) {
            Text(if (event.minute >= 0) clockTime(event.minute) else appText(R.string.rhythm_previous),
                fontWeight = FontWeight.Bold, fontSize = 15.sp, letterSpacing = 0.sp)
            Box(Modifier.padding(start = 20.dp, top = 4.dp).size(8.dp).background(tint, CircleShape))
        }
        Column(Modifier.weight(1f).padding(bottom = 10.dp).dashboardCard()
            .then(if (selected) Modifier.background(tint.copy(.06f)).border(1.5.dp, tint, DashboardCard)
                else Modifier).padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f).heightIn(min = 48.dp).pressClick(onClick = select),
                    verticalAlignment = Alignment.CenterVertically) {
                    EventBadge(event)
                    Column(Modifier.padding(start = 8.dp)) {
                        Text(event.title, fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 21.sp)
                        val brief = when {
                            event.actual != null -> appText(R.string.rhythm_actual_at, event.actual.caption())
                            event.kind == PlanKind.SLEEP && event.planned?.end == null -> appText(R.string.set_a_wake_time)
                            event.kind == PlanKind.SLEEP -> event.timing()
                            else -> event.kind.title
                        }
                        Text(brief, color = Muted, fontSize = 12.sp, lineHeight = 17.sp, letterSpacing = 0.sp)
                    }
                }
                if (plan != null && !event.pending) {
                    TextButton({ edit(plan) }, contentPadding = PaddingValues(0.dp)) {
                        Text(appText(R.string.edit), color = Sky, fontSize = 14.sp)
                    }
                } else if (session?.phase == Phase.SAVED) {
                    TextButton({ returnTo(session) }, contentPadding = PaddingValues(0.dp)) {
                        Text(appText(R.string.rhythm_details), color = Sky, fontSize = 14.sp)
                    }
                }
            }
            when {
                session != null && event.pending -> {
                    ActionPill(session.draftActionLabel, { returnTo(session) }, Modifier.fillMaxWidth())
                }
                plan == null -> Unit
                plan.kind == PlanKind.SPORT && !event.completed -> {
                    ActionPill(draft?.draftActionLabel ?: appText(R.string.start_workout), {
                        if (draft != null) returnTo(draft) else start(plan)
                    }, Modifier.fillMaxWidth())
                }
                else -> {
                    val complete = event.completed
                    val toggle = if (plan.kind == PlanKind.SPORT) Modifier else
                        Modifier.toggleable(value = complete, role = Role.Checkbox) { check(plan.id) }
                    Row(Modifier.fillMaxWidth().then(toggle).heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.size(21.dp).background(if (complete) SportGreen else CardSurface, CircleShape)
                            .border(1.5.dp, if (complete) SportGreen else Color(0xffbdbdc6), CircleShape),
                            contentAlignment = Alignment.Center) {
                            if (complete) Text("✓", color = Color.White, fontWeight = FontWeight.Bold,
                                fontSize = 14.sp, lineHeight = 17.sp)
                        }
                        Text(appText(if (complete) R.string.done_alt_211 else R.string.mark_done),
                            color = if (complete) Green else Muted, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }
}
