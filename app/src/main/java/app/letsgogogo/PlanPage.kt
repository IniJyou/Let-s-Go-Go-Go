package app.letsgogogo

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.draw.drawBehind
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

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
    check: (Long) -> Unit, start: (PlanItem) -> Unit, returnTo: (Workout) -> Unit
) {
    val draft = workouts.firstOrNull { it.draftSlot != null }
    val linked = workouts.filter { it.planItemId != null }.associateBy { it.planItemId }
    val done = items.count { it.checked || linked[it.id]?.phase == Phase.SAVED }
    Column {
        DetailBar(appText(R.string.plans), back, if (items.isEmpty()) null else appText(R.string.add_alt_199), submit = add)
        DetailBody {
            if (items.isEmpty()) {
                DetailCard {
                    Box(Modifier.size(52.dp).background(Rose.copy(.12f), CircleShape), contentAlignment = Alignment.Center) {
                        TopicIcon(Topic.PLAN, 27.dp)
                    }
                    Text(appText(R.string.no_plans_yet), fontSize = 21.sp, fontWeight = FontWeight.Bold)
                    Text(appText(R.string.plan_workouts_meals_sleep_and_medication), color = Muted, fontSize = 14.sp)
                    ActionPill(appText(R.string.new_plan), add, Modifier.fillMaxWidth())
                }
            } else {
                val progress by rememberedFill(done.toFloat() / items.size, 420)
                Row(Modifier.fillMaxWidth().dashboardCard().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(day.format(DateTimeFormatter.ofPattern(appText(R.string.full_date), DisplayOptions.locale)),
                            color = Muted, fontSize = 13.sp)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(appText(R.string.done_alt), fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                            DashboardNumber(done.toString(), appText(R.string.plan_total, items.size), 30)
                        }
                    }
                    Box(Modifier.size(62.dp), contentAlignment = Alignment.Center) {
                        Canvas(Modifier.size(54.dp)) {
                            val stroke = Stroke(6.dp.toPx(), cap = StrokeCap.Round)
                            drawCircle(Rose.copy(.10f), style = stroke)
                            drawArc(Rose, -90f, progress * 360, false, style = stroke)
                        }
                        TopicIcon(Topic.PLAN, 24.dp)
                    }
                }
                Column {
                    items.forEachIndexed { index, item ->
                        key(item.id) {
                            val session = linked[item.id]
                            val complete = item.checked || session?.phase == Phase.SAVED
                            val busy = session != null && session.phase != Phase.SAVED
                            val tint = item.kind.tint
                            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                                Column(Modifier.width(64.dp).fillMaxHeight().drawBehind {
                                    val x = 24.dp.toPx()
                                    if (index > 0) drawLine(Hairline, Offset(x, 0f), Offset(x, 9.dp.toPx()), 1.dp.toPx())
                                    if (index < items.lastIndex) drawLine(Hairline, Offset(x, 53.dp.toPx()),
                                        Offset(x, size.height), 1.dp.toPx())
                                }.padding(top = 12.dp)) {
                                    Text(clockTime(item.minuteOfDay), fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp, letterSpacing = 0.sp)
                                    Box(Modifier.padding(start = 20.dp, top = 4.dp).size(8.dp).background(tint, CircleShape))
                                }
                                Column(Modifier.weight(1f).padding(bottom = 12.dp).dashboardCard()
                                    .padding(start = 13.dp, end = 13.dp, top = 7.dp, bottom = 10.dp)) {
                                    Row(Modifier.fillMaxWidth().heightIn(min = 46.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Box(Modifier.size(30.dp).background(tint.copy(.12f), CircleShape),
                                            contentAlignment = Alignment.Center) {
                                            if (item.kind == PlanKind.SLEEP) TopicIcon(Topic.SLEEP, 18.dp)
                                            else LineIcon(item.sport?.symbol() ?: item.kind.icon, tint, Modifier.size(18.dp))
                                        }
                                        Text(item.kind.title, Modifier.weight(1f).padding(start = 7.dp),
                                            fontWeight = FontWeight.SemiBold, color = tint, fontSize = 14.sp)
                                        if (!busy) TextButton({ edit(item) }, contentPadding = PaddingValues(0.dp)) {
                                            Text(appText(R.string.edit), color = Sky, fontSize = 14.sp)
                                        }
                                    }
                                    Text(item.displayTitle, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                                    if (item.kind == PlanKind.SLEEP) {
                                        val wake = item.wakeMinute
                                        Text(if (wake == null) appText(R.string.set_a_wake_time) else {
                                            val period = SleepPeriod(item.minuteOfDay, wake)
                                            (if (period.nextDay) appText(R.string.next_day_alt) else "") + clockTime(wake) + appText(R.string.wake) + period.durationText()
                                        }, color = Muted, fontSize = 13.sp, lineHeight = 18.sp)
                                    }
                                    if (item.kind == PlanKind.SPORT && !complete) {
                                        Spacer(Modifier.height(10.dp))
                                        ActionPill(draft?.draftActionLabel ?: appText(R.string.start_workout), {
                                            if (draft != null) returnTo(draft) else start(item)
                                        }, Modifier.fillMaxWidth())
                                    } else {
                                        val toggle = if (item.kind == PlanKind.SPORT) Modifier else
                                            Modifier.toggleable(value = complete, role = Role.Checkbox) { check(item.id) }
                                        Row(Modifier.fillMaxWidth().then(toggle).heightIn(min = 48.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Box(Modifier.size(21.dp).background(if (complete) SportGreen else CardSurface, CircleShape)
                                                .border(1.5.dp, if (complete) SportGreen else Color(0xffbdbdc6), CircleShape),
                                                contentAlignment = Alignment.Center) {
                                                if (complete) Text("✓", color = Color.White, fontWeight = FontWeight.Bold,
                                                    fontSize = 14.sp, lineHeight = 17.sp)
                                            }
                                            Text(if (complete) appText(R.string.done_alt_211) else appText(R.string.mark_done), color = if (complete) Green else Muted,
                                                fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
