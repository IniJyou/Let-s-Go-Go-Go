package app.letsgogogo

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.*
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.core.net.toUri

data class StepSensor(val label: String?, val enable: (() -> Unit)?)

@Composable
fun rememberStepSensor(model: WorkoutViewModel): StepSensor {
    val context = LocalContext.current
    val manager = remember(context) { context.getSystemService(Context.SENSOR_SERVICE) as SensorManager }
    val sensor = remember(manager) { manager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) }
    if (sensor == null) return StepSensor(appText(R.string.no_step_sensor), null)
    fun permitted() = Build.VERSION.SDK_INT < 29 ||
        context.checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED
    var allowed by remember { mutableStateOf(permitted()) }
    var failed by remember { mutableStateOf(false) }
    var denied by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        allowed = it
        denied = !it
    }
    LifecycleResumeEffect(manager, allowed) {
        allowed = permitted()
        val boot = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1)
        val listener = object : SensorEventListener {
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            override fun onSensorChanged(event: SensorEvent) {
                val count = event.values[0]
                if (count.isFinite() && count >= 0) model.sampleSteps(count.toInt(), boot)
            }
        }
        if (allowed) {
            failed = try {
                !manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
            } catch (_: SecurityException) { true }
        }
        onPauseOrDispose { manager.unregisterListener(listener) }
    }
    return when {
        !allowed -> StepSensor(if (denied) appText(R.string.allow_step_access) else appText(R.string.enable_steps)) {
            if (Build.VERSION.SDK_INT >= 29) {
                if (denied) {
                    context.startActivity(android.content.Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        "package:${context.packageName}".toUri()))
                } else launcher.launch(Manifest.permission.ACTIVITY_RECOGNITION)
            }
        }
        failed -> StepSensor(appText(R.string.steps_unavailable), null)
        else -> StepSensor(null, null)
    }
}
