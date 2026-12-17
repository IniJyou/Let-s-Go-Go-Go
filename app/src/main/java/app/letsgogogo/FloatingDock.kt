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
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.*
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import android.view.HapticFeedbackConstants

private val tabs = listOf(Screen.Today, Screen.Home, Screen.History)
private val labels get() = listOf(appText(R.string.today), appText(R.string.workout), appText(R.string.history))

private fun Modifier.glass() = shadow(12.dp, CircleShape, ambientColor = Color.Black.copy(.13f),
    spotColor = Color.Black.copy(.18f)).clip(CircleShape)
    .background(Brush.verticalGradient(listOf(CardSurface.copy(.92f), CardSurface.copy(.82f))))
    .border(1.dp, if (darkUi) Subtle else Color.White.copy(.88f), CircleShape)

@Composable
fun FloatingDock(page: Screen, backdrop: GraphicsLayer?, select: (Screen) -> Unit, quick: () -> Unit) {
    val view = LocalView.current
    val selected = tabs.indexOf(page)
    val position by animateFloatAsState(selected.toFloat(), tween(TabMillis, easing = TabEase), label = "标签位置")
    val tint by animateColorAsState(if (selected == 1) Coral else Sky, tween(210), label = "标签颜色")
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    val bounce by animateFloatAsState(if (pressed) .89f else 1f, spring(.58f, 570f), label = "按下")
    fun feedback() { view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP) }

    Box(Modifier.fillMaxWidth().navigationBarsPadding()) {
        if (backdrop != null) {
            // Replay only the strip behind the floating controls. Older devices use the fade alone.
            Box(Modifier.matchParentSize().padding(top = 26.dp).blur(18.dp).drawBehind {
                translate(top = size.height - backdrop.size.height) { drawLayer(backdrop) }
            })
        }
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(
            CanvasGray.copy(0f), CanvasGray.copy(.83f), CanvasGray
        ))))
        Row(Modifier.padding(start = DashboardInset, end = DashboardInset, top = 26.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(DashboardGap), verticalAlignment = Alignment.CenterVertically) {
            BoxWithConstraints(Modifier.weight(1f).glass().padding(horizontal = 8.dp, vertical = 6.dp)) {
                val width = maxWidth / 3
                Box(Modifier.matchParentSize()) {
                    Box(Modifier.offset { androidx.compose.ui.unit.IntOffset((width * position).roundToPx(), 0) }
                        .width(width).fillMaxHeight()
                        .background(tint.copy(.12f), CircleShape))
                }
                Row(Modifier.selectableGroup()) {
                    tabs.forEachIndexed { index, tab ->
                        val active = index == selected
                        val color by animateColorAsState(if (!active) DashboardSecondary else if (index == 1) Coral else Sky,
                            tween(180, easing = TabEase), label = "标签")
                        Column(Modifier.weight(1f).heightIn(min = 46.dp).clip(CircleShape)
                            .pressSelect(active, role = Role.Tab) { feedback(); select(tab) },
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                            when (index) {
                                0 -> Canvas(Modifier.size(20.dp)) {
                                    val u = size.width / 24
                                    for (x in listOf(3,13)) for (y in listOf(3,13)) {
                                        drawRoundRect(color, Offset(x*u, y*u), Size(u*8,u*8), CornerRadius(u*2.5f))
                                    }
                                }
                                1 -> LineIcon(Symbol.RUN, color, Modifier.size(20.dp))
                                else -> Canvas(Modifier.size(20.dp)) {
                                    val u = size.width / 24
                                    drawRoundRect(color, Offset(4*u,2*u), Size(16*u,20*u), CornerRadius(u*2), Stroke(2*u))
                                    drawLine(color, Offset(4*u,17*u), Offset(20*u,17*u), 2*u)
                                }
                            }
                            Text(labels[index], fontSize = 10.sp, lineHeight = 14.sp,
                                fontWeight = FontWeight.SemiBold, color = color)
                        }
                    }
                }
            }
            Box(Modifier.size(58.dp).scale(bounce).glass().semantics { contentDescription = appText(R.string.quick_log) }
                .clickable(touch, indication = null, role = Role.Button) { feedback(); quick() },
                contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(24.dp)) {
                    drawLine(Ink, center.copy(y = 4.dp.toPx()), center.copy(y = 20.dp.toPx()), 2.5.dp.toPx(), StrokeCap.Round)
                    drawLine(Ink, center.copy(x = 4.dp.toPx()), center.copy(x = 20.dp.toPx()), 2.5.dp.toPx(), StrokeCap.Round)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickMenu(close: () -> Unit, plan: () -> Unit, open: (LogType) -> Unit) {
    ModalBottomSheet(onDismissRequest = close, containerColor = CanvasGray, shape = RoundedCornerShape(
        topStart = 30.dp, topEnd = 30.dp), sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        dragHandle = { Box(Modifier.padding(top = 10.dp).size(38.dp, 4.dp).background(Muted.copy(.32f), CircleShape)) }) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(appText(R.string.quick_log), Modifier.weight(1f), fontSize = 21.sp, fontWeight = FontWeight.Bold)
                TextButton(close) { Text(appText(R.string.close), color = Sky) }
            }
            Surface(plan, shape = CardShape, color = CardSurface) {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    QuickArt(null, Modifier.size(44.dp))
                    Text(appText(R.string.add_plan), Modifier.weight(1f).padding(start = 12.dp), fontWeight = FontWeight.Bold)
                    Text("＋", color = Coral, fontSize = 24.sp)
                }
            }
            LogType.entries.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    pair.forEach { type ->
                        Surface({ open(type) }, Modifier.weight(1f), shape = CardShape, color = CardSurface) {
                            Column(Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                QuickArt(type, Modifier.size(54.dp))
                                Text(type.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}
