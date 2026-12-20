package app.letsgogogo

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToLong
import kotlinx.coroutines.delay

private val MapCanvas get() = if (darkUi) Color(0xff1b2726) else Color(0xffedf2ed)
private val MapGrid get() = if (darkUi) Color(0xff35433f) else Color(0xffdce7df)

data class GpsPreview(val current: GpsFix?, val precise: Boolean, val enabled: Boolean,
                      val asked: Boolean, val request: () -> Unit) {
    val canTrack get() = precise && enabled
    val status get() = when {
        !precise -> appText(R.string.precise_gps_needed)
        !enabled -> appText(R.string.location_off)
        current == null -> appText(R.string.finding_gps)
        else -> appText(R.string.gps_ready)
    }
}

@Composable
fun rememberGpsPreview(): GpsPreview {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var precise by remember { mutableStateOf(context.hasPreciseLocation()) }
    var enabled by remember { mutableStateOf(context.gpsEnabled()) }
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    var fix by remember { mutableStateOf<GpsFix?>(null) }
    var asked by rememberSaveable { mutableStateOf(false) }
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        precise = context.hasPreciseLocation()
    }

    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                precise = context.hasPreciseLocation()
                enabled = context.gpsEnabled()
                now = SystemClock.elapsedRealtime()
                delay(500)
            }
        }
    }
    val preview = precise && enabled
    LaunchedEffect(preview, lifecycle) {
        fix = null
        if (preview) lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            val motion = MotionFilter(::fixDistance)
            context.gpsSignals().collect { signal ->
                when (signal) {
                    is GpsSignal.Sample -> signal.location.validFix()?.let { sample ->
                        val previous = fix?.takeIf { sample.elapsedMs - it.elapsedMs < FIX_TIMEOUT_MS }
                        motion.filter(previous, sample, 26.0)?.let { fix = it }
                    }
                    GpsSignal.Unavailable -> fix = null
                }
            }
        }
    }
    val current = fix?.takeIf { it.elapsedMs >= now - FIX_TIMEOUT_MS && preview }

    return GpsPreview(current, precise, enabled, asked) {
        when {
            precise -> context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
            asked -> context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                "package:${context.packageName}".toUri()))
            else -> {
                asked = true
                val required = mutableListOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(
                    context, Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED) required.add(Manifest.permission.POST_NOTIFICATIONS)
                permissions.launch(required.toTypedArray())
            }
        }
    }
}

@Composable
fun GpsStage(gps: GpsPreview, height: Int) {
    var centerRequest by remember { mutableIntStateOf(0) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    val fix = gps.current
    Box {
        BasemapPanel(height, position = fix, interactive = true, centerRequest = centerRequest) {
            Box(Modifier.fillMaxWidth().height(height.dp).clip(DashboardCard).background(MapCanvas)
                .border(.5.dp, Hairline, DashboardCard)
                .pointerInput(fix != null) {
                    if (fix != null) detectDragGestures { change, delta ->
                        change.consume()
                        pan = Offset((pan.x + delta.x).coerceIn(-size.width*.5f, size.width*.5f),
                            (pan.y + delta.y).coerceIn(-size.height*.5f, size.height*.5f))
                    }
                }, contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) { translate(pan.x, pan.y) { offlineField() } }
                if (fix != null) {
                    val pulse by rememberInfiniteTransition(label = "定位").animateFloat(.25f, 1f,
                        infiniteRepeatable(tween(1600, easing = LinearEasing)), label = appText(R.string.current_location))
                    Canvas(Modifier.fillMaxSize().semantics { contentDescription = appText(R.string.gps_position) }) {
                        val dot = center + pan
                        drawCircle(Sky.copy((1-pulse)*.52f), 34.dp.toPx()*pulse, dot)
                        drawCircle(Color.White, 10.dp.toPx(), dot)
                        drawCircle(Sky, 7.dp.toPx(), dot)
                    }
                }
                Text(appText(R.string.offline_view), Modifier.align(Alignment.BottomStart).padding(13.dp),
                    fontSize = 11.sp, color = Muted)
            }
        }
        Box(Modifier.fillMaxWidth().height(height.dp).padding(12.dp)) {
            val info = if (fix != null) appText(R.string.gps_accuracy, fix.accuracy.roundToLong()) else appText(R.string.phone_gps)
            Text(info, Modifier.background(CardSurface.copy(.91f), CircleShape)
                .padding(horizontal = 12.dp, vertical = 6.dp), fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp, lineHeight = 17.sp)
            if (fix != null) {
                FilledIconButton({ pan = Offset.Zero; centerRequest++ }, Modifier.align(Alignment.BottomEnd)
                    .semantics { contentDescription = appText(R.string.recenter) },
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = CardSurface)) {
                    LineIcon(Symbol.PIN, Sky, Modifier.size(23.dp))
                }
            } else if (!gps.canTrack) {
                FilledTonalButton(gps.request, Modifier.align(Alignment.Center),
                    colors = ButtonDefaults.filledTonalButtonColors(containerColor = CardSurface, contentColor = Sky)) {
                    LineIcon(Symbol.PIN, Sky, Modifier.size(18.dp))
                    Text(when {
                        gps.precise -> appText(R.string.location_settings)
                        gps.asked -> appText(R.string.open_permissions)
                        else -> appText(R.string.enable_gps)
                    })
                }
            } else {
                Text(appText(R.string.tracking_starts_when_gps_is_ready), Modifier.align(Alignment.Center).background(CardSurface.copy(.92f),
                    CircleShape).padding(horizontal = 14.dp, vertical = 8.dp), color = Muted, fontSize = 13.sp)
            }
        }
    }
}

