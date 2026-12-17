package app.letsgogogo

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// The master uses softer corners for action cards, tighter ones for data groups.
internal val DashboardCard = RoundedCornerShape(22.dp)
internal val TrendShape = RoundedCornerShape(18.dp)
internal val DashboardInset = 16.dp
internal val DashboardGap = 12.dp
internal val DashboardSecondary get() = if (darkUi) Color(0xffb2b3bc) else Color(0xff797981)
internal val Hairline get() = if (darkUi) Color(0xff303138) else Color(0x173c3c43)
internal val PillFill get() = if (darkUi) Color(0xff303138) else Color(0x1f767680)
internal val ActivityGradient = Brush.linearGradient(listOf(Color(0xffff5722), Color(0xffff3b30)))

internal fun Modifier.dashboardCard(shape: RoundedCornerShape = DashboardCard) =
    clip(shape).background(CardSurface).border(.5.dp, Hairline, shape)

@Composable
internal fun DashboardColumn(
    scroll: ScrollState, gap: Dp = DashboardGap, content: @Composable ColumnScope.() -> Unit
) {
    Column(Modifier.fillMaxSize().verticalScroll(scroll)
        .padding(start = DashboardInset, end = DashboardInset, top = 16.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(gap), content = content)
}

@Composable
internal fun DashboardTitle(title: String, date: String? = null, status: String? = null, tint: Color = Coral) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 2.dp)) {
        if (date != null) Text(date, color = DashboardSecondary, fontSize = 12.5.sp,
            lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, letterSpacing = .3.sp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), fontSize = 34.sp, lineHeight = 40.sp,
                letterSpacing = (-.85).sp, fontWeight = FontWeight.Bold, color = Ink)
            if (status != null) {
                Row(Modifier.background(tint.copy(alpha = .12f), CircleShape)
                    .padding(horizontal = 11.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(6.dp).background(tint, CircleShape))
                    Text(status, fontSize = 12.sp, lineHeight = 18.sp, color = tint,
                        fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp)
                }
            }
        }
    }
}

@Composable
internal fun DashboardNumber(
    value: String, unit: String = "", size: Int = 23, color: Color = Ink
) {
    Row(verticalAlignment = Alignment.Bottom) {
        Text(value, Modifier.alignByBaseline().updatedNumber(value), color = color, maxLines = 1,
            style = TextStyle(fontSize = size.sp, lineHeight = (size + 5).sp, fontWeight = FontWeight.Bold,
                letterSpacing = (-.025 * size).sp, fontFeatureSettings = "tnum"))
        if (unit.isNotEmpty()) {
            Text(unit, Modifier.alignByBaseline().padding(start = 4.dp), color = DashboardSecondary,
                fontSize = (if (size > 25 || unit == "h" || unit == "m") 13 else 11).sp,
                lineHeight = 15.sp, letterSpacing = 0.sp, maxLines = 1)
        }
    }
}

internal enum class Topic(val symbol: Symbol) {
    ACTIVITY(Symbol.RUN), STEPS(Symbol.FLAME), PLAN(Symbol.CALENDAR),
    SLEEP(Symbol.SLEEP), BODY(Symbol.SCALE), MIND(Symbol.FLOWER), WATER(Symbol.DROP);
    val color get() = when (this) {
        ACTIVITY, STEPS -> Coral
        PLAN -> Rose
        SLEEP -> Cyan
        BODY -> Purple
        MIND -> Iris
        WATER -> Sky
    }
}

@Composable
internal fun TopicIcon(topic: Topic, size: Dp) {
    val tint = topic.color
    when (topic) {
        Topic.SLEEP -> Canvas(Modifier.size(size)) {
            val u = this.size.width / 24
            fun block(left: Int, top: Int, width: Int, height: Int, radius: Float) {
                drawRoundRect(tint, Offset(left * u, top * u), Size(width * u, height * u), CornerRadius(radius * u))
            }
            block(5, 5, 8, 4, 1.5f)
            block(2, 10, 20, 6, 2f)
            block(2, 13, 2, 6, 1f)
            block(20, 13, 2, 6, 1f)
        }
        Topic.STEPS -> Canvas(Modifier.size(size)) {
            val u = this.size.width / 24
            val flame = Path().apply {
                moveTo(13.5f*u, 1.5f*u)
                cubicTo(15*u, 7*u, 7*u, 10*u, 10*u, 14*u)
                cubicTo(13*u, 17*u, 17*u, 12*u, 16*u, 8*u)
                cubicTo(25*u, 15*u, 18*u, 23*u, 12*u, 22*u)
                cubicTo(4*u, 22*u, 2*u, 14*u, 7*u, 9*u)
                lineTo(7*u, 12*u)
                cubicTo(7*u, 8*u, 13*u, 5*u, 13.5f*u, 1.5f*u)
                close()
            }
            drawPath(flame, tint)
        }
        else -> LineIcon(topic.symbol, tint, Modifier.size(size))
    }
}

@Composable
internal fun TopicLabel(topic: Topic, title: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
        TopicIcon(topic, 16.dp)
        Text(title, fontWeight = FontWeight.SemiBold, fontSize = 13.sp,
            lineHeight = 18.sp, letterSpacing = 0.sp, color = topic.color)
    }
}

@Composable
internal fun DashboardChevron() {
    Canvas(Modifier.size(14.dp)) {
        val u = size.width / 14
        val center = Offset(9*u, 7*u)
        for (edge in listOf(3f, 11f)) {
            drawLine(Color(0xffa4a4aa), Offset(5*u, edge*u), center, 1.7f*u, StrokeCap.Round)
        }
    }
}
