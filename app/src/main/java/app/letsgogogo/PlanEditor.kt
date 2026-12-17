package app.letsgogogo

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalTime
import java.util.Locale
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun PlanEditor(
    item: PlanItem?, back: () -> Unit,
    save: (PlanItem?, Int, Int?, PlanKind, Sport, String) -> Unit,
    delete: (Long) -> Unit, initialKind: PlanKind = PlanKind.SPORT
) {
    var kind by rememberSaveable(item?.id) { mutableStateOf(item?.kind ?: initialKind) }
    var sport by rememberSaveable(item?.id) { mutableStateOf(item?.sport ?: Sport.BADMINTON) }
    var names by rememberSaveable(item?.id) {
        mutableStateOf<Map<PlanKind, String>>(if (item == null) emptyMap() else mapOf(item.kind to item.title))
    }
    val name = names[kind].orEmpty()
    var bedtime by rememberSaveable(item?.id) { mutableIntStateOf(item?.minuteOfDay ?: 23 * 60) }
    var wakeTime by rememberSaveable(item?.id) { mutableStateOf(if (item == null) 7 * 60 else item.wakeMinute) }
    val initial = remember(item?.id) { item?.minuteOfDay ?: LocalTime.now().toSecondOfDay() / 60 }
    var hour by rememberSaveable(item?.id) { mutableIntStateOf(initial / 60) }
    var minute by rememberSaveable(item?.id) { mutableIntStateOf(initial % 60) }
    var deleteOpen by rememberSaveable { mutableStateOf(false) }
    var typing by rememberSaveable { mutableStateOf(false) }
    var hourText by rememberSaveable { mutableStateOf("") }
    var minuteText by rememberSaveable { mutableStateOf("") }
    val typedHour = hourText.toIntOrNull()?.takeIf { it in 0..23 }
    val typedMinute = minuteText.toIntOrNull()?.takeIf { it in 0..59 }
    val typedValid = typedHour != null && typedMinute != null
    val isSleep = kind == PlanKind.SLEEP
    val currentMinute = if (typing && typedHour != null && typedMinute != null) {
        typedHour * 60 + typedMinute
    } else hour * 60 + minute

    val valid = if (isSleep) wakeTime != null && wakeTime != bedtime
        else (!typing || typedValid) && (kind == PlanKind.SPORT || name.isNotBlank())
    Column {
        DetailBar(if (item == null) appText(R.string.new_plan) else appText(R.string.edit_time), back,
            if (item == null) appText(R.string.add_alt) else appText(R.string.save), enabled = valid, cancel = true) {
            save(item, if (isSleep) bedtime else currentMinute, wakeTime.takeIf { isSleep }, kind, sport, name)
        }
        DetailBody {
            if (item == null) {
                DetailCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PlanKind.entries.forEach { option ->
                            val selected = kind == option
                            Column(Modifier.weight(1f).pressSelect(selected, Role.RadioButton) { kind = option }
                                .background(if (selected) option.tint.copy(.12f) else CanvasGray,
                                    androidx.compose.foundation.shape.RoundedCornerShape(15.dp))
                                .padding(vertical = 9.dp), horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (option == PlanKind.SLEEP) TopicIcon(Topic.SLEEP, 20.dp)
                                else LineIcon(option.icon, option.tint, Modifier.size(20.dp))
                                Text(if (option == PlanKind.SPORT) appText(R.string.short_workout) else option.title, fontSize = 13.sp, lineHeight = 18.sp,
                                    color = if (selected) option.tint else Ink, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    if (kind == PlanKind.SPORT) {
                        HorizontalDivider(color = Hairline, thickness = .5.dp)
                        PlanSports(sport) { sport = it }
                    } else {
                        FormField(if (isSleep) appText(R.string.name_optional) else appText(R.string.name), name,
                            { if (it.length <= 32) names = names + (kind to it) }, stacked = true, accent = kind.tint,
                            hint = when (kind) {
                                PlanKind.SLEEP -> appText(R.string.sleep_plan)
                                PlanKind.MEDICATION -> appText(R.string.medication_name)
                                else -> appText(R.string.e_g_dinner)
                            })
                    }
                }
            } else {
                Row(Modifier.fillMaxWidth().dashboardCard().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (isSleep) TopicIcon(Topic.SLEEP, 23.dp)
                    else LineIcon(item.sport?.symbol() ?: item.kind.icon, kind.tint, Modifier.size(23.dp))
                    Text(item.displayTitle, Modifier.padding(start = 10.dp), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
            }

            if (isSleep) SleepClock(bedtime, wakeTime, { bedtime = it }, { wakeTime = it }) else DetailCard {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(appText(R.string.time), Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    TextButton({
                        if (typing) {
                            typedHour?.let { hour = it }
                            typedMinute?.let { minute = it }
                        } else {
                            hourText = twoDigits(hour)
                            minuteText = twoDigits(minute)
                        }
                        typing = !typing
                    }, contentPadding = PaddingValues(0.dp)) {
                        Text(if (typing) appText(R.string.use_clock) else appText(R.string.type_time), color = Sky)
                    }
                }
                if (typing) TimeFields(hourText, minuteText, { hourText = it }, { minuteText = it })
                else ClockPicker(hour, minute, { hour = it }, { minute = it })
            }
            if (item != null) {
                TextButton({ deleteOpen = true }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(appText(R.string.delete_plan), color = DeepCoral, fontSize = 16.sp)
                }
            }
        }
    }
    if (item != null && deleteOpen) {
        Confirm(
            appText(R.string.confirm_delete_plan, clockTime(item.minuteOfDay), item.displayTitle),
            if (item.kind == PlanKind.SPORT) appText(R.string.saved_workouts_will_stay_in_history) else appText(R.string.this_will_remove_it_from_today),
            appText(R.string.delete_plan_alt), { deleteOpen = false }
        ) { deleteOpen = false; delete(item.id) }
    }
}

@Composable
private fun PlanSports(selected: Sport, pick: (Sport) -> Unit) {
    val measurer = rememberTextMeasurer()
    val style = LocalTextStyle.current.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.sp)
    val gap = 6.dp
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val available = maxWidth + gap
        Column {
            // Preserve the outdoor/indoor grouping. Let longer titles use the empty third cell.
            Sport.entries.chunked(3).forEach { group ->
                val widest = group.maxOf { measurer.measure(it.title, style, softWrap = false).size.width }
                val cell = with(LocalDensity.current) { widest.toDp() } + 10.dp
                val columns = (available / (cell + gap)).toInt().coerceIn(1, 3)
                group.chunked(columns).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                        row.forEach { option ->
                            Choice(option.title, selected == option, Modifier.weight(1f)) { pick(option) }
                        }
                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

private const val SHORT_HAND_FRACTION = 0.49f

private fun dialDirection(turn: Float): Offset {
    val angle = turn * 2 * PI - PI / 2
    return Offset(cos(angle).toFloat(), sin(angle).toFloat())
}

@Composable
private fun ClockPicker(hour: Int, minute: Int, setHour: (Int) -> Unit, setMinute: (Int) -> Unit) {
    var choosingHour by rememberSaveable { mutableStateOf(true) }
    val period = if (hour >= 12) 12 else 0
    val shortDirection by rememberUpdatedState(dialDirection(hour % 12 / 12f + minute / 720f))
    val choose by rememberUpdatedState<(Offset, Offset) -> Unit> { position, center ->
        val delta = position - center
        if (delta.getDistance() >= 9f) {
            val turn = (atan2(delta.x, -delta.y) / (2 * PI) + 1) % 1
            if (choosingHour) setHour((turn * 12).roundToInt() % 12 + period)
            else setMinute((turn * 60).roundToInt() % 60)
        }
    }
    val advance by rememberUpdatedState { if (choosingHour) choosingHour = false }

    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FaceDigit(twoDigits(hour), appText(R.string.select_hour), choosingHour) { choosingHour = true }
            Text(":", Modifier.padding(horizontal = 4.dp), color = Muted, fontSize = 32.sp)
            FaceDigit(twoDigits(minute), appText(R.string.select_minute), !choosingHour) { choosingHour = false }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (start in listOf(0, 12)) {
                Choice(if (start == 0) appText(R.string.label_00_11) else appText(R.string.label_12_23), period == start, Modifier.width(100.dp)) {
                    choosingHour = true
                    setHour(hour % 12 + start)
                }
            }
        }
        Canvas(
            Modifier.size(245.dp).padding(5.dp)
                .semantics {
                    val hint = if (choosingHour) appText(R.string.tap_or_drag_the_short_hand) else appText(R.string.tap_or_drag_the_long_hand)
                    contentDescription = appText(R.string.clock_hint, clockTime(hour * 60 + minute), hint)
                }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val middle = Offset(size.width / 2f, size.height / 2f)
                        // The short hand moves with the minutes. A tap on it confirms the current
                        // hour, while the outer labels still select the nearest whole hour.
                        val delta = down.position - middle
                        val axis = shortDirection
                        val length = minOf(middle.x, middle.y) * SHORT_HAND_FRACTION
                        val along = (delta.x * axis.x + delta.y * axis.y).coerceIn(0f, length)
                        var holdingHand = choosingHour && (delta - axis * along).getDistance() <= 9.dp.toPx()
                        if (!holdingHand) choose(down.position, middle)
                        down.consume()
                        do {
                            val event = awaitPointerEvent()
                            val pointer = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (pointer.isConsumed) break
                            if (holdingHand && (pointer.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                                holdingHand = false
                            }
                            if (!holdingHand) choose(pointer.position, middle)
                            pointer.consume()
                            if (!pointer.pressed) {
                                if ((pointer.position - middle).getDistance() >= 9f) advance()
                                break
                            }
                        } while (true)
                    }
                }
        ) {
            val radius = size.minDimension / 2
            drawCircle(InputSurface, radius)
            drawCircle(Hairline, radius, style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
            val labelRadius = radius * 0.78f
            fun hand(value: Float, length: Float) = center + dialDirection(value) * length
            repeat(60) { index ->
                val length = if (index % 5 == 0) 5.dp.toPx() else 2.dp.toPx()
                drawLine(
                    if (index % 5 == 0) Muted else Color(0xffbcbcc7), hand(index / 60f, radius - 5.dp.toPx()),
                    hand(index / 60f, radius - 5.dp.toPx() - length), 1.dp.toPx()
                )
            }
            val short = center + shortDirection * (radius * SHORT_HAND_FRACTION)
            val long = hand(minute / 60f, radius * 0.71f)
            drawLine(if (choosingHour) Coral else Muted, center, short, 6.dp.toPx(), androidx.compose.ui.graphics.StrokeCap.Round)
            drawLine(if (!choosingHour) Coral else Muted, center, long, 3.dp.toPx(), androidx.compose.ui.graphics.StrokeCap.Round)
            drawCircle(Coral, 5.dp.toPx(), center)
            val selectedIndex = if (choosingHour) hour % 12 else minute / 5
            val exact = choosingHour || minute % 5 == 0
            val marker = hand(if (choosingHour) (hour % 12) / 12f else minute / 60f, labelRadius)
            drawCircle(Coral, if (exact) 14.dp.toPx() else 4.dp.toPx(), marker)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = 15.sp.toPx()
                textAlign = Paint.Align.CENTER
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            }
            repeat(12) { index ->
                val spot = hand(index / 12f, labelRadius)
                val number = if (choosingHour) index + period else index * 5
                paint.color = if (exact && index == selectedIndex) Color.White.toArgb() else Ink.toArgb()
                drawContext.canvas.nativeCanvas.drawText(
                    twoDigits(number), spot.x, spot.y - (paint.ascent() + paint.descent()) / 2, paint
                )
            }
        }
        Text(if (choosingHour) appText(R.string.tap_or_drag_the_short_hand) else appText(R.string.tap_or_drag_the_long_hand), color = Muted, fontSize = 13.sp)
    }
}

@Composable
private fun FaceDigit(value: String, description: String, selected: Boolean, onClick: () -> Unit) {
    TextButton(
        onClick, Modifier.heightIn(min = 58.dp).semantics { contentDescription = description },
        shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
        colors = ButtonDefaults.textButtonColors(containerColor = if (selected) CoralTint else CanvasGray)
    ) {
        Digits(value, 34, color = if (selected) DeepCoral else Ink)
    }
}

private fun twoDigits(value: Int): String = String.format(Locale.ROOT, "%02d", value)
