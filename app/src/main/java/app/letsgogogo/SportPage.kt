package app.letsgogogo

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

val Sport.displayName get() = if (this == Sport.WALK) appText(R.string.outdoor_walk) else title
val SportRed = Brush.linearGradient(listOf(Color(0xffff6123), Color(0xffff352e)))
val SportGreen = Color(0xff2ac45d)
val SportCard = DashboardCard

internal fun activityMinutes(ms: Long) = if (ms in 1..59_999L) "<1" else (ms / 60_000).toString()

// Leave room for the unit and the last metre on compact dashboard cards.
@Composable
internal fun WorkoutNumber(value: String, unit: String = "", size: Int = 23) {
    BoxWithConstraints { FittedWorkoutNumber(maxWidth, value, unit, size) }
}

@Composable
internal fun FittedWorkoutNumber(width: Dp, value: String, unit: String, size: Int) {
    val room = width.value / LocalDensity.current.fontScale
    val unitWidth = if (unit.isBlank()) 0 else if (size > 25) 31 else 26
    val glyphs = value.length.coerceAtLeast(1) * .58f
    val fitted = ((room - unitWidth) / glyphs).toInt()
    if (unit.isNotEmpty() && fitted < 11) {
        Column {
            DashboardNumber(value, size = (room / glyphs).toInt().coerceIn(9, size))
            Text(unit, color = DashboardSecondary, fontSize = 11.sp, lineHeight = 14.sp)
        }
    } else DashboardNumber(value, unit, fitted.coerceIn(10, size))
}

@Composable
fun SportPage(
    scroll: ScrollState, week: List<Workout>, meters: Double, draft: Workout?, plan: Screen.Prepare?,
    model: WorkoutViewModel, history: () -> Unit
) {
    val sport = draft?.sport ?: plan?.sport ?: model.selectedSport
    val gps = if (sport.outdoor && draft == null) rememberGpsPreview() else null
    val distance = gps?.canTrack == true
    val goal = model.goalFor(sport).let { if (!distance && it.meters != null) WorkoutGoal() else it }
    LaunchedEffect(plan?.planId, draft?.id) {
        if (plan != null || draft != null) scroll.scrollTo(0)
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val compact = maxHeight < 700.dp
        val gap = if (compact) 9.dp else 14.dp
        val stage = (maxHeight - (if (compact) 444.dp else 508.dp)).coerceIn(150.dp, 286.dp)
        DashboardColumn(scroll, gap = gap) {
            DashboardTitle(appText(R.string.workout), status = gps?.status,
                tint = if (gps?.current != null) Green else if (darkUi) Color(0xffffbc64) else Color(0xffad6500))
            if (draft != null) {
                Surface({ model.showWorkout(draft) }, shape = DashboardCard, color = CardSurface, border = BorderStroke(.5.dp, Hairline)) {
                    Row(Modifier.fillMaxWidth().padding(17.dp), verticalAlignment = Alignment.CenterVertically) {
                        Badge(sport.symbol(), Coral, CoralTint)
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(sport.displayName, fontWeight = FontWeight.Bold)
                            Text(status(draft.phase), color = Muted, fontSize = 13.sp)
                        }
                        Text(if (draft.phase == Phase.PAUSED || draft.phase == Phase.RUNNING)
                            appText(R.string.resume_alt) else appText(R.string.summary_alt), color = DeepCoral, fontSize = 14.sp)
                    }
                }
                WeekStrip(week, meters, history)
                return@DashboardColumn
            }
            if (plan != null) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    BackButton(model::back)
                    Text(appText(R.string.plan_alt) + sport.displayName, fontWeight = FontWeight.SemiBold, color = DeepCoral)
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(if (this@BoxWithConstraints.maxWidth < 360.dp) 4.dp else 8.dp)) {
                    listOf(Sport.RUN, Sport.WALK, Sport.CYCLE, Sport.BADMINTON).forEach { option ->
                        val current = if (option.outdoor) option == sport else !sport.outdoor
                        val fill by animateColorAsState(if (current) Coral else PillFill,
                            tween(180, easing = PageEase), label = "运动项目底色")
                        val textColor by animateColorAsState(if (current) Color.White else Ink,
                            tween(180, easing = PageEase), label = "运动项目文字")
                        Box(Modifier.weight(1f).heightIn(min = 36.dp)
                            .pressSelect(current, role = Role.Tab) {
                                if (!current) model.selectSport(option)
                            }.background(fill, CircleShape), contentAlignment = Alignment.Center) {
                            Text(if (option.outdoor) option.displayName else appText(R.string.indoor), fontSize = 13.5.sp, letterSpacing = 0.sp,
                                fontWeight = if (current) FontWeight.Bold else FontWeight.Medium,
                                color = textColor)
                        }
                    }
                }
            }
            WeekStrip(week, meters, history)
            if (gps != null) {
                GpsStage(gps, stage.value.roundToInt())
            } else {
                IndoorStage(sport, stage, this@BoxWithConstraints.maxWidth - DashboardInset * 2,
                    plan != null, model::selectSport)
            }
            Column(Modifier.fillMaxWidth().dashboardCard()
                .padding(horizontal = 10.dp, vertical = if (compact) 8.dp else 13.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 9.dp)) {
                Goals(goal, distance) { model.setGoal(sport, it) }
                val label = when {
                    gps == null || gps.current != null -> appText(R.string.start_prefix) + sport.displayName
                    !distance -> appText(R.string.timer_only)
                    else -> appText(R.string.start_timer)
                }
                val goalName = if (!distance && goal == WorkoutGoal()) appText(R.string.free) else goal.label
                val diameter = if (compact) 68.dp else 78.dp
                Column(Modifier.pressClick(.90f, label) { model.start(sport, distance, goal) }.drawBehind {
                    val glow = Offset(center.x, diameter.toPx() / 2 + 7.dp.toPx())
                    val radius = diameter.toPx() * .78f
                    drawCircle(Brush.radialGradient(listOf(Coral.copy(.38f), Coral.copy(.18f),
                        Coral.copy(0f)), glow, radius), radius, glow)
                }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(diameter).background(ActivityGradient, CircleShape), contentAlignment = Alignment.Center) {
                        Text("GO", color = Color.White, fontWeight = FontWeight.Black, fontSize = 26.sp)
                    }
                    Text("$label · $goalName", Modifier.padding(top = 9.dp, start = 12.dp, end = 12.dp),
                        color = DashboardSecondary, fontSize = 12.sp, lineHeight = 17.sp, letterSpacing = 0.sp)
                }
            }
        }
    }
}

