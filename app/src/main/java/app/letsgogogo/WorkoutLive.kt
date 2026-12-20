package app.letsgogogo

import android.os.SystemClock
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.*
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

private data class Reading(val title: String, val value: String, val unit: String)

private fun readings(workout: Workout, route: RouteSnapshot?, ms: Long): List<Reading> {
    val time = Reading(appText(R.string.time_alt), duration(ms), "")
    if (route == null) return listOf(time)
    val km = route.distanceMeters / 1000
    val cycle = workout.sport == Sport.CYCLE
    val rate = when {
        km <= 0 || route.locatedMs <= 0 -> "—"
        cycle -> String.format(Locale.ROOT, "%.1f", km * 3600000 / route.locatedMs)
        else -> pacePerKm(route.locatedMs, route.distanceMeters)
    }
    return listOf(Reading(appText(R.string.distance_alt), distanceKm(route.distanceMeters), appText(R.string.km)), time,
        if (cycle) Reading(appText(R.string.avg_speed), rate, "km/h") else Reading(appText(R.string.avg_pace), rate, appText(R.string.min_km)))
}

@Composable
fun LivePage(workout: Workout, route: RouteSnapshot?, back: () -> Unit, toggle: () -> Unit, finish: () -> Unit) {
    var now by remember(workout.id) { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(workout.id, workout.phase) {
        while (workout.phase == Phase.RUNNING) {
            now = SystemClock.elapsedRealtime()
            delay(180)
        }
    }
    val ms = workout.activeAt(now)
    val paused = workout.phase == Phase.PAUSED
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val available = maxHeight
        val narrow = maxWidth < 360.dp
        if (route != null) {
            var stop by rememberSaveable(workout.id) { mutableIntStateOf(1) }
            var drag by remember { mutableFloatStateOf(0f) }
            var dragging by remember { mutableStateOf(false) }
            val density = LocalDensity.current
            // Keep the status pills and the separate 48 dp map retry row clear of the drawer.
            val heights = listOf(224.dp, (available*.49f).coerceIn(332.dp, 410.dp), available*.78f)
                .map { it.coerceAtMost((available - 124.dp).coerceAtLeast(190.dp)) }
            val target = (heights[stop] - drag.dp).coerceIn(heights.first(), heights.last())
            val height by animateDpAsState(target, if (dragging) snap() else spring(.93f, 490f), label = "实况面板")
            val mapHeight = (available - height + 30.dp).value.roundToInt().coerceAtLeast(96)
            var gap by remember { mutableStateOf<LocationGap?>(null) }
            val gpsStatus = liveGpsStatus(paused, workout.trackBeginMs, workout.trackWindowMs,
                route.points.lastOrNull()?.offsetMs, route.gaps.lastOrNull { it.endMs == null }?.startMs, now)
            Box(Modifier.fillMaxWidth().height(mapHeight.dp)) {
                BasemapPanel(mapHeight, route = route, interactive = true, embedded = true,
                    hasCurrentPosition = gpsStatus.hasCurrentPosition, onGap = { gap = it }) {
                    RouteCanvas(route, mapHeight, live = true, hasCurrentPosition = gpsStatus.hasCurrentPosition) { gap = it }
                }
            }
            gap?.let { current ->
                val end = route.gaps.find { it.startMs == current.startMs }?.endMs
                DetailDialog(appText(R.string.gps_gap), appText(R.string.ok), { gap = null }, { gap = null }, showCancel = false) {
                    Text(if (end == null) appText(R.string.timing_continues_a_new_segment_starts) else appText(R.string.gap_alt, duration(end - current.startMs)),
                        color = Muted, fontSize = 14.sp)
                }
            }
            val gps = when (gpsStatus) {
                LiveGpsStatus.PAUSED -> appText(R.string.tracking_paused)
                LiveGpsStatus.LOST -> appText(R.string.gps_lost_timing)
                LiveGpsStatus.WAITING -> appText(R.string.finding_gps_timing)
                LiveGpsStatus.RECORDING -> appText(R.string.tracking)
            }
            StatusRow(workout, gps, back)
            val stats = readings(workout, route, ms)
            var index by rememberSaveable(workout.id) { mutableIntStateOf(0) }
            val compact = stop == 0 || height < 304.dp
            val swipe = Modifier.pointerInput(workout.id, density) {
                detectVerticalDragGestures(
                    onDragStart = { dragging = true },
                    onDragEnd = {
                        if (abs(drag) >= 24f) stop = (stop + if (drag < 0f) 1 else -1).coerceIn(0,2)
                        drag = 0f
                        dragging = false
                    }, onDragCancel = { drag = 0f; dragging = false }
                ) { change, delta -> change.consume(); drag += delta / density.density }
            }
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(height)
                .background(CardSurface, RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
                .then(swipe).padding(horizontal = if (narrow) 18.dp else 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.fillMaxWidth().height(30.dp)
                    .semantics { contentDescription = listOf(appText(R.string.map_view), appText(R.string.standard), appText(R.string.data_view))[stop] }
                    .clickable(onClickLabel = appText(R.string.change_panel_height)) { stop = (stop+1)%3 },
                    contentAlignment = Alignment.Center) {
                    Box(Modifier.size(40.dp, 5.dp).background(Subtle, CircleShape))
                }
                val value = stats[index]
                Column(Modifier.weight(1f).fillMaxWidth().clickable(onClickLabel = appText(R.string.switch_metric)) {
                    index = (index+1) % stats.size
                }, verticalArrangement = Arrangement.Center) {
                    Text(value.title + "  ⇄", color = Muted, fontSize = 13.sp, lineHeight = 17.sp)
                    LargeReading(value, if (compact) 38 else if (stop == 2 && !narrow) 66 else 53)
                }
                if (!compact) {
                    val full = stop == 2 && height > 425.dp
                    SmallReadings(stats.filterIndexed { i, _ -> i != index }, full)
                    if (full) {
                        SmallReadings(listOf(
                            Reading(appText(R.string.paused_alt_335), duration(workout.pausedAt(now)), ""),
                            Reading(appText(R.string.gps_time), duration(route.locatedMs), "")
                        ), true)
                    }
                    GoalProgress(workout, route, ms)
                }
                Controls(paused, toggle, finish)
            }
        } else {
            Column(Modifier.fillMaxSize().background(CardSurface), horizontalAlignment = Alignment.CenterHorizontally) {
                StatusRow(workout, if (workout.sport.outdoor) appText(R.string.timer_only_alt) else appText(R.string.indoor), back)
                Box(Modifier.fillMaxWidth().weight(1f).padding(22.dp), contentAlignment = Alignment.Center) {
                    val fraction = workout.goal.progress(ms,0.0)
                    Canvas(Modifier.fillMaxSize()) {
                        val radius = size.minDimension*.46f
                        if (radius < 40.dp.toPx()) return@Canvas
                        val rect = Rect(center, radius)
                        drawCircle(Coral.copy(.09f), radius, style = Stroke(11.dp.toPx()))
                        drawArc(SportRed, -90f, 360f*(fraction ?: ((ms % 60000L)/60000f)),
                            false, rect.topLeft, rect.size, style = Stroke(11.dp.toPx(), cap = StrokeCap.Round))
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        if (!workout.sport.outdoor && available > 490.dp) GearArt(workout.sport, Modifier.size(62.dp))
                        Text(appText(R.string.time_alt), fontSize = 14.sp, color = Muted)
                        ElapsedDigits(duration(ms), if (ms >= 3600000) 36 else 48)
                        if (paused) Text(appText(R.string.paused_alt), color = DeepCoral)
                    }
                }
                Column(Modifier.fillMaxWidth().padding(horizontal = 32.dp)) { GoalProgress(workout, null, ms) }
                Controls(paused, toggle, finish)
            }
        }
    }
}

