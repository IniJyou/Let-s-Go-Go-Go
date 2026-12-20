package app.letsgogogo

import android.graphics.Paint
import android.graphics.Typeface
import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

@Composable
internal fun rememberRhythmEvents(
    day: LocalDate, plans: List<PlanItem>, workouts: List<Workout>,
    night: SleepLog?, previousPlans: List<PlanItem>
): List<RhythmEvent> {
    // A timer-only session may have no new database write for many minutes.
    val live = workouts.firstOrNull { it.phase == Phase.RUNNING || it.phase == Phase.PAUSED }
    val elapsed by produceState(SystemClock.elapsedRealtime(), live?.id, live?.phase) {
        while (live != null) {
            value = SystemClock.elapsedRealtime()
            delay(1_000L)
        }
    }
    return remember(day, plans, workouts, night, previousPlans, elapsed) {
        rhythmEvents(day, plans, workouts, night, previousPlans, elapsed)
    }
}

// A preview takes the tentative plan list, never an adjusted copy of the real records.
@Composable
internal fun RhythmClock(
    day: LocalDate, plans: List<PlanItem>, workouts: List<Workout>, night: SleepLog?,
    previousPlans: List<PlanItem>, modifier: Modifier = Modifier
) {
    val events = rememberRhythmEvents(day, plans, workouts, night, previousPlans)
    RhythmDial(day, events, modifier)
}

