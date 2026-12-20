package app.letsgogogo

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun DetailPage(
    workout: Workout, route: RouteSnapshot?, back: () -> Unit, save: () -> Unit, remove: () -> Unit,
    showHistory: () -> Unit, showPlan: () -> Unit, fromRecords: Boolean
) {
    val saved = workout.phase == Phase.SAVED
    // This detail page remains mounted across FINISHED → SAVED. Opening history
    // or recreating an already saved page must never replay the reveal.
    val newlySaved = remember(workout.id) { !saved }
    var confirm by rememberSaveable { mutableStateOf(false) }
    if (workout.phase == Phase.FINISHED) {
        FinishSummary(workout, route, save, remove)
        return
    }
    val signature = if (!saved || (workout.trackingKey != null && route == null)) null
    else if (route == null) remember(workout) { workoutSignature(workout.activeMs, workout.pausedMs) }
    else key(workout.id) {
        produceState<WorkoutSignature?>(null, route) {
            value = withContext(Dispatchers.Default) {
                workoutSignature(workout.activeMs, workout.pausedMs, route.points.asSequence().map {
                    SignatureLink(it.workoutId, it.offsetMs, it.linkMs, it.linkMeters)
                })
            }
        }.value
    }
    Column {
        DetailBar(appText(R.string.workout_details), back)
        DetailBody {
            DetailCard {
                ResultNumbers(workout, route, status(workout.phase), signature, newlySaved)
                if (workout.phase == Phase.INTERRUPTED) {
                    Text(appText(R.string.restored_the_last_saved_duration), color = Muted, fontSize = 14.sp)
                }
                if (saved && workout.planItemId != null) {
                    Text(appText(R.string.plan_complete), color = Green, fontWeight = FontWeight.SemiBold)
                }
                if (!saved && workout.activeMs < 1000) {
                    Text(appText(R.string.under_1_second), color = DeepCoral)
                }
            }
            if (workout.trackingKey != null && route == null) {
                // Do not put the delete action in the space the map will soon occupy.
                DetailCard {
                    Text(appText(R.string.route), fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.fillMaxWidth().height(180.dp).background(InputSurface, CardShape))
                }
                return@DetailBody
            }
            if (route != null && (!saved || route.hasContinuousTrack)) {
                RouteOverview(route, saved = saved, signature = signature)
            }
            if (saved) {
                ActionPill(if (fromRecords) appText(R.string.back_to_workouts) else appText(R.string.this_week_s_log), showHistory, Modifier.fillMaxWidth())
                if (workout.planItemId != null) TextButton(showPlan, Modifier.fillMaxWidth()) {
                    Text(appText(R.string.back_to_plans), color = Sky, fontSize = 16.sp)
                }
            } else {
                ActionPill(appText(R.string.save_workout_alt), save, Modifier.fillMaxWidth(), enabled = workout.activeMs >= 1000)
            }
            TextButton({ confirm = true }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(if (saved) appText(R.string.delete_workout) else appText(R.string.discard_alt), color = DeepCoral, fontSize = 16.sp)
            }
        }
    }
    if (confirm) {
        Confirm(
            title = if (saved) appText(R.string.delete_workout_alt) else appText(R.string.discard_workout),
            text = when {
                saved && workout.planItemId != null -> appText(R.string.the_linked_plan_will_be_marked)
                saved -> appText(R.string.this_will_remove_the_workout_from)
                else -> appText(R.string.this_will_remove_the_draft)
            },
            action = if (saved) appText(R.string.delete) else appText(R.string.discard),
            cancel = { confirm = false }
        ) {
            confirm = false
            remove()
        }
    }
}

@Composable
fun Confirm(title: String, text: String, action: String, cancel: () -> Unit, confirm: () -> Unit) {
    DetailDialog(title, action, cancel, confirm, destructive = true) {
        Text(text, fontSize = 14.sp, lineHeight = 20.sp, color = Muted,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}