@Composable
private fun WeekStrip(week: List<Workout>, meters: Double, history: () -> Unit) {
    Row(Modifier.fillMaxWidth().pressClick(label = appText(R.string.this_week_s_log), onClick = history).dashboardCard()
        .padding(vertical = 13.dp, horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        val ms = week.sumOf { it.activeMs }
        val stats = listOf(
            distanceKm(meters) to appText(R.string.weekly_km),
            week.size.toString() to appText(R.string.workouts_alt),
            activityMinutes(ms) to appText(R.string.total_min)
        )
        stats.forEachIndexed { index, (value, name) ->
            if (index > 0) Box(Modifier.size(.5.dp, 38.dp).background(Hairline))
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    WorkoutNumber(value, size = 20)
                Text(name, fontSize = 11.sp, lineHeight = 17.sp, color = DashboardSecondary, letterSpacing = 0.sp)
            }
        }
    }
}

@Composable
fun CountdownPage(sport: Sport, number: Int, cancel: () -> Unit) {
    Box(Modifier.fillMaxSize().background(CardSurface), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            key(number) {
                val pop = remember { Animatable(.5f) }
                LaunchedEffect(Unit) {
                    pop.animateTo(1f, keyframes {
                        durationMillis = 900
                        0.5f at 0 using SettleEase
                        1.06f at 270 using PageEase
                        1f at 720
                    })
                }
                Text(number.toString(), Modifier.graphicsLayer {
                    scaleX = pop.value
                    scaleY = scaleX
                    alpha = (pop.value * 2 - 1).coerceIn(.15f, 1f)
                }
                    .semantics { liveRegion = LiveRegionMode.Polite }, fontWeight = FontWeight.Black,
                    fontSize = 142.sp, lineHeight = 158.sp, color = Coral)
            }
            Text(appText(R.string.get_ready) + sport.displayName, color = Muted, fontSize = 18.sp)
        }
        TextButton(cancel, Modifier.align(Alignment.BottomCenter).padding(bottom = 32.dp)) {
            Text(appText(R.string.cancel_countdown), color = Ink, fontSize = 16.sp)
        }
    }
}
