package app.letsgogogo

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import java.util.Locale
import kotlin.math.roundToInt
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import java.time.YearMonth
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

internal val weekLabels get() = listOf(appText(R.string.mon), appText(R.string.tue), appText(R.string.wed), appText(R.string.thu), appText(R.string.fri), appText(R.string.sat), appText(R.string.sun))
internal val archiveShape = RoundedCornerShape(20.dp)
internal fun LocalDate.shortDate() = appText(R.string.short_date, monthValue, dayOfMonth)
internal fun timeOf(at: Long): String = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault())
    .format(DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT))
internal fun decimal(value: Double) = String.format(Locale.ROOT, "%.1f", value)
private fun PathTotal.rate(sport: Sport): String = when {
    meters <= 0.0 || locatedMs <= 0 -> appText(R.string.gps_distance)
    sport == Sport.CYCLE -> decimal(meters * 3600 / locatedMs) + " km/h"
    else -> appText(R.string.pace) + pacePerKm(locatedMs, meters)
}
private fun elapsed(ms: Long): String = when {
    ms < 60000 -> appText(R.string.elapsed_seconds, ms / 1000)
    ms < 3600000 -> appText(R.string.elapsed_minutes, ms / 60000) + if (ms / 1000 % 60 == 0L) appText(R.string.minute_suffix) else appText(R.string.extra_seconds, ms / 1000 % 60)
    else -> appText(R.string.elapsed_hours, ms / 3600000, ms / 60000 % 60)
}

@Composable
internal fun ArchivePage(scroll: ScrollState, today: LocalDate, monday: LocalDate, week: List<Workout>,
                         meters: Double, trends: ArchiveData?, model: WorkoutViewModel, records: () -> Unit) {
    fun open(kind: ArchiveKind) = model.show(Screen.Category(kind))

    DashboardColumn(scroll) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { DashboardTitle(appText(R.string.history)) }
            SettingsButton { model.show(Screen.Settings) }
        }
        ArchiveHeading(appText(R.string.trends))
        TrendCard(Topic.ACTIVITY, appText(R.string.this_week), appText(R.string.view_log), records) {
            val totals = week.groupBy { it.startDate }.mapValues { it.value.sumOf { w -> w.activeMs } }
            Text(if (week.isEmpty()) appText(R.string.no_workouts_saved_this_week) else
                appText(R.string.workout_total, week.size, elapsed(week.sumOf { it.activeMs })),
                fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium)
            MiniWeek(List(7) { totals[monday.plusDays(it.toLong()).toString()]?.toFloat() }, Coral, weekLabels)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(appText(R.string.total_distance), color = DashboardSecondary, fontSize = 13.sp, modifier = Modifier.weight(1f))
                DashboardNumber(distanceKm(meters), "km", 19, color = Coral)
            }
        }
        TrendCard(Topic.STEPS, appText(R.string.step_trends), "", { open(ArchiveKind.STEPS) }) {
            val data = trends ?: return@TrendCard Spacer(Modifier.height(113.dp))
            val (latest, previous) = data.steps.partition { it.day >= today.minusDays(6).toString() }
            val current = latest.map { it.count }.average().takeIf { latest.isNotEmpty() }?.roundToInt()
            val prior = previous.map { it.count }.average().takeIf { previous.isNotEmpty() }?.roundToInt()
            val delta = (current ?: 0) - (prior ?: 0)
            Text(when {
                data.steps.isEmpty() -> appText(R.string.no_steps_logged_in_the_past)
                latest.size < 7 || previous.size < 7 -> appText(R.string.averages_only_include_days_with_data)
                delta == 0 -> appText(R.string.your_daily_average_stayed_the_same)
                delta > 0 -> appText(R.string.daily_average_up_by_steps_this, delta)
                else -> appText(R.string.daily_average_down_by_steps_this, -delta)
            }, fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium)
            val max = maxOf(current ?: 0, prior ?: 0, 1).toFloat()
            StepBar(appText(R.string.last_7_days), latest.size, current, max, Coral)
            StepBar(appText(R.string.prior_7_days), previous.size, prior, max, Color(0xffaaaab1))
        }
        TrendCard(Topic.SLEEP, appText(R.string.sleep_patterns), "", { open(ArchiveKind.SLEEP) }) {
            val data = trends ?: return@TrendCard Spacer(Modifier.height(84.dp))
            val nights = data.nights.associate { it.day to SleepPeriod(it.bed, it.wake).minutes.toFloat() }
            val dates = List(7) { today.minusDays(6L - it) }
            Text(if (nights.isEmpty()) appText(R.string.no_sleep_logged_in_the_past)
                else appText(R.string.sleep_average, nights.size) +
                    SleepPeriod(0, nights.values.average().roundToInt()).durationText() + appText(R.string.period),
                fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium)
            MiniWeek(dates.map { nights[it.toString()] }, Cyan, dates.map { weekLabels[it.dayOfWeek.value - 1] })
        }
        ArchiveHeading(appText(R.string.health_activity), Modifier.padding(top = 14.dp))
        Column(Modifier.fillMaxWidth().dashboardCard(TrendShape)) {
            CategoryRow(Topic.ACTIVITY, appText(R.string.workouts), records)
            CategoryRow(Topic.STEPS, appText(R.string.steps), { open(ArchiveKind.STEPS) })
            CategoryRow(Topic.SLEEP, appText(R.string.sleep), { open(ArchiveKind.SLEEP) })
            CategoryRow(Topic.BODY, appText(R.string.weight_bmi), { open(ArchiveKind.WEIGHT) })
            CategoryRow(Topic.WATER, appText(R.string.water), { open(ArchiveKind.WATER) })
            CategoryRow(Topic.PLAN, appText(R.string.plan_history), { open(ArchiveKind.PLANS) })
            CategoryRow(Topic.MIND, appText(R.string.mood), { open(ArchiveKind.MOOD) }, last = true)
        }
    }
}

