package app.letsgogogo

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

val CanvasGray get() = if (darkUi) Color(0xff101114) else Color(0xfff2f2f7)
val Ink get() = if (darkUi) Color(0xfff4f4f8) else Color(0xff141419)
val Muted get() = if (darkUi) Color(0xffb6b6c0) else Color(0xff62626e)
val Subtle get() = if (darkUi) Color(0xff393a41) else Color(0xffe7e7ee)
val Coral = Color(0xffff453a)
val DeepCoral get() = if (darkUi) Color(0xffff8276) else Color(0xffbb2f27)
val CoralTint get() = if (darkUi) Color(0xff492522) else Color(0xffffe9e5)
val Aqua get() = if (darkUi) Color(0xff57dae7) else Color(0xff117c8a)
val AquaTint get() = if (darkUi) Color(0xff133a40) else Color(0xffdff5f8)
val Blue get() = if (darkUi) Color(0xff9cb4ff) else Color(0xff344fc3)
val BlueTint get() = if (darkUi) Color(0xff202f59) else Color(0xffe9edff)
val Green get() = if (darkUi) Color(0xff65de93) else Color(0xff1d763e)
val GreenTint get() = if (darkUi) Color(0xff153723) else Color(0xffe1f5e7)
val CardShape = RoundedCornerShape(24.dp)

internal val CardSurface get() = if (darkUi) Color(0xff1d1e23) else Color.White
internal val InputSurface get() = if (darkUi) Color(0xff2c2d33) else Color(0xfff6f6fa)
private val colors get() = if (darkUi) darkColorScheme(
    primary = DeepCoral, onPrimary = Color.Black,
    primaryContainer = CoralTint, onPrimaryContainer = DeepCoral,
    secondary = Sky, onSecondary = Color.Black,
    background = CanvasGray, onBackground = Ink,
    surface = CardSurface, onSurface = Ink, surfaceContainer = CardSurface,
    surfaceContainerHigh = CardSurface, surfaceVariant = InputSurface, onSurfaceVariant = Muted,
    outline = Muted, outlineVariant = Subtle, error = DeepCoral
) else lightColorScheme(
    primary = DeepCoral,
    onPrimary = Color.White,
    primaryContainer = CoralTint,
    onPrimaryContainer = DeepCoral,
    secondary = DeepCoral,
    onSecondary = Color.White,
    secondaryContainer = CoralTint,
    onSecondaryContainer = DeepCoral,
    background = CanvasGray,
    onBackground = Ink,
    surface = Color.White,
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color.White,
    onSurface = Ink,
    surfaceVariant = CanvasGray,
    onSurfaceVariant = Muted,
    outline = Muted,
    outlineVariant = Subtle,
    error = DeepCoral
)

@Composable
fun GoTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, content = content)
}

@Composable
fun Sheet(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier.fillMaxWidth(), shape = CardShape, color = CardSurface) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}

@Composable
fun SectionLabel(title: String, action: @Composable (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), fontSize = 20.sp, fontWeight = FontWeight.Bold)
        action?.invoke()
    }
}

@Composable
fun Digits(value: String, size: Int, modifier: Modifier = Modifier, color: Color = Ink) {
    Text(
        value,
        modifier,
        color = color,
        maxLines = 1,
        style = TextStyle(
            fontSize = size.sp,
            lineHeight = (size + 6).sp,
            letterSpacing = (-0.04 * size).sp,
            fontFeatureSettings = "tnum",
            fontWeight = FontWeight.ExtraBold
        )
    )
}

enum class Symbol { RUN, WALK, CYCLE, PIN, BADMINTON, STRETCH, CALENDAR, TIMER, HISTORY, MEAL, SLEEP, BACK,
    DROP, FLAME, FLOWER, SCALE }

fun Sport.symbol(): Symbol = when (this) {
    Sport.RUN -> Symbol.RUN
    Sport.WALK -> Symbol.WALK
    Sport.CYCLE -> Symbol.CYCLE
    Sport.BADMINTON -> Symbol.BADMINTON
    Sport.STRETCH -> Symbol.STRETCH
}

@Composable
fun Badge(symbol: Symbol, color: Color, tint: Color, size: Int = 42) {
    Box(
        Modifier.size(size.dp).clip(RoundedCornerShape((size * 0.30).dp)).background(tint),
        contentAlignment = Alignment.Center
    ) {
        LineIcon(symbol, color, Modifier.size((size * 0.52).dp))
    }
}