@Composable
private fun StatusRow(workout: Workout, note: String, back: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.clip(CircleShape).background(CardSurface.copy(.94f))
            .clickable(role = Role.Button, onClickLabel = appText(R.string.back_keep_workout_active), onClick = back)
            .padding(horizontal = 9.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
            LineIcon(Symbol.BACK, Ink, Modifier.size(16.dp))
            Box(Modifier.size(7.dp).background(if (workout.phase == Phase.PAUSED) Coral else SportGreen, CircleShape))
            Text("  ${workout.sport.displayName} · ${status(workout.phase)}", fontSize = 12.sp,
                lineHeight = 16.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.weight(1f))
        Text(note, Modifier.background(CardSurface.copy(.94f), CircleShape).padding(horizontal = 10.dp, vertical = 8.dp),
            fontSize = 11.sp, lineHeight = 15.sp, color = Muted, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun LargeReading(data: Reading, size: Int) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val room = maxWidth.value / LocalDensity.current.fontScale
        val reserve = if (data.unit.isBlank()) 0 else 10 + 14 * data.unit.length
        val preferred = if (data.value.length > 6) minOf(size, 44) else size
        val digitSize = ((room - reserve) / (.59f * data.value.length)).toInt().coerceIn(14, preferred)
        Row(verticalAlignment = Alignment.Bottom) {
            if (data.value.contains(':') && data.unit.isBlank()) ElapsedDigits(data.value, digitSize)
            else Digits(data.value, digitSize, Modifier.updatedNumber(data.title))
            if (data.unit.isNotBlank()) Text("  ${data.unit}", Modifier.padding(bottom = 5.dp), fontSize = 14.sp, color = Muted)
        }
    }
}

@Composable
private fun SmallReadings(stats: List<Reading>, large: Boolean = false) {
    HorizontalDivider(color = Subtle)
    Row(Modifier.fillMaxWidth().padding(vertical = if (large) 18.dp else 10.dp)) {
        stats.forEach { stat ->
            Column(Modifier.weight(1f)) {
                Digits(stat.value, if (large && stat.value.length <= 6) 29 else 20)
                Text(stat.title + if (stat.unit.isNotEmpty()) " (${stat.unit})" else "",
                    fontSize = 11.sp, lineHeight = 16.sp, color = Muted)
            }
        }
    }
    HorizontalDivider(color = Subtle)
}

@Composable
private fun Controls(paused: Boolean, toggle: () -> Unit, finish: () -> Unit) {
    var holding by remember { mutableStateOf(false) }
    var hint by remember { mutableStateOf(false) }
    val progress by animateFloatAsState(if (holding) 1f else 0f, if (holding) tween(700, easing = LinearEasing) else snap(),
        label = appText(R.string.hold_progress))
    val end by rememberUpdatedState(finish)
    val view = LocalView.current
    LaunchedEffect(hint) { if (hint) { delay(1200); hint = false } }
    Row(Modifier.padding(top = 10.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(22.dp)) {
        Column(Modifier.width(100.dp).pressClick(.92f, onClick = toggle),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(76.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(64.dp).shadow(8.dp, CircleShape, ambientColor = SportGreen, spotColor = SportGreen)
                    .background(Brush.verticalGradient(listOf(SportGreen,Color(0xff52d978))), CircleShape),
                    contentAlignment = Alignment.Center) {
                    Canvas(Modifier.size(22.dp)) {
                        if (paused) {
                            drawPath(Path().apply { moveTo(3f,0f); lineTo(size.width,center.y); lineTo(3f,size.height); close() }, Color.White)
                        } else for (x in listOf(.31f,.69f)) {
                            drawLine(Color.White, Offset(size.width*x, 3.dp.toPx()), Offset(size.width*x,size.height-3.dp.toPx()),
                                4.dp.toPx(), StrokeCap.Round)
                        }
                    }
                }
            }
            Text(if (paused) appText(R.string.resume_alt_340) else appText(R.string.pause), fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold)
        }
        Column(Modifier.width(100.dp).semantics(mergeDescendants = true) {
            role = Role.Button
            onLongClick(appText(R.string.end_workout)) { end(); true }
        }.pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown().consume()
                holding = true
                try {
                    val released = withTimeoutOrNull(700L) { waitForUpOrCancellation(); true }
                    if (released == null) {
                        view.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                        end()
                    } else hint = true
                } finally { holding = false }
            }
        }, horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(76.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(72.dp)) {
                    drawArc(Coral, -90f, 360f*progress, false, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
                }
                val stopScale by animateFloatAsState(if (holding) .90f else 1f,
                    tween(160, easing = PageEase), label = appText(R.string.hold_to_stop))
                Box(Modifier.size(64.dp).graphicsLayer { scaleX = stopScale; scaleY = stopScale }
                    .shadow(8.dp, CircleShape, ambientColor = Coral, spotColor = Coral)
                    .background(Brush.verticalGradient(listOf(Color(0xffff332b), Color(0xffff7361))), CircleShape),
                    contentAlignment = Alignment.Center) {
                    Box(Modifier.size(16.dp).background(CardSurface, RoundedCornerShape(4.dp)))
                }
            }
            Text(if (hint) appText(R.string.hold_0_7_s) else appText(R.string.hold_to_end), fontSize = 13.sp, lineHeight = 18.sp,
                fontWeight = FontWeight.SemiBold, color = if (hint) Coral else Ink)
        }
    }
}

