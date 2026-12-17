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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.flow.map

@Composable
internal fun ArchiveCalendar(kind: ArchiveKind, today: LocalDate, saved: List<Workout>, model: WorkoutViewModel) {
    val mood = kind == ArchiveKind.MOOD
    val thisMonth = YearMonth.from(today)
    var requested by rememberSaveable(kind) { mutableStateOf(thisMonth) }
    var preferredDay by rememberSaveable(kind) { mutableIntStateOf(today.dayOfMonth) }
    val target = minOf(requested, thisMonth)
    // Commit the month and its records together. A short month must not reset
    // a user's choice of the 29th, 30th or 31st when they navigate back.
    val loaded by key(kind) {
        remember(model, target) {
            model.archive.load(kind, target.atDay(1), target.atEndOfMonth()).map { target to it }
        }.collectAsStateWithLifecycle(initialValue = null)
    }
    val (month, data) = loaded ?: run {
        ArchiveTop(kind.title, model::back)
        return
    }
    val selected = minOf(today, month.atDay(minOf(preferredDay, month.lengthOfMonth())))
    val first = month.atDay(1)
    val offset = first.dayOfWeek.value - 1
    val completed = remember(saved) { saved.mapNotNull { it.planItemId }.toSet() }
    fun done(item: PlanItem) = if (item.kind == PlanKind.SPORT) item.id in completed else item.checked
    val plans = data.plans.groupBy { it.date }
    val feelings = data.moods.groupBy { it.day }
    val items = plans[selected.toString()].orEmpty()
    val entries = feelings[selected.toString()].orEmpty()
    Column {
        ArchiveTop(kind.title, model::back)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp, 6.dp, 16.dp, 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(Modifier.fillMaxWidth().background(CardSurface, archiveShape).padding(10.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton({ requested = requested.minusMonths(1) }) { Text(appText(R.string.prev), color = Sky) }
                    Text(appText(R.string.calendar_month, month.year, month.monthValue), fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    TextButton({ requested = minOf(thisMonth, requested.plusMonths(1)) }, enabled = target < thisMonth) {
                        Text(appText(R.string.next), color = if (target < thisMonth) Sky else Muted)
                    }
                }
                Row {
                    weekLabels.forEach { Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, color = Muted, fontSize = 12.sp) }
                }
                repeat((offset + month.lengthOfMonth() + 6) / 7) { row ->
                    Row {
                        repeat(7) { col ->
                            val day = 1 + row * 7 + col - offset
                            if (day !in 1..month.lengthOfMonth()) {
                                Spacer(Modifier.weight(1f))
                            } else {
                                val date = month.atDay(day)
                                val tasks = plans[date.toString()].orEmpty()
                                val moods = feelings[date.toString()].orEmpty()
                                val count = tasks.count(::done)
                                val ratio = if (tasks.isEmpty()) 0f else count.toFloat() / tasks.size
                                val active = selected == date
                                val info = when {
                                    mood -> appText(R.string.mood_count, moods.size)
                                    tasks.isEmpty() -> appText(R.string.no_plans)
                                    else -> appText(R.string.of_done, count, tasks.size)
                                }
                                Box(Modifier.weight(1f).height(48.dp).padding(2.dp)
                                    .clip(RoundedCornerShape(13.dp)).background(when {
                                        mood -> if (active) CanvasGray else Color.Transparent
                                        tasks.isEmpty() -> Color.Transparent
                                        else -> Iris.copy(alpha = .12f + ratio * .88f)
                                    }).then(if (active) Modifier.border(1.5.dp, Ink, RoundedCornerShape(13.dp)) else Modifier)
                                    .semantics { contentDescription = date.shortDate() + "，" + info }
                                    .selectable(active, enabled = date <= today, role = Role.Button) {
                                        requested = month
                                        preferredDay = day
                                    },
                                    contentAlignment = Alignment.Center) {
                                    Text(day.toString(), if (mood) Modifier.align(Alignment.TopCenter) else Modifier,
                                        fontWeight = if (active || date == today) FontWeight.Bold else FontWeight.Medium,
                                        color = when {
                                            date > today -> Color(0xffbabac1)
                                            !mood && ratio >= .55f -> Color.White
                                            date == today -> Sky
                                            else -> Ink
                                        }, fontSize = 14.sp)
                                    if (mood && moods.isNotEmpty()) MoodOrb(moods.last().level,
                                        Modifier.align(Alignment.BottomCenter).size(21.dp))
                                }
                            }
                        }
                    }
                }
                Row(Modifier.padding(horizontal = 6.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    if (mood) Text(appText(R.string.last_mood_of_each_day), color = Muted, fontSize = 12.sp)
                    else {
                        Box(Modifier.size(14.dp).border(1.dp, Subtle, RoundedCornerShape(4.dp)))
                        Text(appText(R.string.no_plans), fontSize = 12.sp, color = Muted, modifier = Modifier.weight(1f))
                        Text(appText(R.string.none_done), color = Muted, fontSize = 12.sp)
                        repeat(5) { Box(Modifier.size(14.dp).background(Iris.copy(alpha = .12f + it * .22f), RoundedCornerShape(4.dp))) }
                        Text(appText(R.string.all_done), color = Muted, fontSize = 12.sp)
                    }
                }
            }
            val summary = when {
                mood && entries.isNotEmpty() -> appText(R.string.mood_count_alt, entries.size)
                !mood && items.isNotEmpty() -> appText(R.string.plan_status, items.count(::done), items.size)
                else -> null
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(selected.shortDate() + appText(R.string.weekday_prefix) + weekLabels[selected.dayOfWeek.value - 1],
                    Modifier.weight(1f), fontSize = 17.sp, fontWeight = FontWeight.Bold)
                if (summary != null) {
                    val tint = if (mood) Iris else Rose
                    Text(summary, Modifier.background(tint.copy(alpha = .10f), CircleShape)
                        .padding(horizontal = 10.dp, vertical = 4.dp), color = if (mood) Iris else DeepCoral,
                        fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            Sheet {
                if (mood) {
                    if (entries.isEmpty()) Text(appText(R.string.no_mood_entries_for_this_date), color = Muted)
                    entries.forEachIndexed { index, entry ->
                        if (index != 0) HorizontalDivider(color = Subtle)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            MoodOrb(entry.level, Modifier.size(50.dp))
                            Text(entry.displayLabel, Modifier.weight(1f).padding(horizontal = 12.dp), fontWeight = FontWeight.Bold)
                            Text(timeOf(entry.at), color = Muted, fontSize = 14.sp)
                        }
                    }
                } else {
                    if (items.isEmpty()) Text(appText(R.string.no_plans_for_this_date), color = Muted)
                    items.forEachIndexed { index, item ->
                        if (index != 0) HorizontalDivider(color = Subtle)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(clockTime(item.minuteOfDay), color = Muted, fontSize = 14.sp)
                            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                Text(item.displayTitle, fontWeight = FontWeight.Bold)
                                if (item.displayTitle != item.kind.title) Text(item.kind.title, color = Muted, fontSize = 12.sp)
                            }
                            Text(if (done(item)) appText(R.string.done) else appText(R.string.none_done), color = if (done(item)) Green else Muted,
                                fontSize = 14.sp)
                        }
                    }
                }
            }
        }
    }
}