@Composable
internal fun RhythmDial(
    day: LocalDate, events: List<RhythmEvent>, modifier: Modifier = Modifier,
    compact: Boolean = false, selected: String? = null, onPick: ((List<RhythmEvent>) -> Unit)? = null
) {
    val now by produceState(LocalTime.now().toSecondOfDay() / 60, day) {
        while (true) {
            val time = LocalTime.now()
            value = time.toSecondOfDay() / 60
            delay(60_000L - time.second * 1000L - time.nano / 1_000_000L)
        }
    }
    val marks = remember(events, selected) { rhythmMarks(events, selected) }
    val currentMarks by rememberUpdatedState(marks)
    val pick by rememberUpdatedState(onPick)
    val interactive = onPick != null
    val tap = if (!interactive) Modifier else Modifier.pointerInput(Unit) {
        detectTapGestures { point ->
            val d = point - Offset(size.width / 2f, size.height / 2f)
            val radius = d.getDistance() * 280 / minOf(size.width, size.height)
            val minute = ((atan2(d.x, -d.y) * 720 / PI + MINUTES_PER_DAY) % MINUTES_PER_DAY).toFloat()
            val hits = currentMarks.filter { abs(it.radius - radius) <= 16 && it.contains(minute) }
            val nearest = hits.minByOrNull { abs(it.radius - radius) }
            val choices = hits.filter { it.inner == nearest?.inner }.flatMap { it.entries }.distinctBy { it.key }
            if (choices.isNotEmpty()) pick?.invoke(choices)
        }
    }
    val faceLabel = appText(R.string.rhythm_accessible_clock, clockTime(now))
    val access = if (!interactive) Modifier else Modifier.recordAccessibility(
        events, appText(R.string.rhythm_overlap), key = { it.key },
        label = { index, event ->
            val time = (event.planned ?: requireNotNull(event.actual)).caption()
            val prefix = if (events.size >= RECORD_PICKER_THRESHOLD) "${index + 1}. " else ""
            "$prefix${event.title} $time"
        }
    ) { pick?.invoke(listOf(it)) }
    val label = appText(R.string.rhythm_now)
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    } }
    val sizing = if (compact) Modifier.size(120.dp) else Modifier.widthIn(max = 280.dp).fillMaxWidth().aspectRatio(1f)
    val zoom = remember { Animatable(if (interactive) 0f else 1f) }
    LaunchedEffect(zoom) { if (interactive) zoom.animateTo(1f, tween(300, easing = SettleEase)) }

    // Retain the last positions across the editor so returning after a save animates only changed items.
    val history = rememberSaveable(day) { HashMap<String, Int>() }
    val first = remember(day) { history.isEmpty() }
    val reveal = remember(day) { Animatable(if (first) 0f else 1f) }
    LaunchedEffect(day) {
        history["entered"] = 1
        if (first) reveal.animateTo(1f, tween(500))
    }
    SideEffect {
        history.keys.retainAll(marks.mapTo(mutableSetOf("entered")) { it.key })
    }
    Box(modifier.then(sizing).graphicsLayer {
        scaleX = .43f + .57f * zoom.value
        scaleY = scaleX
        translationX = this.size.width * .33f * (1f - zoom.value)
    }.then(tap).then(access).semantics {
        contentDescription = faceLabel
    }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val u = size.minDimension / 280f
            val track = if (darkUi) Color(0xff303239) else Color(0xffeeeff4)
            val tick = if (darkUi) Color(0xff9095a4) else Color(0xffaaaeb9)
            for (r in listOf(125f, 102f)) {
                val width = if (r == 125f) 16f else 18f
                drawCircle(track, r * u, style = Stroke(width * u))
                drawCircle(tick.copy(.18f), (r + width / 2 - .5f) * u, style = Stroke(1.2f * u))
            }
            for (i in 0 until 96 step (if (compact) 2 else 1)) {
                val major = i % 4 == 0
                val direction = radial(i * 15f)
                drawLine(tick.copy(if (major) 1f else .65f), center + direction * (86 * u),
                    center + direction * ((if (major) 78 else 83) * u), (if (major) 2.4f else 1.1f) * u,
                    cap = StrokeCap.Round)
            }
            for (h in 0 until 24 step (if (compact) 6 else 3)) {
                val p = center + radial(h * 60f) * ((if (compact) 68 else 65) * u)
                clockLabel(paint, h.toString().padStart(2, '0'), p, (if (compact) 20f else 13f) * u,
                    Ink.copy(if (h % 6 == 0) .78f else .5f))
            }
        }
        // Paint the focused point and its linked actual arc above any coincident badges.
        marks.withIndex().sortedBy { (_, mark) ->
            when {
                mark.item.key == selected -> 2
                mark.entries.size > 1 -> 1
                else -> 0
            }
        }.forEach { (index, m) ->
            key(day, m.key) {
                MarkArc(m, paint, selected, compact, history, !history.containsKey("entered"), Modifier.matchParentSize()) {
                    ((reveal.value - .4f * index / (marks.size - 1).coerceAtLeast(1)) / .6f).coerceIn(0f, 1f)
                }
            }
        }
        Canvas(Modifier.matchParentSize()) {
            val u = size.minDimension / 280f
            val direction = radial(now.toFloat())
            val tip = center + direction * (132 * u)
            val base = center + direction * (84 * u)
            drawLine(CardSurface, base, tip, 6 * u, StrokeCap.Round)
            drawLine(Ink, base, tip, (if (compact) 3.6f else 2.5f) * u, StrokeCap.Round)
            drawCircle(CardSurface, 6 * u, tip)
            drawCircle(Ink, 4.5f * u, tip)
            clockLabel(paint, clockTime(now), center, (if (compact) 33f else 30f) * u, Ink)
            if (!compact) {
                clockLabel(paint, label, center - Offset(0f, 30 * u), 12 * u, Muted)
                for (i in 0..2) {
                    val r = (10 - i * 4) * u
                    val left = center + Offset(-6 * u, 26 * u)
                    val right = center + Offset(6 * u, 30 * u)
                    val offset = Offset(r, r)
                    val bounds = Size(2 * r, 2 * r)
                    val line = Stroke(2 * u, cap = StrokeCap.Round)
                    drawArc(Coral, 180f, 90f, false, left - offset, bounds, style = line)
                    drawArc(Color(0xff20bbc5), 0f, 90f, false, right - offset, bounds, style = line)
                    val step = Offset(r, -4 * u)
                    drawLine(Coral, left - step, left - step + Offset(0f, (4 - i) * u), 2 * u, StrokeCap.Round)
                    drawLine(Color(0xff20bbc5), right + step, right + step - Offset(0f, (4 - i) * u), 2 * u, StrokeCap.Round)
                }
            }
        }
    }
}

private fun radial(minute: Float): Offset {
    val a = minute * PI / 720.0
    return Offset(sin(a).toFloat(), -cos(a).toFloat())
}

