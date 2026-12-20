package app.letsgogogo

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.*
import androidx.compose.ui.text.style.TextAlign
import java.util.Locale
import kotlin.math.roundToInt
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import kotlinx.coroutines.flow.map

private data class MetricWindow(
    val span: Span, val start: LocalDate, val end: LocalDate, val data: ArchiveData
)

@Composable
internal fun MetricPage(page: Screen.Category, today: LocalDate, model: WorkoutViewModel) {
    val kind = page.kind
    var requestedSpan by rememberSaveable(kind) { mutableStateOf(page.span) }
    var back by rememberSaveable(kind) { mutableIntStateOf(0) }
    val range = requestedSpan
    val (from, to) = range.window(today, back)
    // Retain the last complete window while Room switches queries. Only a real
    // query result may show an empty chart, and its dates must match its samples.
    val loaded by key(kind) {
        remember(model, range, from, to) {
            model.archive.load(kind, from, to).map { MetricWindow(range, from, to, it) }
        }.collectAsStateWithLifecycle(initialValue = null)
    }
    val (span, start, end, data) = loaded ?: run {
        ArchiveTop(kind.title, model::back, null)
        return
    }
    val points = remember(data, span, start) { data.samples(kind, span, start) }
    val revision = model.metricSaveRevision
    var picked by rememberSaveable(kind, start, span) { mutableIntStateOf(-1) }
    var pickedAt by rememberSaveable(kind, start, span) { mutableIntStateOf(revision) }
    // Keep following the latest point through Room's next emission. In the day
    // view, a new drink or weigh-in appends a point after the save completes.
    val cursor = if (pickedAt != revision && points.lastOrNull()?.value != null) points.lastIndex else picked
    fun select(index: Int) {
        picked = index
        pickedAt = revision
    }
    val scroll = rememberScrollState()
    LaunchedEffect(revision) {
        if (pickedAt != revision) scroll.scrollTo(0)
    }
    val selected = points.getOrNull(cursor)
    val recent = points.lastOrNull { it.value != null }
    val focus = selected ?: recent
    val weight = kind == ArchiveKind.WEIGHT
    val sleep = kind == ArchiveKind.SLEEP
    val water = kind == ArchiveKind.WATER
    val dailyDrink = span == Span.DAY && water
    val samples = points.filter { it.value != null }
    val days = samples.sumOf { it.count }
    val number = when {
        selected != null -> selected.value
        weight -> data.weights.lastOrNull()?.kg
        samples.isEmpty() -> null
        dailyDrink -> samples.sumOf { it.value!! }
        else -> samples.sumOf { it.value!! * it.count } / days
    }
    val value = when {
        number == null -> "—"
        weight -> decimal(number)
        sleep -> SleepPeriod(0, number.roundToInt()).durationText()
        else -> String.format(Locale.US, "%,d", number.roundToInt())
    }
    val unit = when (kind) {
        ArchiveKind.WEIGHT -> "kg"
        ArchiveKind.WATER -> "mL"
        ArchiveKind.STEPS -> appText(R.string.steps_unit)
        else -> ""
    }
    val missing = if (span == Span.HALF) appText(R.string.no_data_this_month) else appText(R.string.no_data_this_day)
    val label = when {
        selected != null && selected.value == null -> kind.title
        selected != null && span == Span.HALF -> appText(R.string.monthly_average_days, selected.count)
        selected != null && dailyDrink -> appText(R.string.water_intake)
        weight && selected == null -> appText(R.string.latest_weight)
        weight -> appText(R.string.weight)
        selected != null || span == Span.DAY -> if (sleep) appText(R.string.sleep_logged) else appText(R.string.day_total)
        else -> appText(R.string.daily_average_days, days)
    }
    fun stamp(date: LocalDate) = (if (date.year != today.year) appText(R.string.year_prefix, date.year) else "") + date.shortDate()
    val caption = when {
        selected != null && span == Span.HALF -> appText(R.string.selected_month, selected.date.year, selected.date.monthValue)
        weight && selected == null && data.weights.isNotEmpty() -> data.weights.last().let {
            stamp(LocalDate.parse(it.day)) + "  " + timeOf(it.at)
        }
        selected != null -> stamp(selected.date) + (selected.at?.let { "  " + timeOf(it) } ?: "")
        start == end -> stamp(start)
        else -> stamp(start) + " – " + stamp(end)
    }
    val editor = when (kind) {
        ArchiveKind.WEIGHT -> LogType.WEIGHT
        ArchiveKind.SLEEP -> LogType.SLEEP
        ArchiveKind.WATER -> LogType.WATER
        else -> null
    }
    Column {
        ArchiveTop(kind.title, model::back, if (editor == null || back > 0) null else {
            { model.show(Screen.Entry(editor, page)) }
        })
        Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(16.dp, 8.dp, 16.dp, 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.fillMaxWidth().background(if (darkUi) CardSurface else Color(0xffe3e3ea), RoundedCornerShape(11.dp)).padding(3.dp)) {
                val position by animateFloatAsState(range.ordinal.toFloat(),
                    tween(260, easing = PageEase), label = "图表时间范围")
                Box(Modifier.matchParentSize().drawBehind {
                    val width = size.width / Span.entries.size
                    drawRoundRect(if (darkUi) Color(0xff464750) else Color.White, Offset(width * position, 0f), Size(width, size.height),
                        CornerRadius(9.dp.toPx()))
                })
                Row {
                    Span.entries.forEach { item ->
                        val active = item == range
                        Box(Modifier.weight(1f).heightIn(min = 34.dp)
                            .pressSelect(active, Role.Tab) {
                                if (span == item && back == 0) select(-1)
                                requestedSpan = item
                                back = 0
                            },
                            contentAlignment = Alignment.Center) {
                            Text(item.title, fontSize = 14.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium)
                        }
                    }
                }
            }
            Column(Modifier.padding(horizontal = 4.dp)) {
                Text(label, color = Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Row(Modifier.heightIn(min = if (sleep) 35.dp else 42.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (selected != null && number == null) {
                        Text(missing, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                    } else {
                        Digits(value, if (sleep) 29 else 36, if (cursor < 0) Modifier.updatedNumber(value) else Modifier)
                        if (unit.isNotEmpty() && number != null) Text(unit, Modifier.align(Alignment.Bottom)
                            .padding(start = 6.dp, bottom = 3.dp), color = Muted, fontSize = 16.sp)
                    }
                }
                Text(caption, color = Muted, fontSize = 13.sp)
            }
            Column(Modifier.fillMaxWidth().background(CardSurface, archiveShape).padding(12.dp)) {
                val reading = if (number == null) appText(R.string.not_logged) else "$value $unit"
                MetricChart(kind, points, span, cursor, "$caption $reading", ::select)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    TextButton({ back++ }) { Text(appText(R.string.period_prev, span.interval), color = Sky) }
                    if (cursor >= 0 || back > 0) {
                        TextButton({ if (cursor < 0) back = 0; select(-1) }) {
                            Text(if (cursor < 0) appText(R.string.latest) else appText(R.string.summary), color = Sky)
                        }
                    } else {
                        Text(when {
                            samples.isEmpty() -> ""
                            points.size > 1 -> appText(R.string.drag_to_view)
                            else -> appText(R.string.today_alt)
                        }, color = Muted, fontSize = 12.sp)
                    }
                    TextButton({ back = (back - 1).coerceAtLeast(0) }, enabled = back > 0) {
                        Text(appText(R.string.period_next, span.interval), color = if (back > 0) Sky else Muted)
                    }
                }
            }
            when {
                weight -> BmiPanel(focus?.weight, selected != null && span == Span.HALF,
                    selected != null && selected.value == null)
                sleep -> SleepReport(focus, data.plans, end, span == Span.HALF)
                kind == ArchiveKind.STEPS && span == Span.DAY ->
                    Text(appText(R.string.only_daily_step_totals_are_saved), color = Muted, fontSize = 13.sp)
                dailyDrink && data.drinks.isNotEmpty() -> Sheet {
                    Text(appText(R.string.drinks, data.drinks.size), fontWeight = FontWeight.Bold)
                    data.drinks.forEach { drink ->
                        Row {
                            Text(timeOf(drink.at), Modifier.weight(1f), color = Muted)
                            Text("${drink.ml} mL", color = Sky)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SleepReport(sample: Sample?, plans: List<PlanItem>, end: LocalDate, monthly: Boolean) {
    if (monthly) {
        Text(appText(R.string.bars_show_monthly_average_bedtimes_and), color = Muted, fontSize = 13.sp)
        return
    }
    val date = sample?.date ?: end
    fun interval(bed: Int, wake: Int) = clockTime(bed) + (if (wake < bed) appText(R.string.next_day) else " – ") + clockTime(wake)
    val matching = plans.filter { item ->
        item.wakeMinute?.let { wake ->
            LocalDate.parse(item.date).plusDays(if (wake < item.minuteOfDay) 1L else 0L) == date
        } ?: false
    }
    Sheet {
        Text(date.shortDate() + appText(R.string.by_wake_date), color = Muted, fontSize = 13.sp)
        val actual = sample?.wake?.toInt()?.let { wake ->
            interval(Math.floorMod(wake - sample.value!!.roundToInt(), 1440), wake)
        }
        Text(appText(R.string.actual) + (actual ?: appText(R.string.not_logged)), color = Aqua, fontWeight = FontWeight.Bold)
        if (matching.isEmpty()) Text(appText(R.string.plan_none), color = Muted)
        matching.forEach { Text(appText(R.string.plan) + interval(it.minuteOfDay, it.wakeMinute!!), color = Muted) }
    }
}

@Composable
private fun BmiPanel(sample: WeighIn?, monthly: Boolean, missing: Boolean) {
    val entry = sample.takeUnless { monthly }
    val bmi = entry?.bmi
    val limits = listOf(0.0, 18.5, 24.0, 28.0, 32.0, 45.0)
    val colors = listOf(Sky, Color(0xff34c759), Color(0xffffcc00), Color(0xffff9500), Coral)
    Sheet {
        Text(appText(R.string.body_mass_index) + (entry?.cm?.let { appText(R.string.height_cm, decimal(it)) } ?: ""),
            fontSize = 13.sp, color = Muted)
        if (bmi == null) {
            Text(when {
                missing && monthly -> appText(R.string.no_weigh_ins_this_month)
                missing -> appText(R.string.no_weigh_ins_that_day)
                monthly -> appText(R.string.select_day_week_or_month_for)
                entry == null -> appText(R.string.log_your_weight_and_height_to)
                entry.cm != null -> appText(R.string.journal_bmi_unavailable)
                else -> appText(R.string.no_height_recorded_for_this_entry)
            }, color = Muted, fontSize = 14.sp)
        } else {
            Digits(decimal(bmi), 30)
            val index = (limits.indexOfLast { it <= bmi }).coerceIn(0, 4)
            val part = ((bmi - limits[index]) / (limits[index + 1] - limits[index])).coerceIn(.04, .96)
            // Align each threshold with the gap it labels, even on narrow screens.
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    colors.forEachIndexed { i, color ->
                        BoxWithConstraints(Modifier.weight(1f).height(16.dp), contentAlignment = Alignment.CenterStart) {
                            Box(Modifier.fillMaxWidth().height(8.dp).background(color, CircleShape))
                            if (i == index) Box(Modifier.offset(x = (maxWidth * part.toFloat() - 8.dp)
                                .coerceIn(0.dp, maxWidth - 16.dp)).size(16.dp)
                                .background(color, CircleShape).border(2.dp, CardSurface, CircleShape))
                        }
                    }
                }
                Row(Modifier.fillMaxWidth()) {
                    Spacer(Modifier.weight(.5f))
                    listOf("18.5", "24", "28", "32").forEach {
                        Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, color = Muted, fontSize = 12.sp)
                    }
                    Spacer(Modifier.weight(.5f))
                }
            }
        }
    }
}
