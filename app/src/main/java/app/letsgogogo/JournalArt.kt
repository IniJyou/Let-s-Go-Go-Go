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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.drawscope.*

val Sky get() = if (darkUi) Color(0xff51a7ff) else Color(0xff007aff)
val Purple get() = if (darkUi) Color(0xffd387fa) else Color(0xffaf52de)
val Cyan get() = if (darkUi) Color(0xff4dcde1) else Color(0xff30b0c7)
val Rose get() = if (darkUi) Color(0xffff6383) else Color(0xffff2d55)
val Iris get() = if (darkUi) Color(0xff9996ff) else Color(0xff5856d6)

enum class LogType(private val titleId: Int) {
    WATER(R.string.log_water), WEIGHT(R.string.log_weight), MOOD(R.string.log_mood), SLEEP(R.string.log_sleep);

    val title get() = appText(titleId)
}

sealed interface LogValue {
    data class Water(val ml: Int) : LogValue
    data class Weight(val kg: Double, val cm: Double?) : LogValue
    data class Feeling(val label: String, val level: Int) : LogValue
    data class Rest(val bed: Int, val wake: Int) : LogValue
}

@Composable
fun WaterGlass(fill: Float, modifier: Modifier) {
    val level by rememberedFill(fill, 500)
    Canvas(modifier) {
        scale(size.minDimension / 100f, pivot = Offset.Zero) {
            val vessel = Path().apply {
                moveTo(16f, 13f); lineTo(84f, 13f); lineTo(76f, 86f)
                quadraticTo(76f, 95f, 50f, 95f)
                quadraticTo(24f, 95f, 24f, 86f); close()
            }
            drawPath(vessel, Brush.horizontalGradient(listOf(Color(0xffbce7ff), Color(0xffeefaff),
                Color(0xffcaeaff)), startX = 15f, endX = 85f))
            clipPath(vessel) {
                val y = 91f - 74f * level
                if (level > 0) {
                    drawRect(Brush.verticalGradient(listOf(Color(0xff57d5ff), Sky), y, 96f),
                        Offset(14f, y), Size(76f, 100f-y))
                    drawOval(Color(0xff88e8ff), Offset(14f, y - 5), Size(72f, 11f))
                }
                drawLine(Color.White.copy(.8f), Offset(28f, 24f), Offset(33f, 79f), 4f, StrokeCap.Round)
                repeat(3) { i ->
                    drawLine(Color.White, Offset(57f, 35f+i*18), Offset(69f, 35f+i*18), 2.7f, StrokeCap.Round)
                }
            }
            drawPath(vessel, Sky.copy(.4f), style = Stroke(2f))
            drawOval(Color(0xffecfbff), Offset(16f, 6f), Size(68f, 14f))
            drawOval(Color(0xff6fc8ff), Offset(16f, 6f), Size(68f, 14f), style = Stroke(2.5f))
        }
    }
}

fun moodColor(level: Int): Color = when (level) {
    0 -> Color(0xff8472ef)
    1 -> Color(0xff589ef9)
    2 -> Color(0xff51c9bb)
    3 -> Color(0xffffad49)
    else -> Color(0xffff7183)
}

@Composable
fun MoodOrb(level: Int, modifier: Modifier, moving: Boolean = false, patternColor: Int? = null) {
    val color by animateColorAsState(patternColor?.let { Color(it) } ?: moodColor(level), label = "心情色彩")
    val angle = if (moving) rememberInfiniteTransition(label = "光球").animateFloat(
        0f, 360f, infiniteRepeatable(tween(18000, easing = LinearEasing)), label = "流动"
    ).value else 0f
    Canvas(modifier) {
        val r = size.minDimension / 2
        drawCircle(Brush.radialGradient(listOf(color.copy(.9f), color.copy(0f)), radius = r))
        val petals = level + 3
        repeat(petals) { i ->
            rotate(angle + i * 180f / petals) {
                val w = r * (.7f + level * .06f)
                drawOval(Brush.radialGradient(listOf(Color.White, color.copy(.73f),color.copy(.26f)), radius = r),
                    Offset(r * .12f, r - w/2), Size(r * 1.76f, w))
            }
        }
        drawCircle(Color.White.copy(.95f), r * .14f)
    }
}

@Composable
fun QuickArt(kind: LogType?, modifier: Modifier) {
    when (kind) {
        LogType.WATER -> WaterGlass(.66f, modifier)
        LogType.MOOD -> MoodOrb(3, modifier)
        else -> Canvas(modifier) {
            scale(size.minDimension / 100f, pivot = Offset.Zero) {
                when (kind) {
                    LogType.WEIGHT -> {
                        drawRoundRect(Brush.linearGradient(listOf(Color(0xffddadff), Purple, Iris),
                            end = Offset(95f, 95f)), Offset(5f, 7f), Size(90f, 86f), CornerRadius(23f))
                        drawArc(Color.White, 220f, 100f, true, Offset(12f, 18f), Size(76f, 76f))
                        drawLine(Purple, Offset(50f, 54f), Offset(60f, 28f), 4f, StrokeCap.Round)
                        drawCircle(Color.White.copy(.55f), 4f, Offset(50f, 74f))
                    }
                    LogType.SLEEP -> {
                        drawPath(Path().apply {
                            moveTo(52f, 6f)
                            cubicTo(-14f, 8f, -2f, 111f, 63f, 90f)
                            quadraticTo(85f, 84f, 92f, 62f)
                            cubicTo(52f, 75f, 30f, 35f, 52f, 6f)
                        }, Brush.linearGradient(listOf(Color(0xff73dfff), Iris), end = Offset(85f, 96f)))
                        drawPath(Path().apply {
                            moveTo(74f, 9f); lineTo(80f, 23f); lineTo(94f, 29f); lineTo(80f, 35f)
                            lineTo(74f, 49f); lineTo(68f, 35f); lineTo(54f, 29f); lineTo(68f, 23f)
                        }, Color(0xffffbc38))
                    }
                    else -> {
                        val c = Offset(50f, 50f)
                        drawCircle(Coral, 47f, c)
                        drawCircle(Color.White, 40f, c)
                        repeat(12) { rotate(it*30f, c) {
                            drawLine(Muted, Offset(50f, 14f), Offset(50f, 20f), 3f, StrokeCap.Round)
                        } }
                        drawLine(Ink, c, Offset(32f, 36f), 6f, StrokeCap.Round)
                        drawLine(Coral, c, Offset(63f, 22f), 5f, StrokeCap.Round)
                    }
                }
            }
        }
    }
}
