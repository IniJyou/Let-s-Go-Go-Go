package app.letsgogogo

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import kotlin.math.*

internal data class ShiftOptions(
    val available: List<PlanItem>, val locked: List<PlanItem>, val linked: Set<Long>
)

// Both screens use the same eligibility rules as the save transaction.
@Composable
internal fun rememberShiftOptions(plans: List<PlanItem>, workouts: List<Workout>) = remember(plans, workouts) {
    val linked = workouts.mapNotNull { w -> w.planItemId?.let { it to w } }.toMap()
    val (available, locked) = plans.partition { plan ->
        // If neither direction permits one step, a longer shift would cross midnight too.
        plan.canShift(linked[plan.id]) && (validShift(plan.minuteOfDay, plan.wakeMinute, DIAL_STEP) ||
            validShift(plan.minuteOfDay, plan.wakeMinute, -DIAL_STEP))
    }
    ShiftOptions(available, locked, linked.keys)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PlanShiftPage(
    day: LocalDate, plans: List<PlanItem>, workouts: List<Workout>, night: SleepLog?,
    previousPlans: List<PlanItem>, back: () -> Unit, save: (List<PlanItem>, Int) -> Unit
) {
    val (available, locked, linked) = rememberShiftOptions(plans, workouts)
    if (available.isEmpty()) {
        // The day or the underlying records may change while this page is open.
        Column {
            DetailBar(appText(R.string.edit_time), back)
            DetailBody {
                DetailCard { Text(appText(R.string.shift_none), color = Muted, fontSize = 15.sp) }
            }
        }
        return
    }
    var picked by rememberSaveable(day) { mutableStateOf(emptyList<Long>()) }
    var amount by rememberSaveable(day) { mutableIntStateOf(0) }
    var preview by remember(day) { mutableStateOf(false) }
    var typing by remember(day) { mutableStateOf(false) }
    val selected = available.filter { it.id in picked }
    val changes = selected.associate { it.id to it.shiftedBy(amount) }
    val invalid = selected.firstOrNull { changes[it.id] == null }
    val revised = plans.map { changes[it.id] ?: it }.sortedBy { it.minuteOfDay }
    val sameTime = revised.groupBy { it.minuteOfDay }.values.any { group ->
        group.size > 1 && group.any { it.id in changes }
    }
    val ready = selected.isNotEmpty() && amount != 0 && invalid == null
    val tint = if (amount < 0) Cyan else Coral

    Column {
        DetailBar(appText(R.string.edit_time), back, appText(R.string.save), ready, cancel = true) {
            save(selected, amount)
        }
        DetailBody {
            DetailCard {
                TimeKnob(amount, tint, { amount = it }, { typing = true })
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ShiftButton(R.string.shift_minus, Cyan) { amount = max(-MINUTES_PER_DAY, amount - 15) }
                    ShiftButton(R.string.shift_zero, Muted) { amount = 0 }
                    ShiftButton(R.string.shift_plus, Coral) { amount = min(MINUTES_PER_DAY, amount + 15) }
                }
                if (invalid != null) Text(appText(R.string.shift_blocked, invalid.displayTitle),
                    fontSize = 14.sp, color = DeepCoral)
                else if (sameTime && ready) Text(appText(R.string.shift_same), color = Muted, fontSize = 14.sp)
            }
            Row(Modifier.fillMaxWidth().padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(appText(R.string.shift_pick), fontWeight = FontWeight.Bold)
                    Text(appText(R.string.shift_count, selected.size), color = Muted, fontSize = 12.sp)
                }
                TextButton({ preview = true }, enabled = ready) {
                    Text(appText(R.string.shift_preview) + " ›", color = if (ready) Sky else Muted)
                }
            }
            Column(Modifier.fillMaxWidth().dashboardCard()) {
                available.forEach { plan ->
                    val on = plan.id in changes
                    ShiftRow(plan, on, changes[plan.id], tint) {
                        picked = if (on) picked - plan.id else picked + plan.id
                    }
                }
            }
            if (locked.isNotEmpty()) {
                Text(appText(R.string.shift_other), Modifier.padding(start = 4.dp), color = Muted, fontSize = 13.sp)
                Column(Modifier.fillMaxWidth().dashboardCard()) {
                    locked.forEach { plan ->
                        val reason = when {
                            plan.checked -> R.string.done_alt_211
                            plan.id in linked -> R.string.shift_linked
                            else -> R.string.shift_fixed
                        }
                        ShiftRow(plan, false, null, Muted, appText(reason)) {}
                    }
                }
            }
        }
    }
    if (preview && ready) DetailDialog(appText(R.string.shift_preview), appText(R.string.close),
        { preview = false }, { preview = false }, showCancel = false) {
        RhythmClock(day, revised, workouts, night, previousPlans, Modifier.fillMaxWidth().aspectRatio(1f))
    }
    if (typing) {
        var earlier by remember { mutableStateOf(amount < 0) }
        var value by remember { mutableStateOf(if (amount == 0) "" else abs(amount).toString()) }
        val minutes = value.toIntOrNull()?.takeIf { it in 0..MINUTES_PER_DAY && it % DIAL_STEP == 0 }
        DetailDialog(appText(R.string.edit_time), appText(R.string.shift_confirm), { typing = false }, {
            if (minutes != null) amount = if (earlier) -minutes else minutes
            typing = false
        }, enabled = minutes != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Choice(appText(R.string.shift_early), earlier, Modifier.weight(1f), Cyan) { earlier = true }
                Choice(appText(R.string.shift_late), !earlier, Modifier.weight(1f)) { earlier = false }
            }
            FormField(appText(R.string.shift_units), value, { value = it.filter(Char::isDigit).take(4) },
                type = KeyboardType.Number, invalid = value.isNotEmpty() && minutes == null)
            Text(appText(R.string.shift_step), color = Muted, fontSize = 13.sp)
        }
    }
}

