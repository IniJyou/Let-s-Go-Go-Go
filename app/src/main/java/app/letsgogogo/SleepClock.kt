package app.letsgogogo

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

internal const val MINUTES_PER_DAY = 24 * 60
private const val DRAG_STEP = 5
private const val RING_RATIO = 0.80f
private val Night = Color(0xff17233d)
private val NightTop = Color(0xff28395d)
private val Moon = Color(0xffb7caff)
private val Sun = Color(0xffffcf82)
private val Arc = Color(0xff78d7ed)

internal data class SleepPeriod(val bed: Int, val wake: Int) {
    val nextDay get() = wake < bed
    val minutes get() = Math.floorMod(wake - bed, MINUTES_PER_DAY)

    fun durationText(): String = when {
        minutes < 60 -> appText(R.string.minutes_short, minutes)
        minutes % 60 == 0 -> appText(R.string.hours_short, minutes / 60)
        else -> appText(R.string.sleep_duration, minutes / 60, minutes % 60)
    }
}

private enum class SleepEndpoint(private val titleId: Int, val symbol: String, val tint: Color) {
    BED(R.string.bedtime, "☾", Moon),
    WAKE(R.string.wake_alt, "☀", Sun);

    val title get() = appText(titleId)
}

@Composable
fun SleepClock(bed: Int, wake: Int?, setBed: (Int) -> Unit, setWake: (Int) -> Unit, actual: Boolean = false) {
    var active by rememberSaveable { mutableStateOf(if (wake == null) SleepEndpoint.WAKE else SleepEndpoint.BED) }
    var input by rememberSaveable { mutableStateOf<SleepEndpoint?>(null) }
    val period = wake?.let { SleepPeriod(bed, it) }

    fun change(endpoint: SleepEndpoint, value: Int) {
        if (endpoint == SleepEndpoint.BED) setBed(value) else setWake(value)
    }

    DetailCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(if (actual) appText(R.string.sleep_logged) else appText(R.string.sleep_times), Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 17.sp)
            TextButton({ input = active }, contentPadding = PaddingValues(0.dp)) { Text(appText(R.string.type_time), color = Sky) }
        }
        Column(
            Modifier.fillMaxWidth().clip(CardShape)
                .background(Brush.verticalGradient(listOf(NightTop, Night)))
                .padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            SleepDial(bed, wake, active, { active = it }, ::change, actual)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (endpoint in SleepEndpoint.entries) {
                    val value = if (endpoint == SleepEndpoint.BED) bed else wake
                    val display = value?.let(::clockTime) ?: appText(R.string.not_set)
                    val title = if (endpoint == SleepEndpoint.WAKE && period?.nextDay == true) appText(R.string.next_day_alt_251) else endpoint.title
                    val selected = endpoint == active
                    Column(
                        Modifier.weight(1f).clip(CardShape)
                            .background(Color.White.copy(alpha = if (selected) 0.19f else 0.09f))
                            .clickable(role = Role.Button) { active = endpoint }
                            .semantics {
                                contentDescription = "$title $display"
                                if (selected) stateDescription = appText(R.string.editing)
                                customActions = listOf(
                                    CustomAccessibilityAction(appText(R.string.label_5_min_earlier)) {
                                        active = endpoint
                                        change(endpoint, Math.floorMod((value ?: bed) - DRAG_STEP, MINUTES_PER_DAY))
                                        true
                                    },
                                    CustomAccessibilityAction(appText(R.string.label_5_min_later)) {
                                        active = endpoint
                                        change(endpoint, Math.floorMod((value ?: bed) + DRAG_STEP, MINUTES_PER_DAY))
                                        true
                                    },
                                    CustomAccessibilityAction(appText(R.string.set_sleep_time, endpoint.title)) {
                                        input = endpoint
                                        true
                                    }
                                )
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text("${endpoint.symbol} $title", color = endpoint.tint, fontSize = 12.sp)
                        Text(display, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        val hint = when {
            wake == null -> appText(R.string.tap_the_dial_or_type_a)
            period?.minutes == 0 -> appText(R.string.bedtime_and_wake_time_must_differ)
            else -> appText(R.string.drag_the_moon_for_bedtime_and)
        }
        Text(hint, color = if (period?.minutes == 0) DeepCoral else Muted, fontSize = 13.sp)
    }

    input?.let { endpoint ->
        SleepTimeDialog(endpoint, if (endpoint == SleepEndpoint.BED) bed else wake, { input = null }) {
            change(endpoint, it)
            input = null
        }
    }
}

@Composable
private fun SleepDial(
    bed: Int, wake: Int?, active: SleepEndpoint,
    select: (SleepEndpoint) -> Unit, setTime: (SleepEndpoint, Int) -> Unit, actual: Boolean
) {
    val latestBed by rememberUpdatedState(bed)
    val latestWake by rememberUpdatedState(wake)
    val latestActive by rememberUpdatedState(active)
    val selectEndpoint by rememberUpdatedState(select)
    val changeTime by rememberUpdatedState(setTime)
    val period = wake?.let { SleepPeriod(bed, it) }
    Box(Modifier.widthIn(max = 248.dp).fillMaxWidth().aspectRatio(1f), contentAlignment = Alignment.Center) {
        Canvas(
            Modifier.matchParentSize().semantics { contentDescription = appText(R.string.label_24_hour_sleep_dial) }.pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val radius = minOf(size.width, size.height) / 2f * RING_RATIO
                    val touchRadius = 22.dp.toPx()
                    val distance = (down.position - center).getDistance()
                    if (distance !in (radius - touchRadius)..(radius + touchRadius)) return@awaitEachGesture

                    val bedDistance = (down.position - dialPoint(latestBed, center, radius)).getDistance()
                    val wakeDistance = latestWake?.let { (down.position - dialPoint(it, center, radius)).getDistance() }
                        ?: Float.POSITIVE_INFINITY
                    val onHandle = minOf(bedDistance, wakeDistance) <= touchRadius
                    val chosen = when {
                        !onHandle || bedDistance == wakeDistance -> latestActive
                        bedDistance < wakeDistance -> SleepEndpoint.BED
                        else -> SleepEndpoint.WAKE
                    }
                    selectEndpoint(chosen)
                    if (!onHandle) changeTime(chosen, dialMinute(down.position - center))
                    down.consume()

                    var moved = false
                    do {
                        val event = awaitPointerEvent()
                        val pointer = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (pointer.isConsumed) break
                        moved = moved || (pointer.position - down.position).getDistance() >= 4.dp.toPx()
                        val offset = pointer.position - center
                        if (moved && offset.getDistance() > radius * 0.35f) {
                            changeTime(chosen, dialMinute(offset))
                        }
                        pointer.consume()
                    } while (pointer.pressed)
                }
            }
        ) {
            val radius = size.minDimension / 2 * RING_RATIO
            drawCircle(Color.White.copy(alpha = 0.13f), radius, style = Stroke(9.dp.toPx()))
            if (period != null && period.minutes > 0) {
                drawArc(
                    Arc, bed / 4f - 90f, period.minutes / 4f, false,
                    Offset(center.x - radius, center.y - radius), Size(radius * 2, radius * 2),
                    style = Stroke(9.dp.toPx(), cap = StrokeCap.Round)
                )
            }
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color(0xffc3cee7).toArgb()
                textSize = 10.sp.toPx()
                textAlign = Paint.Align.CENTER
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            }
            repeat(24) { hour ->
                val minute = hour * 60
                val major = hour % 3 == 0
                drawLine(
                    Color.White.copy(alpha = if (major) 0.42f else 0.22f),
                    dialPoint(minute, center, radius * 0.83f), dialPoint(minute, center, radius * 0.88f), 1.dp.toPx()
                )
                if (major) {
                    val label = dialPoint(minute, center, radius * 0.69f)
                    drawContext.canvas.nativeCanvas.drawText(
                        hour.toString().padStart(2, '0'), label.x, label.y - (paint.ascent() + paint.descent()) / 2, paint
                    )
                }
            }
            if (active == SleepEndpoint.BED) {
                wake?.let { thumb(SleepEndpoint.WAKE, dialPoint(it, center, radius), false) }
                thumb(SleepEndpoint.BED, dialPoint(bed, center, radius), true)
            } else {
                thumb(SleepEndpoint.BED, dialPoint(bed, center, radius), false)
                wake?.let { thumb(SleepEndpoint.WAKE, dialPoint(it, center, radius), true) }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(if (actual) appText(R.string.sleep_logged) else appText(R.string.planned_sleep), color = Color(0xffc3cee7), fontSize = 12.sp)
            Text(period?.durationText() ?: "—", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
        }
    }
}

private fun DrawScope.thumb(endpoint: SleepEndpoint, at: Offset, selected: Boolean) {
    if (selected) drawCircle(Color.White, 17.dp.toPx(), at)
    drawCircle(endpoint.tint, 14.dp.toPx(), at)
    val glyphRadius = 5.5.dp.toPx()
    drawCircle(Night, glyphRadius, at)
    if (endpoint == SleepEndpoint.BED) {
        drawCircle(endpoint.tint, glyphRadius * 0.88f, at + Offset(glyphRadius * 0.49f, -glyphRadius * 0.28f))
    } else {
        repeat(8) { index ->
            val ray = dialPoint(index * 180, at, 9.dp.toPx())
            drawLine(Night, at + (ray - at) * 0.77f, ray, 1.dp.toPx(), StrokeCap.Round)
        }
    }
}

private fun dialPoint(minute: Int, center: Offset, radius: Float): Offset {
    val angle = minute * (PI / 720)
    return center + Offset((sin(angle) * radius).toFloat(), (-cos(angle) * radius).toFloat())
}

private fun dialMinute(offset: Offset): Int {
    val raw = atan2(offset.x.toDouble(), -offset.y.toDouble()) * (720 / PI)
    return Math.floorMod((raw / DRAG_STEP).roundToInt() * DRAG_STEP, MINUTES_PER_DAY)
}

@Composable
private fun SleepTimeDialog(endpoint: SleepEndpoint, initial: Int?, close: () -> Unit, save: (Int) -> Unit) {
    var hours by rememberSaveable { mutableStateOf(initial?.let { (it / 60).toString().padStart(2, '0') }.orEmpty()) }
    var minutes by rememberSaveable { mutableStateOf(initial?.let { (it % 60).toString().padStart(2, '0') }.orEmpty()) }
    val hour = hours.toIntOrNull()?.takeIf { it in 0..23 }
    val minute = minutes.toIntOrNull()?.takeIf { it in 0..59 }
    DetailDialog(appText(R.string.set_sleep_time, endpoint.title), appText(R.string.ok_alt), close,
        { if (hour != null && minute != null) save(hour * 60 + minute) },
        enabled = hour != null && minute != null) {
        TimeFields(hours, minutes, { hours = it }, { minutes = it })
    }
}
