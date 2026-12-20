package app.letsgogogo

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

data class WorkoutGoal(val meters: Int? = null, val seconds: Int? = null) {
    init {
        require(meters == null || (meters > 0 && seconds == null))
        require(seconds == null || seconds > 0)
    }

    val label get() = when {
        meters != null -> appText(R.string.goal_km, (meters / 1000.0).toBigDecimal().stripTrailingZeros().toPlainString())
        seconds != null -> appText(R.string.goal_min, seconds/60)
        else -> appText(R.string.free_alt)
    }

    fun progress(ms: Long, distance: Double): Float? = when {
        seconds != null -> goalFraction(ms.toDouble(), seconds * 1000.0)
        meters != null -> goalFraction(distance, meters.toDouble())
        else -> null
    }
}

val Workout.goal get() = WorkoutGoal(goalMeters, goalSeconds)

@Composable
fun GoalProgress(workout: Workout, route: RouteSnapshot?, elapsed: Long) {
    val goal = workout.goal
    val progress = goal.progress(elapsed, route?.distanceMeters ?: 0.0) ?: return
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(appText(R.string.goal) + goal.label, color = Muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
            Text(if (progress == 1f) appText(R.string.reached) else "${(progress * 100).toInt()}%",
                color = if (progress == 1f) Green else Coral, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
        Box(Modifier.fillMaxWidth().height(6.dp).background(CanvasGray, CircleShape)) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(progress).background(if (progress == 1f) Color(0xff34c759) else Coral, CircleShape))
        }
    }
}

@Composable
fun Goals(goal: WorkoutGoal, distance: Boolean, select: (WorkoutGoal) -> Unit) {
    var custom by rememberSaveable { mutableStateOf(false) }
    val choices = if (distance) listOf(WorkoutGoal(), WorkoutGoal(3000), WorkoutGoal(5000), WorkoutGoal(seconds = 1200))
        else listOf(WorkoutGoal(), WorkoutGoal(seconds = 600), WorkoutGoal(seconds = 1200), WorkoutGoal(seconds = 1800))
    val labels = choices.map { if (!distance && it == WorkoutGoal()) appText(R.string.free) else it.label } +
        appText(R.string.custom)
    GoalButtons(labels, choices.indexOf(goal).takeIf { it >= 0 } ?: labels.lastIndex) { index ->
        if (index == labels.lastIndex) custom = true else select(choices[index])
    }
    if (custom) {
        var km by rememberSaveable { mutableStateOf(distance && goal.meters != null) }
        var value by rememberSaveable { mutableStateOf(
            goal.meters?.let { (it / 1000.0).toString() } ?: goal.seconds?.let { (it / 60).toString() }.orEmpty()
        ) }
        val byDistance = km && distance
        val result = if (byDistance) {
            value.toDoubleOrNull()?.takeIf { it >= 0.001 }?.let { WorkoutGoal(meters = (it * 1000).roundToInt()) }
        } else value.toIntOrNull()?.takeIf { it > 0 }?.let { WorkoutGoal(seconds = it * 60) }
        DetailDialog(appText(R.string.custom_goal), appText(R.string.ok_alt), { custom = false },
            { result?.let(select); custom = false }, enabled = result != null) {
            if (distance) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Choice(appText(R.string.duration), !km, Modifier.weight(1f)) { if (km) { km = false; value = "" } }
                Choice(appText(R.string.distance), km, Modifier.weight(1f)) { if (!km) { km = true; value = "" } }
            }
            FormField(if (byDistance) appText(R.string.distance) else appText(R.string.duration), value, { raw ->
                val next = raw.replace(',', '.')
                if (next.matches(Regex(if (byDistance) "[0-9]{0,4}([.][0-9]{0,3})?" else "[0-9]{0,5}"))) value = next
            }, unit = if (byDistance) appText(R.string.km) else appText(R.string.min),
                type = if (byDistance) KeyboardType.Decimal else KeyboardType.Number,
                invalid = value.isNotBlank() && result == null)
            Text(appText(R.string.you_ll_be_notified_at_your), fontSize = 13.sp, color = Muted)
        }
    }
}

@Composable
private fun GoalButtons(labels: List<String>, selectedIndex: Int, pick: (Int) -> Unit) {
    val style = LocalTextStyle.current.copy(fontSize = 11.5.sp, lineHeight = 15.sp, letterSpacing = 0.sp)
    val measurer = rememberTextMeasurer()
    val gap = 4.dp
    val gapPx = with(LocalDensity.current) { gap.roundToPx() }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Reserve enough space for selected labels too, so tapping a pill never shifts the row.
        val selectedStyle = style.copy(fontWeight = FontWeight.SemiBold)
        val widths = labels.map { measurer.measure(it, selectedStyle, softWrap = false).size.width + gapPx }
        val available = constraints.maxWidth - gapPx * labels.lastIndex
        val preferred = labels.indices.map { if (it == 0) 1.2f else 1f }
        val unit = available / preferred.sum()
        val usePreferred = widths.indices.all { widths[it] <= unit * preferred[it] }
        val columns = if (widths.sum() <= available) labels.size else 3
        Column {
            labels.indices.chunked(columns).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap),
                    verticalAlignment = Alignment.CenterVertically) {
                    row.forEach { index ->
                        val selected = index == selectedIndex
                        val weight = when {
                            usePreferred -> preferred[index]
                            columns == labels.size -> widths[index].toFloat()
                            else -> 1f
                        }
                        Box(Modifier.weight(weight).heightIn(min = 40.dp)
                            .pressSelect(selected, role = Role.RadioButton) { pick(index) },
                            contentAlignment = Alignment.Center) {
                            Text(labels[index], Modifier.fillMaxWidth().background(if (selected) Ink else PillFill, CircleShape)
                                .padding(vertical = 6.dp), textAlign = TextAlign.Center, style = style,
                                color = if (selected) CardSurface else DashboardSecondary,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium)
                        }
                    }
                }
            }
        }
    }
}
