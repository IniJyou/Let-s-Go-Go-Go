package app.letsgogogo

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.hardware.Sensor
import android.hardware.SensorManager
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlin.math.cos
import kotlin.math.sin

@Composable
internal fun AppMark(size: Dp) {
    val resources = LocalContext.current.resources
    val bitmap = remember(resources) {
        BitmapFactory.decodeResource(resources, R.drawable.tubiao,
            BitmapFactory.Options().apply { inSampleSize = 8 }).asImageBitmap()
    }
    Box(Modifier.size(size).clip(RoundedCornerShape(25))) {
        Image(bitmap, null, Modifier.fillMaxSize().graphicsLayer { scaleX = 1.62f; scaleY = 1.62f })
    }
}

@Composable
internal fun SettingsButton(open: () -> Unit) {
    val label = appText(R.string.settings)
    IconButton(open, Modifier.semantics { contentDescription = label }) {
        Canvas(Modifier.size(38.dp).background(CardSurface, CircleShape).padding(8.dp)) {
            val u = size.width / 24
            drawCircle(Ink, 8*u, style = Stroke(2.4f*u))
            drawCircle(Ink, 3.1f*u, style = Stroke(1.9f*u))
            repeat(8) { i ->
                val a = i * Math.PI / 4
                val v = Offset(cos(a).toFloat(), sin(a).toFloat())
                drawLine(Ink, center + v*(8.5f*u), center + v*(10.6f*u), 3.8f*u,
                    androidx.compose.ui.graphics.StrokeCap.Round)
            }
        }
    }
}

@Composable
private fun PreferenceGroup(title: String, options: List<String>, selected: Int, pick: (Int) -> Unit) {
    DetailCard {
        Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Row(Modifier.fillMaxWidth().selectableGroup().background(CanvasGray, RoundedCornerShape(15.dp))
            .padding(4.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            options.forEachIndexed { index, name ->
                val active = index == selected
                Box(Modifier.weight(1f).heightIn(min = 42.dp)
                    .background(if (active) CardSurface else Color.Transparent, RoundedCornerShape(12.dp))
                    .pressSelect(active, Role.RadioButton) { pick(index) }.padding(4.dp),
                    contentAlignment = Alignment.Center) {
                    Text(name, fontSize = 14.sp, color = if (active) Sky else Muted,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        textAlign = TextAlign.Center)
                }
            }
        }
    }
}

@Composable
private fun PreferenceRow(title: String, value: String? = null, open: (() -> Unit)? = null) {
    val interaction = if (open != null) Modifier.pressClick(onClick = open) else Modifier
    Row(Modifier.fillMaxWidth().then(interaction).heightIn(min = 58.dp).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, Modifier.weight(1f), fontSize = 16.sp)
        if (value != null) Text(value, color = Muted, fontSize = 15.sp)
        if (open != null) DashboardChevron()
    }
}