@Composable
fun FinishSummary(workout: Workout, route: RouteSnapshot?, save: () -> Unit, discard: () -> Unit) {
    var ask by rememberSaveable { mutableStateOf(false) }
    val actual = route?.takeIf { it.hasContinuousTrack }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxSize().blur(14.dp).clearAndSetSemantics {}) {
            if (actual != null) RouteCanvas(actual, 490, live = true) {}
            else if (!workout.sport.outdoor) {
                // Use a soft wash on older devices where Modifier.blur is ignored.
                val tint = if (workout.sport == Sport.BADMINTON) Color(0xffb3eae0) else Color(0xffd5ccf7)
                Box(Modifier.fillMaxWidth().fillMaxHeight(.62f)
                    .background(Brush.radialGradient(listOf(if (darkUi) tint.copy(.10f) else tint, CanvasGray))))
            }
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(.47f)
                .background(CardSurface, SportCard))
        }
        Box(Modifier.fillMaxSize().background(Color.Black.copy(.48f)))
        Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp).verticalScroll(rememberScrollState())
            .fillMaxWidth().background(CardSurface, RoundedCornerShape(28.dp)).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            ResultNumbers(workout, route, appText(R.string.complete))
            if (workout.activeMs < 1000) Text(appText(R.string.record_at_least_1_second_to), color = DeepCoral)
            HorizontalDivider(color = Hairline, thickness = .5.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ActionPill(appText(R.string.discard), { ask = true }, Modifier.weight(1f), primary = false)
                ActionPill(appText(R.string.save_workout), save, Modifier.weight(1.65f), enabled = workout.activeMs >= 1000)
            }
        }
    }
    if (ask) Confirm(appText(R.string.discard_workout), appText(R.string.this_workout_will_be_removed), appText(R.string.discard),
        { ask = false }) { ask = false; discard() }
}

