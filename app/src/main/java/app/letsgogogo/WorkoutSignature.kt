package app.letsgogogo

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
internal fun SignatureButton(
    workout: Workout, data: WorkoutSignature, meters: Double?, animate: Boolean
) {
    var open by rememberSaveable(workout.id) { mutableStateOf(false) }
    Column(Modifier.width(100.dp).pressClick(label = appText(R.string.signature_expand)) { open = true },
        horizontalAlignment = Alignment.CenterHorizontally) {
        SignatureGraphic(workout.sport, data, 98.dp, animate = animate)
        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(appText(R.string.signature_label), fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = Ink)
            DashboardChevron()
        }
    }
    if (open) SignatureSheet(workout, data, meters) { open = false }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SignatureSheet(workout: Workout, data: WorkoutSignature, meters: Double?, close: () -> Unit) {
    var selected by remember { mutableStateOf<SignatureLayer?>(null) }
    val toggle: (SignatureLayer) -> Unit = { layer -> selected = layer.takeUnless { selected == it } }
    ModalBottomSheet(
        onDismissRequest = close, containerColor = CanvasGray,
        shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        dragHandle = { Box(Modifier.padding(top = 10.dp).size(40.dp, 4.dp).background(Muted.copy(.32f), CircleShape)) }
    ) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(close, Modifier.width(68.dp), contentPadding = PaddingValues(0.dp)) {
                    Text(appText(R.string.close), color = Sky, fontSize = 16.sp)
                }
                Text(appText(R.string.signature_title), Modifier.weight(1f), fontWeight = FontWeight.Bold,
                    fontSize = 18.sp, textAlign = TextAlign.Center)
                Spacer(Modifier.width(68.dp))
            }
            Column(Modifier.fillMaxWidth().dashboardCard().padding(vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text(workout.sport.displayName, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                val end = Instant.ofEpochMilli(workout.startedAt + data.totalMs)
                    .atZone(ZoneId.of(workout.startZone)).format(DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT))
                Text(dateLabel(workout) + " – " + end, color = Muted, fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                SignatureGraphic(workout.sport, data, 250.dp, selected = selected, select = toggle)
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.Center) {
                    if (meters != null) {
                        DashboardNumber(distanceKm(meters), appText(R.string.km), 19)
                        Box(Modifier.padding(horizontal = 12.dp).size(1.dp, 24.dp).background(Hairline))
                    }
                    DashboardNumber(duration(data.activeMs), appText(R.string.signature_active), 19)
                }
                if (data.pausedMs > 0) {
                    Text(appText(R.string.paused_alt_354) + duration(data.pausedMs), fontSize = 13.sp, color = Muted)
                }
            }
            Spacer(Modifier.height(12.dp))
            Column(Modifier.fillMaxWidth().dashboardCard()) {
                val color = workout.sport.signatureInk
                val timeHint = if (data.completeTurns > 0)
                    appText(R.string.signature_long, data.completeTurns, duration(data.activeMs % MILLIS_PER_TURN))
                else appText(R.string.signature_clockwise)
                LayerRow(SignatureLayer.TIME, color, appText(R.string.signature_duration), timeHint,
                    duration(data.activeMs), selected, toggle)
                data.ratio?.let { ratio ->
                    val ratioHint = if (data.pausedMs == 0L) appText(R.string.signature_no_pause)
                    else appText(R.string.signature_rest, duration(data.pausedMs))
                    val percent = String.format(Locale.ROOT, "%.1f", ratio * 100).removeSuffix(".0") + "%"
                    LayerRow(SignatureLayer.RATIO, color, appText(R.string.signature_ratio), ratioHint,
                        percent, selected, toggle)
                }
                if (data.speedCount > 0) {
                    val speedHint = appText(if (data.speedCount == SPEED_BINS) R.string.signature_speed_hint
                        else R.string.signature_missing)
                    LayerRow(SignatureLayer.SPEED, color, appText(R.string.signature_speed), speedHint,
                        appText(R.string.signature_count, data.speedCount, SPEED_BINS), selected, toggle)
                }
            }
            Text(appText(if (selected == null) R.string.signature_select else R.string.signature_reset),
                Modifier.padding(vertical = 12.dp), color = Muted, fontSize = 12.sp, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun LayerRow(
    layer: SignatureLayer, color: Color, title: String, description: String, value: String,
    selected: SignatureLayer?, toggle: (SignatureLayer) -> Unit
) {
    val active = layer == selected
    if (layer != SignatureLayer.TIME) HorizontalDivider(color = Hairline, thickness = .5.dp)
    Row(Modifier.fillMaxWidth().pressSelect(active, Role.RadioButton) { toggle(layer) }
        .background(if (active) color.copy(.12f) else Color.Transparent)
        .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(34.dp).background(color.copy(.12f), CircleShape).padding(9.dp)) {
            val width = 2.5.dp.toPx()
            val stroke = Stroke(width, cap = StrokeCap.Round)
            when (layer) {
                SignatureLayer.TIME -> drawArc(color, -90f, 270f, false, style = stroke)
                SignatureLayer.RATIO -> {
                    drawCircle(color.copy(.27f), style = stroke)
                    drawArc(color, -90f, 300f, false, style = stroke)
                }
                SignatureLayer.SPEED -> {
                    listOf(.2f, .45f, .3f, .14f).forEachIndexed { i, bar ->
                        val delta = Offset(0f, size.height * bar)
                        val point = Offset(size.width * i / 3f, center.y)
                        drawLine(color, point - delta, point + delta, width, StrokeCap.Round)
                    }
                }
            }
        }
        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
            Text(title, fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold)
            Text(description, fontSize = 12.sp, lineHeight = 17.sp, color = Muted)
        }
        Digits(value, 15)
    }
}
