package app.letsgogogo

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.geometry.*
import androidx.compose.ui.semantics.*
import kotlin.math.roundToInt
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import kotlin.math.ceil
import kotlin.math.floor

@Composable
internal fun MetricChart(kind: ArchiveKind, points: List<Sample>, span: Span, cursor: Int,
                         description: String, pick: (Int) -> Unit) {
    val topic = when (kind) {
        ArchiveKind.SLEEP -> Topic.SLEEP
        ArchiveKind.WEIGHT -> Topic.BODY
        ArchiveKind.STEPS -> Topic.STEPS
        else -> Topic.WATER
    }
    val color = topic.color
    val weight = kind == ArchiveKind.WEIGHT
    val sleep = kind == ArchiveKind.SLEEP
    val measurer = rememberTextMeasurer()
    val style = TextStyle(fontSize = 10.sp, color = Muted)
    // Use one continuous time axis for both scale calculation and bar positions.
    val plotted = remember(points, sleep) { if (sleep) points.alignedWakes() else points }
    val present = plotted.filter { it.value != null }
    // Sleep plans are browsable even if actual sleep has not been logged yet.
    if (present.isEmpty() && (!sleep || points.size == 1)) {
        Column(Modifier.fillMaxWidth().heightIn(min = 222.dp).semantics(mergeDescendants = true) {},
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Box(Modifier.size(48.dp).background(color.copy(alpha = .1f), CircleShape),
                contentAlignment = Alignment.Center) { TopicIcon(topic, 26.dp) }
            Spacer(Modifier.height(10.dp))
            Text(appText(R.string.no_records_in_this_period), color = Muted, fontSize = 14.sp)
        }
        return
    }
    val minimum = when {
        sleep -> floor(minOf(-120.0, present.minOfOrNull { it.wake!! - it.value!! } ?: 0.0) / 120) * 120
        weight -> floor((present.minOfOrNull { it.value!! } ?: 1.0) - 1.0)
        else -> 0.0
    }
    val maximum = when {
        sleep -> ceil(maxOf(600.0, present.maxOfOrNull { it.wake!! } ?: 0.0) / 120) * 120
        weight -> ceil((present.maxOfOrNull { it.value!! } ?: 1.0) + 1.0)
        else -> {
            val max = present.maxOfOrNull { it.value!! } ?: 0.0
            val step = if (max > 2000) 1000.0 else if (max > 100) 100.0 else 10.0
            ceil(max.coerceAtLeast(1.0) / step) * step
        }
    }
    val count = points.size
    val pickLatest by rememberUpdatedState(pick)
    Box(Modifier.fillMaxWidth().padding(top = 12.dp, start = 8.dp, end = 42.dp, bottom = 26.dp)) {
        Canvas(Modifier.fillMaxWidth().height(184.dp)
            .semantics {
                contentDescription = description
                if (count > 1) {
                    progressBarRangeInfo = ProgressBarRangeInfo((if (cursor < 0) count - 1 else cursor).toFloat(),
                        0f..(count - 1f), count - 2)
                    setProgress { pick(it.roundToInt().coerceIn(0, count - 1)); true }
                }
            }
            .pointerInput(count) {
                detectTapGestures { pickLatest((it.x / size.width * count).toInt().coerceIn(0, count - 1)) }
            }.pointerInput(count) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    pickLatest((change.position.x / size.width * count).toInt().coerceIn(0, count - 1))
                }
            }) {
            val slot = size.width / count
            fun x(i: Int) = slot * (i + .5f)
            fun y(v: Double) = (size.height * (if (sleep) (v - minimum) else (maximum - v)) /
                (maximum - minimum)).toFloat()
            val grid = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()))
            for (i in 0..2) {
                val v = minimum + (maximum - minimum) * i / 2
                val line = y(v)
                drawLine(Subtle, Offset(0f, line), Offset(size.width, line), 1.dp.toPx(), pathEffect = grid)
                if (present.isNotEmpty()) {
                    val label = when {
                        sleep -> clockTime(Math.floorMod(v.roundToInt(), 1440))
                        weight -> decimal(v)
                        else -> v.roundToInt().toString()
                    }
                    val text = measurer.measure(label, style)
                    drawText(text, topLeft = Offset(size.width + 5.dp.toPx(), line - text.size.height / 2f))
                }
            }
            val active = cursor in points.indices
            if (active) {
                val band = minOf(slot * .92f, 42.dp.toPx())
                drawRoundRect(color.copy(alpha = .08f), Offset(x(cursor) - band / 2, 0f),
                    Size(band, size.height), CornerRadius(8.dp.toPx()))
                drawLine(color.copy(alpha = .55f), Offset(x(cursor), 0f), Offset(x(cursor), size.height), 1.dp.toPx())
            }
            fun axisLabel(p: Sample) = when {
                span == Span.HALF -> appText(R.string.month_tick, p.date.monthValue)
                span == Span.DAY && p.at != null -> timeOf(p.at)
                span == Span.MONTH || (span == Span.WEEK && slot < 36.dp.toPx()) -> appText(R.string.day_tick, p.date.dayOfMonth)
                else -> "${p.date.monthValue}/${p.date.dayOfMonth}"
            }
            // Keep the selected label on-screen, including between ordinary ticks.
            val tag = points.getOrNull(cursor)?.let {
                measurer.measure(axisLabel(it), style.copy(color = Ink, fontWeight = FontWeight.Bold))
            }
            val tagWidth = (tag?.size?.width ?: 0) + 14.dp.toPx()
            val left = (x(cursor) - tagWidth / 2).coerceIn(-8.dp.toPx(), maxOf(0f, size.width + 12.dp.toPx() - tagWidth))
            val stride = ceil(count / (if (span == Span.DAY) 5.0 else 7.0)).toInt()
            var previous: Offset? = null
            var previousRight = Float.NEGATIVE_INFINITY
            plotted.forEachIndexed { index, p ->
                val center = x(index)
                if (index != cursor && index % stride == 0) {
                    val text = measurer.measure(axisLabel(p), style)
                    val start = (center - text.size.width / 2f).coerceAtLeast(-8.dp.toPx())
                    val end = start + text.size.width
                    val gap = 3.dp.toPx()
                    if (start > previousRight + gap && (tag == null || end + gap < left || start > left + tagWidth + gap)) {
                        drawText(text, topLeft = Offset(start, size.height + 7.dp.toPx()))
                        previousRight = end
                    }
                }
                val value = p.value ?: return@forEachIndexed
                val tint = if (cursor < 0 || index == cursor) color else color.copy(alpha = .45f)
                if (weight) {
                    val point = Offset(center, y(value))
                    previous?.let { drawLine(color, it, point, 2.5.dp.toPx(), cap = StrokeCap.Round) }
                    previous = point
                } else {
                    val top = if (sleep) y(p.wake!! - value) else y(value)
                    val bottom = if (sleep) y(p.wake!!) else size.height
                    val width = minOf(slot * .64f, 36.dp.toPx())
                    val height = maxOf(bottom - top, 2.dp.toPx())
                    drawRoundRect(tint, Offset(center - width / 2, bottom - height), Size(width, height),
                        CornerRadius(minOf(6.dp.toPx(), width / 2)))
                }
            }
            if (tag != null) {
                drawRoundRect(color.copy(alpha = .16f), Offset(left, size.height + 4.dp.toPx()),
                    Size(tagWidth, tag.size.height + 6.dp.toPx()), CornerRadius(9.dp.toPx()))
                drawText(tag, topLeft = Offset(left + 7.dp.toPx(), size.height + 7.dp.toPx()))
            }
            if (weight) points.forEachIndexed { i, p ->
                p.value?.let {
                    val point = Offset(x(i), y(it))
                    val radius = if (i == cursor || (cursor < 0 && p == present.last())) 5.dp.toPx() else 3.dp.toPx()
                    if (i == cursor) drawCircle(color.copy(alpha = .18f), 11.dp.toPx(), point)
                    drawCircle(CardSurface, radius + 1.5.dp.toPx(), point)
                    drawCircle(color, radius, point)
                }
            }
        }
        if (present.isEmpty() && cursor < 0) Text(appText(R.string.no_records_in_this_period), Modifier.align(Alignment.Center)
            .background(CardSurface).padding(8.dp), color = Muted, fontSize = 14.sp)
    }
}