@Composable
private fun ArchiveHeading(title: String, modifier: Modifier = Modifier) {
    Text(title, modifier.padding(start = 4.dp), color = Ink, letterSpacing = (-.4).sp, fontSize = 20.sp, fontWeight = FontWeight.Bold)
}

@Composable
private fun CategoryRow(topic: Topic, title: String, open: () -> Unit, last: Boolean = false) {
    Row(Modifier.fillMaxWidth().pressClick(.985f, onClick = open)
        .padding(horizontal = 16.dp).heightIn(min = 54.dp), verticalAlignment = Alignment.CenterVertically) {
        TopicIcon(topic, 20.dp)
        Text(title, Modifier.padding(start = 12.dp).weight(1f), fontSize = 16.sp)
        DashboardChevron()
    }
    if (!last) HorizontalDivider(Modifier.padding(horizontal = DashboardInset), thickness = .5.dp, color = Hairline)
}

@Composable
private fun TrendCard(topic: Topic, title: String, action: String, open: () -> Unit,
                      content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().pressClick(.985f, onClick = open).dashboardCard(TrendShape)
        .padding(DashboardInset), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TopicLabel(topic, title)
            Spacer(Modifier.weight(1f))
            if (action.isNotEmpty()) Text(action, Modifier.padding(end = 3.dp),
                color = DashboardSecondary, fontSize = 12.sp, lineHeight = 18.sp)
            DashboardChevron()
        }
        content()
    }
}

@Composable
private fun MiniWeek(values: List<Float?>, color: Color, labels: List<String>) {
    val max = values.filterNotNull().maxOrNull()?.coerceAtLeast(1f) ?: 1f
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        values.forEachIndexed { index, value ->
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Box(Modifier.size(20.dp, 38.dp), contentAlignment = Alignment.BottomCenter) {
                    Box(Modifier.width(11.dp).height(if (value == null) 3.dp else (6 + value / max * 32).dp)
                        .background(if (value == null) PillFill else color, CircleShape))
                }
                Text(labels[index], fontSize = 11.sp, color = DashboardSecondary, lineHeight = 14.sp)
            }
        }
    }
}

@Composable
private fun StepBar(title: String, days: Int, steps: Int?, max: Float, tint: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(appText(R.string.logged_days, title, days), color = if (tint == Coral) Coral else DashboardSecondary,
            fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.weight(1f))
        Text(appText(R.string.steps_per_day, steps ?: "—"), fontSize = 13.sp, lineHeight = 16.sp,
            color = if (tint == Coral) Ink else DashboardSecondary, fontWeight = FontWeight.SemiBold)
    }
    Box(Modifier.fillMaxWidth().height(10.dp).background(PillFill, CircleShape)) {
        if (steps != null) Box(Modifier.fillMaxHeight().fillMaxWidth(steps / max).background(tint, CircleShape))
    }
}

@Composable
internal fun ArchiveTop(title: String, back: () -> Unit, add: (() -> Unit)? = null) {
    Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp).heightIn(min = 52.dp), contentAlignment = Alignment.Center) {
        TextButton(back, Modifier.align(Alignment.CenterStart), contentPadding = PaddingValues(4.dp)) {
            LineIcon(Symbol.BACK, Sky, Modifier.size(16.dp))
            Text(appText(R.string.back), color = Sky, fontSize = 16.sp)
        }
        Text(title, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        if (add != null) TextButton(add, Modifier.align(Alignment.CenterEnd)) {
            Text(appText(R.string.add), color = Sky, fontSize = 15.sp)
        }
    }
}

