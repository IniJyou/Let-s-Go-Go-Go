package app.letsgogogo

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.core.content.edit

private const val AMAP_PRIVACY = "https://lbs.amap.com/pages/privacy/"
private const val MAP_PREFERENCES = "map_preferences"
private const val CONSENT = "amap_consent"

enum class BasemapState { LOADING, READY, UNAVAILABLE }

@Suppress("DEPRECATION")
private fun Context.hasMapKey(): Boolean = packageManager
    .getApplicationInfo(packageName, PackageManager.GET_META_DATA)
    .metaData?.getString("com.amap.api.v2.apikey").orEmpty().isNotBlank()

@Composable
fun BasemapPanel(
    height: Int,
    position: GpsFix? = null,
    route: RouteSnapshot? = null,
    allowOnline: Boolean = true,
    interactive: Boolean = false,
    centerRequest: Int = 0,
    embedded: Boolean = false,
    hasCurrentPosition: Boolean = false,
    onGap: (LocationGap) -> Unit = {},
    offline: @Composable () -> Unit
) {
    val context = LocalContext.current
    val configured = remember(context) { context.hasMapKey() }
    if (!configured || !allowOnline) {
        offline()
        return
    }

    val preferences = remember(context) { context.getSharedPreferences(MAP_PREFERENCES, Context.MODE_PRIVATE) }
    var consent by remember { mutableStateOf(preferences.getBoolean(CONSENT, false)) }
    var ask by rememberSaveable { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    var state by remember { mutableStateOf(BasemapState.LOADING) }
    var liveCenter by remember { mutableIntStateOf(0) }

    fun retry() {
        state = BasemapState.LOADING
        attempt++
    }

    Column {
        Box(Modifier.fillMaxWidth().height(height.dp).clip(CardShape)) {
            if (consent) {
                key(attempt) {
                    OnlineBasemap(position, route, interactive, embedded, hasCurrentPosition,
                        if (embedded) liveCenter else centerRequest,
                        Modifier.matchParentSize().then(if (embedded) Modifier.padding(bottom = 30.dp) else Modifier),
                        { state = it }, onGap)
                }
            }
            if (embedded && consent && state != BasemapState.READY) {
                // Keep the fallback's gap targets above the notice and the live drawer.
                Column(Modifier.matchParentSize()) {
                    Box(Modifier.weight(1f)) { offline() }
                    Surface(color = CardSurface) {
                        Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 8.dp, bottom = 30.dp)
                            .heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                            val failed = state == BasemapState.UNAVAILABLE
                            Text(appText(if (failed) R.string.map_unavailable_showing_offline_view else R.string.loading_map),
                                Modifier.weight(1f), color = Muted, fontSize = 12.sp, lineHeight = 16.sp)
                            if (failed) TextButton(::retry) { Text(appText(R.string.retry_map), color = Sky) }
                        }
                    }
                }
            } else if (!consent || state != BasemapState.READY) {
                offline()
            } else if (embedded && hasCurrentPosition && height >= 152 && !route?.points.isNullOrEmpty()) {
                FilledIconButton({ liveCenter++ },
                    Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = 39.dp)
                        .semantics { contentDescription = appText(R.string.recenter) },
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = CardSurface)) {
                    LineIcon(Symbol.PIN, Sky, Modifier.size(23.dp))
                }
            }
        }
        if (embedded) return@Column
        if (consent) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (state == BasemapState.UNAVAILABLE) {
                    TextButton(::retry) { Text(appText(R.string.retry_map)) }
                } else if (state == BasemapState.LOADING) {
                    Text(appText(R.string.loading_map), fontSize = 12.sp, color = Muted)
                }
                Spacer(Modifier.weight(1f))
                TextButton({
                    preferences.edit { putBoolean(CONSENT, false) }
                    consent = false
                    state = BasemapState.LOADING
                    revokeMapConsent(context)
                }) { Text(appText(R.string.use_offline_view)) }
            }
            if (state == BasemapState.UNAVAILABLE) {
                Text(appText(R.string.map_unavailable_showing_offline_view), fontSize = 12.sp, color = Muted)
            }
        } else {
            TextButton({ ask = true }) { Text(appText(R.string.enable_amap)) }
        }
    }

    if (ask) AlertDialog(
        onDismissRequest = { ask = false },
        title = { Text(appText(R.string.use_amap)) },
        text = {
            Column {
                Text(appText(R.string.map_consent))
                TextButton({
                    val intent = Intent(Intent.ACTION_VIEW, AMAP_PRIVACY.toUri())
                    runCatching { context.startActivity(intent) }
                }) { Text(appText(R.string.read_the_amap_privacy_policy)) }
            }
        },
        dismissButton = { TextButton({ ask = false }) { Text(appText(R.string.stay_offline)) } },
        confirmButton = {
            TextButton({
                preferences.edit { putBoolean(CONSENT, true) }
                consent = true
                ask = false
            }) { Text(appText(R.string.agree_and_enable)) }
        }
    )
}
