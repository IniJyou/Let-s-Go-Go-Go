package app.letsgogogo

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun IndoorStage(chosen: Sport, height: Dp, width: Dp, linked: Boolean, pick: (Sport) -> Unit) {
    val options = if (linked) listOf(chosen) else listOf(Sport.BADMINTON, Sport.STRETCH)
    val measurer = rememberTextMeasurer()
    val titleStyle = LocalTextStyle.current.copy(fontWeight = FontWeight.Bold, fontSize = 18.sp)
    val titleWidth = options.maxOf { measurer.measure(it.title, titleStyle, softWrap = false).size.width }
    // Only shrink the illustration when the whole title would not fit beside it.
    val artLimit = width - 14.dp * 2 - 12.dp * 2 - 24.dp - with(LocalDensity.current) { titleWidth.toDp() }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        options.forEach { sport ->
            val active = sport == chosen
            val rowHeight = if (linked) height else (height - 10.dp) / 2
            val tint = if (sport == Sport.BADMINTON) Color(0xffd8f7ef) else Color(0xffebe5ff)
            Row(Modifier.fillMaxWidth().heightIn(min = rowHeight)
                .then(if (linked) Modifier else Modifier.pressSelect(active, Role.RadioButton) { pick(sport) })
                .clip(SportCard)
                .background(Brush.horizontalGradient(listOf(if (darkUi) tint.copy(.16f) else tint, CardSurface, CardSurface)))
                .border(if (active) 1.8.dp else .5.dp, if (active) Coral else Hairline, DashboardCard)
                .padding(horizontal = 14.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val artSize = (rowHeight - 12.dp).coerceIn(60.dp, 105.dp).coerceAtMost(artLimit.coerceAtLeast(36.dp))
                GearArt(sport, Modifier.size(artSize))
                Column(Modifier.weight(1f)) {
                    Text(sport.title, style = titleStyle)
                    Text(if (sport == Sport.BADMINTON) appText(R.string.court_training) else appText(R.string.cool_down),
                        fontSize = 12.sp, color = DashboardSecondary)
                }
                Box(Modifier.size(24.dp).border(1.5.dp, if (active) Coral else Subtle, CircleShape)
                    .background(if (active) Coral else CardSurface, CircleShape), contentAlignment = Alignment.Center) {
                    if (active) Text("✓", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 15.sp)
                }
            }
        }
    }
}

@Composable
fun GearArt(sport: Sport, modifier: Modifier) {
    Canvas(modifier) {
        scale(size.minDimension / 100f, pivot = Offset.Zero) {
            drawOval(Ink.copy(.08f), Offset(6f,84f), Size(86f,9f))
            if (sport == Sport.BADMINTON) {
                val teal = Color(0xff01847c)
                rotate(35f, Offset(43f,50f)) {
                    drawLine(teal, Offset(43f,43f), Offset(43f,93f), 3.5f)
                    drawLine(Ink, Offset(43f,75f), Offset(43f,95f), 8f, StrokeCap.Round)
                    repeat(5) { drawLine(Color(0xff7cdfc7), Offset(39f,75f + 4*it), Offset(47f,78f+4*it), 1.3f) }
                    drawOval(Color.White, Offset(21f,2f), Size(44f,53f))
                    for (i in -3..3) {
                        val f = kotlin.math.sqrt(1f - i*i/16f)
                        drawLine(teal.copy(.36f),Offset(43f+i*5,28f-26*f),Offset(43f+i*5,28f+26*f),1.2f)
                        drawLine(teal.copy(.36f),Offset(43f-22*f,28f+i*6),Offset(43f+22*f,28f+i*6),1.2f)
                    }
                    drawOval(teal, Offset(21f,2f), Size(44f,53f), style = Stroke(4.4f))
                    drawArc(Color(0xff55d3a8),190f,116f,false,Offset(21f,2f),Size(44f,53f),style = Stroke(3.4f))
                }
                rotate(32f, Offset(75f,68f)) {
                    val feather = Path().apply {
                        moveTo(58f,52f); lineTo(92f,52f); lineTo(82f,77f); lineTo(68f,77f); close()
                    }
                    drawPath(feather, Color(0xffffed99))
                    drawPath(feather, Color(0xffe6ab28), style = Stroke(1.8f))
                    repeat(4) { drawLine(Color.White, Offset(62f+it*8,53f), Offset(70f+it*3,76f),2f) }
                    drawCircle(Coral,8f,Offset(75f,79f))
                    drawLine(Ink,Offset(67f,76f),Offset(83f,76f),3.5f)
                }
            } else {
                val plum = Color(0xff6851b5)
                drawRoundRect(Color(0xff7cb9fa),Offset(63f,20f),Size(23f,53f),CornerRadius(9f))
                drawRoundRect(Color(0xff315eaa),Offset(67f,12f),Size(15f,11f),CornerRadius(3f))
                drawRoundRect(Color.White.copy(.6f),Offset(67f,28f),Size(4f,22f),CornerRadius(4f))
                rotate(-18f, Offset(48f,56f)) {
                    drawRoundRect(Brush.verticalGradient(listOf(Color(0xffa890fc),Color(0xffcfc4ff),plum),
                        36f,81f), Offset(9f,36f),Size(77f,45f),CornerRadius(12f))
                    drawOval(plum,Offset(62f,36f),Size(28f,45f))
                    repeat(3) { i ->
                        drawOval(Color(0xffccbfff),Offset(65f+3*i,40f+5*i), Size(22f-6*i,37f-10*i),style = Stroke(2f))
                    }
                    drawLine(Coral,Offset(32f,36f),Offset(32f,81f),9f)
                    drawRoundRect(Color(0xffff996e),Offset(25f,51f),Size(14f,11f),CornerRadius(3f))
                    drawArc(Coral,180f,180f,false,Offset(27f,21f),Size(35f,32f),style = Stroke(4f))
                }
            }
        }
    }
}
