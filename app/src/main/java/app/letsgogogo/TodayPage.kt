package app.letsgogogo

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.ui.geometry.*
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dateLabel get() = DateTimeFormatter.ofPattern(appText(R.string.full_date), DisplayOptions.locale)
private fun one(n: Double) = String.format(Locale.ROOT, "%.1f", n)

private const val EVENING_HOUR = 18
private val PlanItem.overnight get() = wakeMinute != null && wakeMinute < minuteOfDay

// Keep a completed night visible, but never substitute a daytime nap.
internal fun tonightPlan(plans: List<PlanItem>): PlanItem? = plans.asSequence()
    .filter { it.kind == PlanKind.SLEEP && (it.overnight || it.minuteOfDay >= EVENING_HOUR * 60) }
    .maxWithOrNull(compareBy<PlanItem> { it.overnight }.thenBy { it.minuteOfDay }.thenBy { it.id })

@Composable
internal fun TodayPage(
    today: LocalDate, scroll: ScrollState, journal: Journal, sensor: StepSensor, plans: List<PlanItem>,
    workouts: List<Workout>, week: List<Workout>, walked: Double?, meters: Double,
    model: WorkoutViewModel, history: () -> Unit, previousPlans: List<PlanItem>
) {
    val draft = workouts.firstOrNull { it.draftSlot != null }
    val events = rememberRhythmEvents(today, plans, workouts, journal.night, previousPlans)
    val time = week.filter { it.startDate == today.toString() }.sumOf { it.activeMs }
    val linked = workouts.filter { it.planItemId != null }.associateBy { it.planItemId }
    val remaining = plans.filterNot { it.checked || linked[it.id]?.phase == Phase.SAVED }
    val next = remaining.firstOrNull { it.id == draft?.planItemId } ?: remaining.firstOrNull()
    val plan = remember(plans) { tonightPlan(plans) }
    val evening by produceState(LocalTime.now().hour >= EVENING_HOUR) {
        while (true) {
            value = LocalTime.now().hour >= EVENING_HOUR
            delay(30000)
        }
    }
    val sleep = if (evening) plan?.wakeMinute?.let { SleepPeriod(plan.minuteOfDay, it) }
        else journal.night?.let { SleepPeriod(it.bed, it.wake) }
    fun log(type: LogType) = model.show(Screen.Entry(type, Screen.Today))
    fun schedule() = model.show(Screen.Plan)
    val progress = if (plans.isEmpty()) "" else "${plans.size - remaining.size}/${plans.size}"
    // The paired tiles use intrinsic heights. Read width outside those rows so
    // their intrinsic measurement never traverses a BoxWithConstraints.
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val tileContentWidth = (maxWidth - DashboardInset * 2 - DashboardGap) / 2 - tileInset() * 2
        DashboardColumn(scroll, gap = 14.dp) {
            val streak = if (journal.streak > 0) appText(R.string.streak, journal.streak) else appText(R.string.goal_10_000)
            DashboardTitle(appText(R.string.today), today.format(dateLabel), streak.takeIf { journal.steps != null })
            StepHero(journal.steps, sensor, walked, time, draft?.draftActionLabel, today, events, ::schedule) {
                if (draft != null) model.showWorkout(draft, Screen.Today) else model.show(Screen.Home)
            }
            TileRow {
                Tile(appText(R.string.plans), Topic.PLAN, ::schedule, progress) {
                    val existing = draft?.takeIf { next?.sport != null }
                    Small(next?.let { clockTime(it.minuteOfDay) + " · " + it.displayTitle }
                        ?: if (plans.isEmpty()) appText(R.string.no_plans_yet_alt) else appText(R.string.all_done_today), Ink, 13)
                    Spacer(Modifier.height(7.dp))
                    val action = when {
                        plans.isEmpty() -> appText(R.string.add_plan_alt)
                        next == null -> appText(R.string.view_plans)
                        existing != null -> existing.draftActionLabel
                        next.sport != null -> appText(R.string.start_alt)
                        else -> appText(R.string.mark_done_alt)
                    }
                    Box(Modifier.fillMaxWidth().heightIn(min = 38.dp).pressClick(.95f) {
                            when {
                                plans.isEmpty() -> model.show(Screen.Editor(null, Screen.Today))
                                next == null -> schedule()
                                existing != null -> model.showWorkout(existing, Screen.Today)
                                next.sport != null -> model.prepare(next.sport, next.id, Screen.Today)
                                else -> model.checkPlan(next.id)
                            }
                        }.background(Rose.copy(.12f), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                        Text(action, color = Rose, fontWeight = FontWeight.SemiBold, fontSize = 13.sp,
                            lineHeight = 18.sp, textAlign = TextAlign.Center)
                    }
                }
                Tile(if (evening) appText(R.string.tonight) else appText(R.string.last_night), Topic.SLEEP, {
                    if (evening) model.show(Screen.Editor(plan, Screen.Today, PlanKind.SLEEP))
                    else log(LogType.SLEEP)
                }) {
                    if (sleep == null) {
                        Small(if (evening) appText(R.string.set_bedtime) else appText(R.string.log_sleep), Cyan, 15)
                        Small(if (evening) appText(R.string.plan_sleep) else appText(R.string.bed_wake))
                    } else {
                        Row(verticalAlignment = Alignment.Bottom) {
                            DashboardNumber((sleep.minutes/60).toString(), "h")
                            Spacer(Modifier.width(4.dp))
                            DashboardNumber((sleep.minutes%60).toString(), "m")
                        }
                        Box(Modifier.fillMaxWidth().padding(vertical = 6.dp).height(8.dp).background(PillFill, CircleShape)) {
                            Box(Modifier.fillMaxHeight().fillMaxWidth((sleep.minutes / 720f).coerceIn(.02f,1f))
                                .background(Cyan, CircleShape))
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Small(clockTime(sleep.bed))
                            Small((if (sleep.nextDay) appText(R.string.next_day_alt) else "") + clockTime(sleep.wake))
                        }
                    }
                }
            }
            TileRow {
                Tile(appText(R.string.weight_tile), Topic.BODY, { log(LogType.WEIGHT) }) {
                    val weight = journal.weights.firstOrNull()
                    DashboardNumber(weight?.let { one(it.kg) } ?: "—", "kg")
                    val hint = when {
                        weight == null -> appText(R.string.log_weight_alt)
                        weight.cm == null -> appText(R.string.add_height_for_bmi)
                        else -> weight.bmi?.let { "BMI  " + one(it) } ?: appText(R.string.journal_bmi_unavailable)
                    }
                    Small(hint, if (weight == null) Purple else Muted, 12)
                    WeightTrend(journal.weights)
                }
                Tile(appText(R.string.mood), Topic.MIND, { log(LogType.MOOD) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            val mood = journal.mood
                            Text(mood?.displayLabel ?: appText(R.string.log_mood), fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold)
                            Small(if (mood == null) appText(R.string.how_are_you) else appText(R.string.log_again))
                        }
                        MoodOrb(journal.mood?.level ?: 3, Modifier.size(42.dp))
                    }
                }
            }
            TileRow {
                Tile(appText(R.string.water), Topic.WATER, { log(LogType.WATER) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            DashboardNumber(journal.water.toString(), "mL", if (journal.water >= 10000) 16 else 20)
                            Small(appText(R.string.add_water), Sky, 12)
                        }
                        WaterGlass(journal.water / 2000f, Modifier.size(46.dp))
                    }
                }
                Tile(appText(R.string.this_week), Topic.ACTIVITY, history) {
                    FittedWorkoutNumber(tileContentWidth, distanceKm(meters), "km", 23)
                    Small(appText(R.string.weekly_count, week.size), size = 12)
                }
            }
        }
        val pinAt = with(androidx.compose.ui.platform.LocalDensity.current) { 62.dp.roundToPx() }
        val pinned by remember(scroll, pinAt) { derivedStateOf { scroll.value > pinAt } }
        AnimatedVisibility(pinned, enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.fillMaxWidth().background(CanvasGray.copy(.97f)).padding(vertical = 9.dp),
                contentAlignment = Alignment.Center) { Text(appText(R.string.today), fontWeight = FontWeight.SemiBold) }
        }
    }
}