@Composable
internal fun ResultNumbers(
    workout: Workout, route: RouteSnapshot?, badge: String,
    signature: WorkoutSignature? = null, animateSignature: Boolean = false
) {
    val interrupted = workout.phase == Phase.INTERRUPTED
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(badge, Modifier.background(if (interrupted) CoralTint else GreenTint, CircleShape)
            .padding(horizontal = 10.dp, vertical = 4.dp), color = if (interrupted) DeepCoral else Green,
            fontSize = 12.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.weight(1f))
        LineIcon(workout.sport.symbol(), if (signature == null) Coral else workout.sport.signatureInk, Modifier.size(18.dp))
        Text(workout.sport.displayName, Modifier.padding(start = 5.dp), color = Muted, fontSize = 14.sp)
    }
    if (workout.trackingKey != null && route == null) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Spacer(Modifier.size(132.dp, 36.dp).background(InputSurface, CircleShape))
                Text(dateLabel(workout), fontSize = 13.sp, color = Muted)
            }
            if (workout.phase == Phase.SAVED) Spacer(Modifier.size(100.dp, 118.dp))
        }
        return
    }
    val track = route?.takeIf { it.hasContinuousTrack }
    val stats = readings(workout, track, workout.activeMs)
    val lead = stats.first()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            WorkoutNumber(lead.value, lead.unit, 44)
            Text((if (track == null) appText(R.string.time_alt) else appText(R.string.distance_alt_352)) + " · " + dateLabel(workout),
                fontSize = 13.sp, color = Muted, letterSpacing = 0.sp)
        }
        when {
            signature != null -> SignatureButton(workout, signature, track?.distanceMeters, animateSignature)
            workout.phase == Phase.SAVED -> Spacer(Modifier.size(100.dp, 118.dp))
            !workout.sport.outdoor && lead.value.length <= 6 -> GearArt(workout.sport, Modifier.size(70.dp))
        }
    }
    if (track != null) {
        HorizontalDivider(color = Hairline, thickness = .5.dp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            stats.drop(1).forEachIndexed { index, stat ->
                if (index > 0) Box(Modifier.width(1.dp).height(30.dp).background(Hairline))
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    WorkoutNumber(stat.value, size = if (stat.value.length > 7) 17 else 20)
                    Text(stat.title + if (stat.unit.isEmpty()) "" else " · " + stat.unit, color = Muted,
                        fontSize = 12.sp, lineHeight = 17.sp, letterSpacing = 0.sp)
                }
            }
        }
    } else if (workout.sport.outdoor) {
        Text(appText(R.string.signature_time_only), color = Muted, fontSize = 13.sp)
    }
    if (workout.pausedMs > 0) Text(appText(R.string.paused_alt_354) + duration(workout.pausedMs), color = Muted, fontSize = 13.sp)
    GoalProgress(workout, track, workout.activeMs)
}