@Composable
private fun RowScope.ShiftButton(id: Int, color: Color, action: () -> Unit) {
    Box(Modifier.weight(1f).heightIn(min = 48.dp).background(color.copy(.10f), CircleShape)
        .pressClick(onClick = action), contentAlignment = Alignment.Center) {
        Text(appText(id), color = color, fontSize = 14.sp, fontWeight = FontWeight.Bold,
            letterSpacing = 0.sp, textAlign = TextAlign.Center)
    }
}

@Composable
private fun ShiftRow(plan: PlanItem, on: Boolean, moved: PlanItem?, tint: Color, reason: String? = null,
                     toggle: () -> Unit) {
    val row = Modifier.fillMaxWidth().background(if (on) tint.copy(.045f) else Color.Transparent)
        .toggleable(on, enabled = reason == null, role = Role.Checkbox) { toggle() }
        .heightIn(min = 62.dp).padding(horizontal = 12.dp, vertical = 10.dp)
    Layout(modifier = row, content = {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            Box(Modifier.size(21.dp).background(if (on) tint else CanvasGray, CircleShape)
                .border(1.dp, if (on) tint else Muted.copy(.3f), CircleShape), contentAlignment = Alignment.Center) {
                if (on) Canvas(Modifier.size(14.dp)) {
                    val joint = Offset(size.width * .38f, size.height * .76f)
                    drawLine(Color.White, Offset(size.width * .1f, center.y), joint, 2.dp.toPx(), StrokeCap.Round)
                    drawLine(Color.White, joint, Offset(size.width * .9f, size.height * .2f), 2.dp.toPx(), StrokeCap.Round)
                }
            }
            val color = if (reason == null) plan.kind.tint else Muted
            Box(Modifier.background(color.copy(.11f), CircleShape).padding(6.dp)) {
                LineIcon(plan.sport?.symbol() ?: plan.kind.icon, color, Modifier.size(16.dp))
            }
            Column {
                Text(plan.displayTitle, color = if (reason == null) Ink else Muted,
                    fontWeight = FontWeight.Bold, fontSize = 15.sp)
                if (reason != null) Text(reason, color = Muted, fontSize = 12.sp)
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            @Composable fun time(original: Int, target: Int?, next: Boolean = false) {
                Text(buildAnnotatedString {
                    if (next) append(appText(R.string.next_day_alt))
                    append(clockTime(original))
                    if (on && target != null) withStyle(SpanStyle(color = tint, fontWeight = FontWeight.Bold, fontSize = 15.sp)) {
                        append(" →\u00a0")
                        append(clockTime(target))
                    }
                }, color = if (on) Muted else Ink, fontSize = 13.sp, textAlign = TextAlign.End)
            }
            time(plan.minuteOfDay, moved?.minuteOfDay)
            plan.wakeMinute?.let { time(it, moved?.wakeMinute, it < plan.minuteOfDay) }
            if (on && moved == null) Text(appText(R.string.shift_invalid), color = DeepCoral, fontSize = 12.sp)
        }
    }) { children, bounds ->
        // Measure each group at its natural width before deciding whether they share a line.
        // A translated time or a larger font must never squeeze the title to a single letter.
        val loose = bounds.copy(minWidth = 0, minHeight = 0)
        val label = children[0].measure(loose)
        val times = children[1].measure(loose)
        val stacked = label.width + 10.dp.roundToPx() + times.width > bounds.maxWidth
        val contentHeight = if (stacked) label.height + 4.dp.roundToPx() + times.height
            else maxOf(label.height, times.height)
        val height = bounds.constrainHeight(contentHeight)
        layout(bounds.maxWidth, height) {
            label.placeRelative(0, if (stacked) 0 else (height - label.height) / 2)
            times.placeRelative(bounds.maxWidth - times.width,
                if (stacked) height - times.height else (height - times.height) / 2)
        }
    }
}