// A coordinate-free range display for the offline build. Only actual fixes produce markers.
internal fun DrawScope.offlineField() {
    val r = size.maxDimension
    drawCircle(Brush.radialGradient(if (darkUi) listOf(Color(0xff16413b), Color(0xff202f31), Color(0xff182d47)) else listOf(Color(0xffc9ebdc), Color(0xfff0f3e9), Color(0xffd6e8fa)),
        center, r), r, center)
    for (i in 1..7) drawCircle(Color.White.copy(if (darkUi) .09f else .66f), i*r*.15f, center, style = Stroke(1.5.dp.toPx()))
    val unit = r / 10
    for (i in -10..10) {
        val t = unit*i
        drawLine(Color(0x18568880), center + Offset(t,-r), center + Offset(t,r), .7.dp.toPx())
        drawLine(Color(0x18568880), center + Offset(-r,t), center + Offset(r,t), .7.dp.toPx())
    }
}

@Composable
internal fun RouteOverview(
    route: RouteSnapshot, active: Boolean = false, saved: Boolean = false, signature: WorkoutSignature? = null
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    var selected by remember { mutableStateOf<LocationGap?>(null) }
    if (route.points.isEmpty() && route.gaps.isEmpty() && !active) return

    DetailCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(appText(R.string.route), Modifier.weight(1f), fontSize = 17.sp, fontWeight = FontWeight.Bold)
            if (route.points.isNotEmpty()) TextButton({ expanded = true }, contentPadding = PaddingValues(0.dp)) {
                Text(appText(R.string.expand), color = Sky)
            }
        }
        if (route.points.isEmpty()) {
            Text(appText(R.string.no_route_available), color = Muted)
        } else {
            BasemapPanel(180, route = route, allowOnline = !active && !expanded, onGap = { selected = it }) {
                RouteCanvas(route, 180) { selected = it }
            }
            RouteLegend(route)
        }
        if (signature != null) GpsTimeline(signature, route.gaps) { selected = it }
        else if (!saved) GapActions(route.gaps) { selected = it }
    }
    if (expanded) {
        Dialog(onDismissRequest = { expanded = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(Modifier.fillMaxWidth().padding(14.dp), shape = CardShape) {
                Column(
                    Modifier.verticalScroll(rememberScrollState()).padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SectionLabel(appText(R.string.route)) { TextButton({ expanded = false }) { Text(appText(R.string.close)) } }
                    BasemapPanel(295, route = route, allowOnline = !active, interactive = true, onGap = { selected = it }) {
                        RouteCanvas(route, 295) { selected = it }
                    }
                    RouteLegend(route)
                    GapActions(route.gaps) { selected = it }
                }
            }
        }
    }
    selected?.let { gap ->
        val current = route.gaps.firstOrNull { it.startMs == gap.startMs } ?: gap
        val elapsed = current.endMs?.minus(current.startMs)
        val label = when {
            elapsed == null -> appText(R.string.waiting_for_gps)
            elapsed < 1000 -> appText(R.string.gap_under_1_second)
            else -> appText(R.string.gap, duration(elapsed))
        }
        DetailDialog(appText(R.string.gps_gap), appText(R.string.ok), { selected = null }, { selected = null }, showCancel = false) {
            current.endMs?.let { end ->
                Digits(duration(current.startMs) + " – " + duration(end), 19)
            }
            Text(appText(R.string.gap_duration_note, label),
                color = Muted, fontSize = 14.sp)
        }
    }
}