@Composable
internal fun SettingsPage(model: WorkoutViewModel) {
    val options = DisplayOptions
    var choosingPattern by rememberSaveable { mutableStateOf(false) }
    Column {
        DetailBar(appText(R.string.settings), model::back)
        DetailBody {
            PreferenceGroup(appText(R.string.appearance), Appearance.entries.map { appText(it.label) },
                options.appearance.ordinal) { options.chooseAppearance(Appearance.entries[it]) }
            PreferenceGroup(appText(R.string.language), listOf("简体中文", "English"),
                if (options.useEnglish) 1 else 0) { options.chooseEnglish(it == 1) }
            Column(Modifier.dashboardCard()) {
                Text(appText(R.string.mood_personalization), Modifier.padding(start = 16.dp, top = 14.dp),
                    fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                PreferenceRow(appText(R.string.mood_pattern), moodPatternName(options.moodPatternColor)) {
                    choosingPattern = true
                }
            }
            Column(Modifier.dashboardCard()) {
                PreferenceRow(appText(R.string.permissions)) { model.show(Screen.Permissions) }
                HorizontalDivider(Modifier.padding(start = 16.dp), color = Hairline)
                PreferenceRow(appText(R.string.app_version), BuildConfig.VERSION_NAME)
                HorizontalDivider(Modifier.padding(start = 16.dp), color = Hairline)
                PreferenceRow(appText(R.string.about_app)) { model.show(Screen.About) }
            }
        }
    }
    if (choosingPattern) MoodPatternSheet { choosingPattern = false }
}

private fun Context.openExternal(intent: Intent) {
    try {
        startActivity(intent)
    } catch (_: android.content.ActivityNotFoundException) {
        Toast.makeText(this, appText(R.string.cannot_open), Toast.LENGTH_SHORT).show()
    }
}

private data class PermissionStatus(val title: Int, val reason: Int, val state: Int)

private fun Context.permissionStatus(): List<PermissionStatus> {
    fun allows(permission: String) = checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
    val steps = getSystemService(SensorManager::class.java)?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
    val notificationAccess = getSystemService(NotificationManager::class.java)?.areNotificationsEnabled() == true
    return listOf(
        PermissionStatus(R.string.precise_location, R.string.gps_reason, when {
            allows(Manifest.permission.ACCESS_FINE_LOCATION) -> R.string.granted
            allows(Manifest.permission.ACCESS_COARSE_LOCATION) -> R.string.approximate
            else -> R.string.blocked
        }),
        PermissionStatus(R.string.motion_permission, R.string.steps_reason, when {
            steps == null -> R.string.unavailable
            Build.VERSION.SDK_INT < 29 || allows(Manifest.permission.ACTIVITY_RECOGNITION) -> R.string.granted
            else -> R.string.blocked
        }),
        PermissionStatus(R.string.notifications, R.string.notify_reason,
            if (notificationAccess) R.string.granted else R.string.blocked)
    )
}

@Composable
internal fun PermissionsPage(back: () -> Unit) {
    val context = LocalContext.current
    var rows by remember(context) { mutableStateOf(context.permissionStatus()) }
    LifecycleResumeEffect(context) {
        rows = context.permissionStatus()
        onPauseOrDispose { }
    }
    Column {
        DetailBar(appText(R.string.permissions), back)
        DetailBody {
            Column(Modifier.dashboardCard()) {
                rows.forEachIndexed { i, row ->
                    if (i > 0) HorizontalDivider(Modifier.padding(start = 16.dp), color = Hairline)
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(appText(row.title), Modifier.weight(1f), fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                            val allowed = row.state == R.string.granted
                            Text(appText(row.state), Modifier.background(if (allowed) GreenTint else CanvasGray, CircleShape)
                                .padding(horizontal = 10.dp, vertical = 4.dp), fontSize = 13.sp,
                                color = if (allowed) Green else Muted)
                        }
                        Text(appText(row.reason), color = Muted, fontSize = 13.sp, lineHeight = 19.sp)
                    }
                }
            }
            Text(appText(R.string.permission_explain), Modifier.padding(horizontal = 6.dp), color = Muted,
                fontSize = 13.sp, lineHeight = 19.sp)
            ActionPill(appText(R.string.manage_permissions), {
                context.openExternal(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    "package:${context.packageName}".toUri()))
            }, Modifier.fillMaxWidth())
        }
    }
}

@Composable
internal fun AboutPage(back: () -> Unit) {
    val context = LocalContext.current
    AboutEgg { mark ->
        Column {
            DetailBar(appText(R.string.about_app), back)
            DetailBody {
                Column(Modifier.fillMaxWidth().padding(vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    mark()
                    Text(appText(R.string.app_name), fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    Text("${appText(R.string.app_version)} ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                        fontSize = 14.sp, color = Muted)
                    Text(appText(R.string.about_intro), color = Muted, textAlign = TextAlign.Center, fontSize = 14.sp)
                }
                DetailCard {
                    Text(appText(R.string.local_data), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text(appText(R.string.storage_note), color = Muted, fontSize = 14.sp, lineHeight = 21.sp)
                }
                Column(Modifier.dashboardCard()) {
                    PreferenceRow(appText(R.string.project_link)) {
                        context.openExternal(Intent(Intent.ACTION_VIEW, "https://github.com/IniJyou/Let-s-Go-Go-Go".toUri()))
                    }
                }
            }
        }
    }
}