@Composable
fun LineIcon(symbol: Symbol, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val unit = size.minDimension / 24f
        fun point(x: Int, y: Int) = Offset(x * unit, y * unit)
        val stroke = 1.9f * unit
        fun trace(vararg points: Pair<Int, Int>) {
            points.asList().zipWithNext { (x, y), (nextX, nextY) ->
                drawLine(color, point(x, y), point(nextX, nextY), stroke, StrokeCap.Round)
            }
        }
        fun dot(x: Int, y: Int, r: Float) = drawCircle(color, r * unit, point(x, y))
        when (symbol) {
            Symbol.DROP, Symbol.FLAME -> {
                val path = Path().apply {
                    moveTo(12 * unit, 1 * unit)
                    cubicTo(11 * unit, 6 * unit, 4 * unit, 9 * unit, 4 * unit, 14 * unit)
                    cubicTo(4 * unit, 25 * unit, 20 * unit, 25 * unit, 20 * unit, 14 * unit)
                    if (symbol == Symbol.FLAME) {
                        lineTo(18 * unit, 7 * unit); lineTo(14 * unit, 12 * unit)
                    }
                    close()
                }
                drawPath(path, color)
                drawCircle(Color.White, 2.2f * unit, point(11, 17))
            }
            Symbol.FLOWER -> {
                repeat(8) {
                    val angle = it * Math.PI / 4
                    drawCircle(color, unit * 3.7f, Offset((12 + 6*kotlin.math.cos(angle)).toFloat()*unit,
                        (12 + 6*kotlin.math.sin(angle)).toFloat()*unit))
                }
                drawCircle(Color.White, 2.5f*unit, point(12,12))
            }
            Symbol.SCALE -> {
                drawRoundRect(color, point(3,3), androidx.compose.ui.geometry.Size(18*unit,18*unit),
                    androidx.compose.ui.geometry.CornerRadius(4*unit), style = Stroke(stroke))
                trace(7 to 9, 10 to 7, 14 to 7, 17 to 9)
                trace(12 to 13, 14 to 10)
            }
            Symbol.RUN -> {
                dot(16, 4, 2f)
                trace(4 to 10, 9 to 8, 14 to 9, 18 to 12, 22 to 11)
                trace(14 to 9, 11 to 14, 16 to 16, 18 to 21)
                trace(11 to 14, 7 to 19, 2 to 19)
            }
            Symbol.WALK -> {
                dot(13, 4, 2f)
                trace(6 to 13, 10 to 9, 13 to 8, 16 to 12, 20 to 12)
                trace(13 to 8, 12 to 15, 16 to 19, 17 to 22)
                trace(12 to 15, 9 to 18, 7 to 22)
            }
            Symbol.CYCLE -> {
                drawCircle(color, 4.3f * unit, point(6, 16), style = Stroke(stroke))
                drawCircle(color, 4.3f * unit, point(18, 16), style = Stroke(stroke))
                trace(6 to 16, 9 to 10, 14 to 10, 11 to 16, 6 to 16)
                trace(18 to 16, 15 to 7, 18 to 7)
                trace(7 to 8, 10 to 8)
            }
            Symbol.PIN -> {
                drawCircle(color, 5.8f * unit, point(12, 9), style = Stroke(stroke))
                trace(7 to 13, 12 to 21, 17 to 13)
                dot(12, 9, 1.8f)
            }
            Symbol.BADMINTON -> {
                trace(6 to 14, 3 to 18, 3 to 20, 5 to 22, 7 to 22, 11 to 18)
                trace(6 to 14, 9 to 4, 14 to 3, 20 to 8, 21 to 13, 11 to 18, 6 to 14)
                trace(7 to 13, 14 to 6)
                trace(10 to 16, 18 to 10)
            }
            Symbol.STRETCH -> {
                dot(13, 4, 2f)
                trace(4 to 7, 9 to 11, 15 to 9, 20 to 5)
                trace(14 to 10, 12 to 15, 17 to 16, 20 to 21)
                trace(12 to 15, 8 to 20, 3 to 20)
            }
            Symbol.CALENDAR -> {
                trace(4 to 5, 20 to 5, 20 to 21, 4 to 21, 4 to 5)
                trace(4 to 10, 20 to 10)
                trace(8 to 3, 8 to 7)
                trace(16 to 3, 16 to 7)
                dot(9, 15, 1.35f)
                dot(15, 15, 1.35f)
            }
            Symbol.TIMER -> {
                drawCircle(color, 8f * unit, point(12, 13), style = Stroke(stroke))
                trace(9 to 2, 15 to 2)
                trace(12 to 8, 12 to 13, 15 to 15)
            }
            Symbol.HISTORY -> {
                trace(4 to 4, 20 to 4, 20 to 21, 4 to 21, 4 to 4)
                trace(8 to 10, 16 to 10)
                trace(8 to 15, 16 to 15)
            }
            Symbol.MEAL -> {
                trace(5 to 3, 5 to 10, 11 to 10, 11 to 3)
                trace(8 to 3, 8 to 21)
                trace(18 to 3, 15 to 9, 15 to 13, 19 to 13)
                trace(19 to 3, 19 to 21)
            }
            Symbol.SLEEP -> {
                val path = Path().apply {
                    moveTo(14 * unit, 3 * unit)
                    cubicTo(3 * unit, 1 * unit, 0f, 16 * unit, 9 * unit, 20 * unit)
                    cubicTo(14 * unit, 23 * unit, 21 * unit, 19 * unit, 22 * unit, 14 * unit)
                    cubicTo(15 * unit, 16 * unit, 10 * unit, 9 * unit, 14 * unit, 3 * unit)
                    close()
                }
                drawPath(path, color, style = Stroke(stroke))
            }
            Symbol.BACK -> trace(15 to 5, 8 to 12, 15 to 19)
        }
    }
}

fun duration(ms: Long): String {
    val seconds = ms / 1000
    val hours = seconds / 3600
    val minutes = seconds / 60 % 60
    return if (hours == 0L) String.format(Locale.ROOT, "%02d:%02d", minutes, seconds % 60)
    else String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds % 60)
}

fun clockTime(minute: Int): String = String.format(Locale.ROOT, "%02d:%02d", minute / 60, minute % 60)