private fun DrawScope.clockLabel(paint: Paint, value: String, pos: Offset, fontSize: Float, tint: Color) {
    paint.textSize = fontSize
    paint.color = tint.toArgb()
    drawContext.canvas.nativeCanvas.drawText(value, pos.x, pos.y - (paint.ascent() + paint.descent()) / 2f, paint)
}

@Composable
private fun MarkArc(
    mark: RhythmMark, paint: Paint, selected: String?, compact: Boolean,
    history: HashMap<String, Int>, first: Boolean, modifier: Modifier, reveal: () -> Float
) {
    val lit = mark.item.key == selected
    val highlight by animateFloatAsState(if (lit) 1f else 0f, tween(180), label = "节律选中")
    val opacity by animateFloatAsState(if (selected != null && !lit) .18f else 1f,
        tween(180), label = "节律对比")
    val colors = when (mark.item.kind) {
        PlanKind.SPORT -> Color(0xffff462b) to Color(0xffff9247)
        PlanKind.SLEEP -> Color(0xff169ebf) to Color(0xff4cdae2)
        PlanKind.MEAL -> Color(0xff12b477) to Color(0xff68d992)
        PlanKind.MEDICATION -> Color(0xfffc3261) to Color(0xffff81a4)
    }
    val saved = mark.item.workout?.phase == Phase.SAVED
    // Opening a badge changes its visual centre without changing any scheduled time.
    val anchor = if (mark.inner) mark.from else mark.item.minute.coerceAtLeast(0)
    val stamp = (anchor + MINUTES_PER_DAY) * 4 + (if (mark.filled) 1 else 0) + (if (saved) 2 else 0)
    val prior = remember(stamp) { history[mark.key] }
    val turn = if (prior == null) 0 else Math.floorMod((prior / 4 - stamp / 4) + 720, MINUTES_PER_DAY) - 720
    val change = remember(stamp) { Animatable(if (prior != stamp && !(first && prior == null)) 0f else 1f) }
    val addRecord = mark.inner && mark.item.workout != null && saved
    LaunchedEffect(stamp) {
        history[mark.key] = stamp
        if (change.value < 1f) change.animateTo(1f,
            tween(if (addRecord) 450 else if (turn != 0) 350 else 250, easing = SettleEase))
    }
    Canvas(modifier) {
        val u = size.minDimension / 280f
        val fraction = change.value
        val alpha = opacity * reveal()
        val start = mark.from + turn * (1f - fraction)
        val sweep = ((mark.to - mark.from) / 4f).coerceAtLeast(.12f) * if (addRecord) fraction else 1f
        val pop = if (turn != 0 || addRecord) 1f else if (fraction < .7f) .5f + fraction * .92f
            else 1f + (1f - fraction) * .48f
        val width = ((if (mark.inner) 18f else 16f) + 4f * highlight) * pop
        val gel = Brush.linearGradient(listOf(colors.second, colors.first, colors.second),
            start = Offset(28 * u, 45 * u), end = Offset(258 * u, 205 * u))
        fun arc(brush: Brush, weight: Float, strength: Float, offset: Float = 0f) {
            val r = (mark.radius + offset) * u
            drawArc(brush, start / 4 - 90, sweep, false, center - Offset(r, r), Size(2 * r, 2 * r),
                alpha = strength * alpha, style = Stroke(weight * u, cap = StrokeCap.Round))
        }
        arc(gel, width, .96f)
        if (mark.filled) {
            arc(SolidColor(Color.White), 3.7f, .32f, 3.2f)
            arc(SolidColor(Color(0xff15233d)), 1.8f, .09f, -5f)
        } else {
            val inset = (width - (if (compact) 6.5f else 4.5f) - highlight * 2f).coerceAtLeast(1f)
            arc(SolidColor(CardSurface), inset, 1f)
            arc(gel, inset, .13f)
        }
        if (mark.entries.size > 1) {
            val at = center + radial(start + 8f) * (mark.radius * u)
            drawCircle(CardSurface.copy(alpha), 11 * u, at)
            drawCircle(colors.first.copy(alpha), 11 * u, at, style = Stroke(2 * u))
            clockLabel(paint, mark.entries.size.toString(), at, 14 * u, Ink.copy(alpha))
        }
    }
}