@Composable
private fun TimeKnob(amount: Int, tint: Color, change: (Int) -> Unit, type: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    val latest by rememberUpdatedState(amount)
    val update by rememberUpdatedState(change)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.widthIn(max = 260.dp).fillMaxWidth().aspectRatio(1f), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize().pointerInput(Unit) {
                awaitEachGesture {
                    val first = awaitFirstDown(requireUnconsumed = false)
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val inner = size.width * .23f
                    if ((first.position - center).getDistance() < inner) return@awaitEachGesture
                    first.consume()
                    fun phase(point: Offset): Float = atan2(point.y - center.y, point.x - center.x) * 30f / PI.toFloat()
                    var previous: Float? = phase(first.position)
                    var exact = latest.toFloat()
                    var snap = latest
                    while (true) {
                        val finger = awaitPointerEvent().changes.firstOrNull { it.id == first.id } ?: break
                        if (!finger.pressed) break
                        finger.consume()
                        val angle = phase(finger.position)
                        if ((finger.position - center).getDistance() < inner / 2) {
                            previous = null
                            continue
                        }
                        previous?.let { exact = (exact + dialDelta(it, angle)).coerceIn(-1440f, 1440f) }
                        previous = angle
                        val step = (exact / DIAL_STEP).roundToInt() * DIAL_STEP
                        if (step != snap) {
                            snap = step
                            update(step)
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    }
                }
            }) {
                val r = size.minDimension / 2
                fun at(n: Float, radius: Float): Offset {
                    val a = n * PI.toFloat() / 30f
                    return center + Offset(sin(a), -cos(a)) * (r * radius)
                }
                drawCircle(CanvasGray, .96f*r, style = Stroke(.057f*r))
                repeat(60) { n ->
                    val big = n % 5 == 0
                    drawLine(Muted.copy(if (big) .85f else .32f), at(n.toFloat(), .88f),
                        at(n.toFloat(), if (big) .77f else .834f), if (big) .021f*r else .011f*r, StrokeCap.Round)
                }
                val sweep = if (abs(amount) >= 60 && amount % 60 == 0) 360f * amount.sign else amount % 60 * 6f
                if (abs(amount) >= 60) drawCircle(tint.copy(.28f), .96f*r, style = Stroke(.057f*r))
                drawArc(tint, -90f, sweep, false, Offset(r*.04f, r*.04f), size*.96f, style = Stroke(.056f*r, cap = StrokeCap.Round))
                drawCircle(tint, .047f*r, at(amount.toFloat(), .96f))
                drawCircle(CardSurface, .018f*r, at(amount.toFloat(), .96f))
                drawCircle(Brush.radialGradient(listOf(Muted.copy(.23f), Muted.copy(.20f), Color.Transparent),
                    center + Offset(0f, r*.043f), .765f*r), .79f*r)
                repeat(120) { n ->
                    drawLine(Muted.copy(.30f), at(n*.5f, .65f), at(n*.5f, .695f), r*.013f, StrokeCap.Round)
                }
                drawCircle(Brush.radialGradient(listOf(CardSurface, CanvasGray), at(54f, .22f), r), .65f*r)
                drawCircle(Color.White.copy(if (darkUi) .12f else .88f), .65f*r, style = Stroke(r*.008f))
                drawLine(tint, at(amount.toFloat(), .48f), at(amount.toFloat(), .57f), r*.052f, StrokeCap.Round)
            }
            Column(Modifier.size(114.dp).pressClick(label = appText(R.string.edit_time), onClick = type),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Text(appText(when { amount < 0 -> R.string.shift_early
                    amount > 0 -> R.string.shift_late
                    else -> R.string.shift_amount }), fontSize = 13.sp, color = tint, fontWeight = FontWeight.Bold)
                Text(if (amount > 0) "+$amount" else amount.toString(), color = Ink, maxLines = 1,
                    fontWeight = FontWeight.Bold, fontSize = (if (abs(amount) < 100) 45 else if (abs(amount) < 1000) 37 else 30).sp)
                Text(appText(R.string.shift_units) + " ✎", color = Muted, fontSize = 12.sp)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            Text(appText(R.string.shift_early_hint), color = if (amount < 0) Cyan else Muted, fontSize = 13.sp)
            Text(appText(R.string.shift_late_hint), color = if (amount > 0) Coral else Muted, fontSize = 13.sp)
        }
    }
}