@Composable
private fun StepHero(
    steps: Int?, sensor: StepSensor, walked: Double?, active: Long, draftAction: String?,
    day: LocalDate, events: List<RhythmEvent>, schedule: () -> Unit, go: () -> Unit
) {
    val target = ((steps ?: 0) / STEP_GOAL.toFloat()).coerceIn(0f, 1f)
    val ratio by rememberedFill(target, 900)
    val compact = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 360
    Column(Modifier.fillMaxWidth().dashboardCard().padding(horizontal = DashboardInset, vertical = 12.dp)) {
        val request = sensor.enable
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f).then(if (request != null) Modifier.clickable(role = Role.Button,
                onClick = request) else Modifier)) {
                TopicLabel(Topic.STEPS, appText(R.string.steps_today))
                Spacer(Modifier.height(4.dp))
                val digits = steps?.let { String.format(Locale.US, "%,d", it) } ?: "—"
                DashboardNumber(digits, size = when {
                    compact && digits.length >= 6 -> 29
                    compact || digits.length >= 7 -> 34
                    else -> 40
                })
                if (steps != null) {
                    Small(appText(R.string.label_10_000), size = 12)
                    Box(Modifier.padding(vertical = 7.dp).widthIn(max = 156.dp).fillMaxWidth().height(6.dp)
                        .clip(CircleShape).background(PillFill)) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth(ratio).background(ActivityGradient, CircleShape))
                    }
                }
                val hint = sensor.label ?: if (steps == null) appText(R.string.waiting_steps) else appText(R.string.since_first_reading)
                Text(hint + if (request != null) " ›" else "", color = if (request != null) Sky else DashboardSecondary,
                    fontSize = 11.sp, lineHeight = 15.sp, letterSpacing = 0.sp)
            }
            Column(Modifier.pressClick(onClick = schedule), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(appText(R.string.rhythm_home), color = Ink, fontSize = 12.sp, lineHeight = 16.sp,
                    fontWeight = FontWeight.Bold, letterSpacing = 0.sp)
                RhythmDial(day, events, Modifier.size(if (compact) 110.dp else 120.dp), compact = true)
            }
        }
        HorizontalDivider(Modifier.padding(top = 6.dp, bottom = 10.dp), thickness = .5.dp, color = Hairline)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Small(appText(R.string.walked))
                WorkoutNumber(walked?.let(::distanceKm) ?: "—", "km", 15)
            }
            Box(Modifier.padding(end = 12.dp).size(.5.dp, 24.dp).background(Hairline))
            Column(Modifier.weight(1f)) {
                Small(appText(R.string.time_alt))
                DashboardNumber(activityMinutes(active), appText(R.string.min), 15)
            }
            // Leave room for the two metrics when a long sport name is shown.
            val shortAction = draftAction != null && compact
            val label = when {
                draftAction == null -> appText(R.string.start_alt_309)
                shortAction -> draftAction
                else -> appText(R.string.workout_link, draftAction)
            }
            Box(Modifier.widthIn(max = if (shortAction) 128.dp else 176.dp)
                .pressClick(.95f, onClick = go).background(ActivityGradient, CircleShape)
                .padding(horizontal = if (shortAction) 10.dp else 15.dp, vertical = 9.dp)) {
                Text(label, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                    fontSize = 13.sp, lineHeight = 18.sp, color = Color.White)
            }
        }
    }
}