@Composable
internal fun HistoryPage(scroll: ScrollState, monday: LocalDate, week: List<Workout>, selectedDay: String?,
                         hasNext: Boolean, model: WorkoutViewModel, changeWeek: (Int) -> Unit,
                         select: (String?) -> Unit, open: (Workout) -> Unit) {
    val paths by key(monday) {
        remember { model.archive.paths(monday) }.collectAsStateWithLifecycle(initialValue = null)
    }
    val signatures by key(monday) {
        produceState<Map<Long, WorkoutSignature>>(emptyMap(), week) {
            value = model.signatures(week)
        }
    }
    val filtered = if (selectedDay == null) week else week.filter { it.startDate == selectedDay }
    Column {
        ArchiveTop(appText(R.string.workouts), model::back)
        Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(16.dp, 6.dp, 16.dp, 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.fillMaxWidth().background(CardSurface, archiveShape).padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${monday.shortDate()} – ${monday.plusDays(6).shortDate()}", fontWeight = FontWeight.Bold)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton({ changeWeek(1) }) { Text(appText(R.string.prev_alt), color = Sky) }
                    TextButton({ select(null) }) { Text(appText(R.string.all_week), color = if (selectedDay == null) Coral else Sky) }
                    TextButton({ changeWeek(-1) }, enabled = hasNext) { Text(appText(R.string.next_alt), color = if (hasNext) Sky else Muted) }
                }
                Row {
                    weekLabels.forEachIndexed { i, label ->
                        val date = monday.plusDays(i.toLong())
                        val day = date.toString()
                        val active = day == selectedDay
                        Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                            .background(if (active) CoralTint else Color.Transparent)
                            .selectable(active, role = Role.Button) { select(if (active) null else day) }
                            .padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(label, fontSize = 12.sp, color = Muted)
                            Text(date.dayOfMonth.toString(), fontWeight = FontWeight.Bold, color = if (active) DeepCoral else Ink)
                            Box(Modifier.size(5.dp).background(if (week.any { it.startDate == day }) Coral else Subtle, CircleShape))
                        }
                    }
                }
            }
            Text((if (selectedDay == null) appText(R.string.all_week) else appText(R.string.day_alt)) + appText(R.string.workout_count, filtered.size) +
                elapsed(filtered.sumOf { it.activeMs }), Modifier.padding(start = 4.dp), color = Muted, fontSize = 14.sp)
            if (filtered.isEmpty()) Sheet {
                Text(when {
                    selectedDay != null -> appText(R.string.no_workouts_on_this_day)
                    hasNext -> appText(R.string.no_workouts_that_week)
                    else -> appText(R.string.no_workouts_this_week)
                }, color = Muted)
            }
            val showIcon = LocalConfiguration.current.screenWidthDp / LocalDensity.current.fontScale >= 370f
            filtered.forEach { workout ->
                val pending = paths == null && workout.trackingKey != null
                val path = paths?.get(workout.id)?.takeIf { it.locatedMs > 0 }
                Row(Modifier.fillMaxWidth().pressClick(.985f) { open(workout) }
                    .background(CardSurface, archiveShape).padding(horizontal = 14.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    if (showIcon) {
                        val tint = workout.sport.signatureInk
                        Box(Modifier.size(36.dp).background(tint.copy(.12f), CircleShape), contentAlignment = Alignment.Center) {
                            LineIcon(workout.sport.symbol(), tint, Modifier.size(22.dp))
                        }
                        Spacer(Modifier.width(10.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(workout.sport.displayName, fontWeight = FontWeight.Bold)
                        Text(dateLabel(workout) + if (path == null) "" else " · " + elapsed(workout.activeMs),
                            color = Muted, fontSize = 12.sp)
                    }
                    if (pending) {
                        // Keep the row and its tap target stable without guessing the main metric.
                        Box(Modifier.height(44.dp), contentAlignment = Alignment.CenterEnd) {
                            Spacer(Modifier.size(72.dp, 16.dp).background(InputSurface, CircleShape))
                        }
                    } else Column(horizontalAlignment = Alignment.End) {
                        Digits(if (path == null) duration(workout.activeMs) else distanceKm(path.meters) + " km", 18)
                        Text(path?.rate(workout.sport) ?: appText(R.string.duration), color = Muted, fontSize = 12.sp)
                    }
                    Spacer(Modifier.width(12.dp))
                    val signature = signatures[workout.id]
                    if (signature == null) Spacer(Modifier.size(44.dp))
                    else SignatureGraphic(workout.sport, signature, 44.dp)
                }
            }
        }
    }
}
