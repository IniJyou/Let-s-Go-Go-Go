package app.letsgogogo

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier

@Suppress("UNUSED_PARAMETER")
@Composable
internal fun OnlineBasemap(
    position: GpsFix?,
    route: RouteSnapshot?,
    interactive: Boolean,
    live: Boolean,
    hasCurrentPosition: Boolean,
    centerRequest: Int,
    modifier: Modifier,
    onState: (BasemapState) -> Unit,
    onGap: (LocationGap) -> Unit
) {
    LaunchedEffect(Unit) { onState(BasemapState.UNAVAILABLE) }
}

@Suppress("UNUSED_PARAMETER")
internal fun revokeMapConsent(context: Context) = Unit