@Composable
private fun TileRow(content: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(DashboardGap),
        content = content)
}

@Composable
private fun tileInset() = if (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 360) 10.dp else 14.dp

@Composable
private fun RowScope.Tile(
    title: String, topic: Topic, click: () -> Unit, extra: String = "",
    content: @Composable ColumnScope.() -> Unit
) {
    val compact = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 360
    val inset = tileInset()
    Column(Modifier.weight(1f).fillMaxHeight().heightIn(min = 152.dp)
        .pressClick(onClick = click).dashboardCard().padding(horizontal = inset, vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(if (compact) 26.dp else 30.dp).background(topic.color.copy(.12f), CircleShape),
                contentAlignment = Alignment.Center) {
                TopicIcon(topic, if (compact) 16.dp else 18.dp)
            }
            Text(title, Modifier.padding(start = if (compact) 5.dp else 8.dp).weight(1f),
                fontSize = if (compact) 13.sp else 13.5.sp, lineHeight = 18.sp, letterSpacing = 0.sp,
                fontWeight = FontWeight.SemiBold, color = Ink)
            if (extra.isNotEmpty()) Text(extra, Modifier.padding(start = 3.dp).updatedNumber(extra), color = topic.color,
                fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp)
        }
        Spacer(Modifier.weight(1f).heightIn(min = 16.dp))
        content()
    }
}

@Composable
private fun Small(label: String, color: Color = DashboardSecondary, size: Int = 11) {
    Text(label, fontSize = size.sp, lineHeight = (size + 5).sp, color = color, letterSpacing = 0.sp,
        maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun WeightTrend(entries: List<WeighIn>) {
    if (entries.size < 2) return
    val values = entries.map { it.kg }.reversed()
    Canvas(Modifier.fillMaxWidth().padding(top = 6.dp).height(21.dp)) {
        val min = values.min()
        val range = (values.max() - min).coerceAtLeast(.1)
        val dots = values.mapIndexed { i, v ->
            Offset((size.width-6)*i/values.lastIndex, size.height * (.85f - .7f*((v-min)/range).toFloat()))
        }
        dots.zipWithNext { a,b -> drawLine(Purple, a, b, 2.dp.toPx(), StrokeCap.Round) }
        drawCircle(Purple, 3.dp.toPx(), dots.last())
    }
}