@Composable
private fun GapActions(gaps: List<LocationGap>, select: (LocationGap) -> Unit) {
    gaps.forEachIndexed { index, gap ->
        TextButton({ select(gap) }) {
            Text(appText(R.string.gps_gap_alt, index + 1) + if (gap.endMs == null) appText(R.string.waiting) else "")
        }
    }
}

@Composable
private fun RouteLegend(route: RouteSnapshot) {
    Text(
        if (route.points.size == 1) appText(R.string.only_gps_point) else appText(R.string.green_marks_the_start_red_the),
        fontSize = 12.sp, color = Muted
    )
}

@Composable
fun RouteCanvas(
    route: RouteSnapshot, height: Int, live: Boolean = false,
    hasCurrentPosition: Boolean = false, onGap: (LocationGap) -> Unit
) {
    val select by rememberUpdatedState(onGap)
    Canvas(
        Modifier.fillMaxWidth().height(height.dp).clip(CardShape).background(MapCanvas)
            .semantics { contentDescription = (if (live) appText(R.string.live_route) else appText(R.string.route)) +
                appText(R.string.route_summary, route.points.size, route.gaps.size) }
            .pointerInput(route, live) {
                detectTapGestures { position ->
                    val projected = project(route.points, size.width.toFloat(), size.height.toFloat(), 21.dp.toPx(), live)
                    route.gaps.mapNotNull { gap ->
                        gapPointIndex(route.points, gap)?.let { gap to (projected[it] - position).getDistance() }
                    }.filter { it.second < 26.dp.toPx() }.minByOrNull { it.second }
                        ?.let { select(it.first) }
                }
            }
    ) {
        if (live) offlineField() else grid()
        val projected = project(route.points, size.width, size.height, 21.dp.toPx(), live)
        if (projected.isEmpty()) return@Canvas
        for (index in 1 until projected.size) {
            if (route.points[index - 1].segment == route.points[index].segment) {
                drawLine(if (live) Coral else Aqua, projected[index - 1], projected[index], 4.dp.toPx(), StrokeCap.Round)
            }
        }
        drawCircle(Color.White, 8.dp.toPx(), projected.first())
        drawCircle(Green, 5.dp.toPx(), projected.first())
        // Reserve the red endpoint for a finished route. A live pin follows the
        // same availability rule as the online map, even with a single fix.
        val showEndMarker = if (live) hasCurrentPosition else projected.size > 1
        if (showEndMarker) {
            drawCircle(Color.White, 8.dp.toPx(), projected.last())
            drawCircle(if (live) Sky else DeepCoral, 5.dp.toPx(), projected.last())
        }
        for (gap in route.gaps) {
            gapPointIndex(route.points, gap)?.let { index ->
                val marker = projected[index] + Offset(0f, -12.dp.toPx())
                drawCircle(Color.White, 7.dp.toPx(), marker)
                drawCircle(Color(0xffac5c00), 5.dp.toPx(), marker)
            }
        }
    }
}

internal fun gapPointIndex(points: List<TrackPoint>, gap: LocationGap): Int? =
    if (points.isEmpty()) null else points.indexOfLast { it.offsetMs <= gap.startMs }.coerceAtLeast(0)

private fun DrawScope.grid() {
    val step = 23.dp.toPx()
    var x = (size.width % step) / 2f
    var y = (size.height % step) / 2f
    while (x < size.width) {
        drawLine(MapGrid, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
        x += step
    }
    while (y < size.height) {
        drawLine(MapGrid, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
        y += step
    }
}

private fun project(points: List<TrackPoint>, width: Float, height: Float, pad: Float, live: Boolean): List<Offset> {
    val first = points.firstOrNull() ?: return emptyList()
    val longitudeFactor = cos(first.lat * PI / 180).coerceAtLeast(0.001)
    val relative = points.map {
        val lon = (it.lon - first.lon + 540) % 360 - 180
        lon * longitudeFactor to first.lat - it.lat
    }
    val left = relative.minOf { it.first }
    val right = relative.maxOf { it.first }
    val top = relative.minOf { it.second }
    val bottom = relative.maxOf { it.second }
    // Keep the route inside the space between the live status pills and the raised panel.
    val above = if (live) minOf(3.6f * pad, height * .45f) else pad
    val below = if (live) minOf(2.35f * pad, height * .35f) else pad
    val scale = minOf(
        (width - pad * 2).coerceAtLeast(0f) / (right - left).coerceAtLeast(1e-8),
        (height - above - below).coerceAtLeast(0f) / (bottom - top).coerceAtLeast(1e-8)
    )
    return relative.map { (x, y) ->
        Offset((width / 2 + (x - (left + right) / 2) * scale).toFloat(),
            ((height + above - below) / 2 + (y - (top + bottom) / 2) * scale).toFloat())
    }
}
