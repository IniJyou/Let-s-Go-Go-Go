package app.letsgogogo

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun GpsTimeline(signature: WorkoutSignature, gaps: List<LocationGap>, select: (LocationGap) -> Unit) {
    if (signature.totalMs == 0L || signature.located.isEmpty() || gaps.isEmpty()) return
    val closed = remember(gaps) { gaps.filter { gap -> gap.endMs != null && gap.endMs > gap.startMs } }
    if (closed.isEmpty()) return
    val timeline = remember(closed, signature.totalMs) {
        GapTimeline(signature.totalMs, closed.map { LocatedSpan(it.startMs, checkNotNull(it.endMs)) })
    }
    val summary = appText(R.string.signature_gap_total, closed.size, duration(timeline.lostMs))
    val access = Modifier.recordAccessibility(
        closed, appText(R.string.choose_gps_gap), key = { it.startMs },
        label = { index, gap -> appText(R.string.gps_gap_alt, index + 1) + " · " + duration(gap.startMs) },
        firstAction = appText(R.string.gps_gap_alt, 1), select = select
    )
    val amber = if (darkUi) Color(0xffffbf57) else Color(0xffa15c05)
    HorizontalDivider(color = Hairline, thickness = .5.dp)
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(appText(R.string.signature_location), Modifier.weight(1f), color = Ink,
                fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Text(summary, fontWeight = FontWeight.SemiBold, color = amber, fontSize = 13.sp)
        }
        // The touch surface extends well beyond the narrow colored band.
        Box(Modifier.fillMaxWidth().height(46.dp).pointerInput(timeline) {
            detectTapGestures { point ->
                timeline.hit(point.x, size.width.toFloat(), 23.dp.toPx())?.let { select(closed[it]) }
            }
        }.then(access).semantics {
            contentDescription = summary
        }, contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxWidth().height(13.dp).clip(CircleShape)) {
                val unit = size.width / timeline.totalMs
                val height = size.height
                drawRect(Subtle)
                for (span in signature.located) {
                    drawRect(Color(0xff14ad98), Offset(span.startMs * unit, 0f),
                        Size((span.endMs - span.startMs) * unit, height))
                }
                val minWidth = 3.dp.toPx()
                val spacing = 6.dp.toPx()
                for (gap in timeline.gaps) {
                    val left = (gap.startMs * unit).coerceAtMost(size.width - minWidth)
                    val right = maxOf(left + minWidth, gap.endMs * unit)
                    drawRect(CardSurface, Offset(left - 1.dp.toPx(), 0f), Size(right - left + 2.dp.toPx(), height))
                    clipRect(left = left, right = right) {
                        drawRect(Color(0xffffce70))
                        var x = left - height
                        while (x < right) {
                            drawLine(Color(0xffeb8b13), Offset(x, height), Offset(x + height, 0f), 2.dp.toPx())
                            x += spacing
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(duration(0), color = Muted, fontSize = 12.sp)
            Text(appText(R.string.signature_gap_hint), Modifier.weight(1f), textAlign = TextAlign.Center,
                color = Muted, fontSize = 12.sp, lineHeight = 16.sp)
            Text(duration(timeline.totalMs), color = Muted, fontSize = 12.sp)
        }
        Text(appText(R.string.signature_gap_note), Modifier.padding(top = 8.dp),
            color = Muted, fontSize = 13.sp, lineHeight = 18.sp)
    }
}
