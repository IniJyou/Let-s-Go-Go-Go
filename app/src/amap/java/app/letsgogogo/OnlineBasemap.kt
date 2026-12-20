package app.letsgogogo

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.view.MotionEvent
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.amap.api.maps.AMap
import com.amap.api.maps.CameraUpdateFactory
import com.amap.api.maps.CoordinateConverter
import com.amap.api.maps.MapsInitializer
import com.amap.api.maps.TextureMapView
import com.amap.api.maps.model.BitmapDescriptorFactory
import com.amap.api.maps.model.LatLng
import com.amap.api.maps.model.LatLngBounds
import com.amap.api.maps.model.Marker
import com.amap.api.maps.model.MarkerOptions
import com.amap.api.maps.model.Polyline
import com.amap.api.maps.model.PolylineOptions
import com.amap.apis.utils.core.api.AMapUtilCoreApi
import kotlinx.coroutines.delay

private const val MAP_LOAD_TIMEOUT_MS = 9_000L
private const val MAX_LINE_POINTS = 96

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
    val context = LocalContext.current
    val report by rememberUpdatedState(onState)
    if (Build.SUPPORTED_ABIS.none { it == "arm64-v8a" || it == "armeabi-v7a" }) {
        LaunchedEffect(Unit) { report(BasemapState.UNAVAILABLE) }
        return
    }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var network by remember(context) { mutableStateOf(context.hasMapNetwork()) }
    LaunchedEffect(context, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                network = context.hasMapNetwork()
                delay(1500)
            }
        }
    }
    if (!network) {
        LaunchedEffect(Unit) { report(BasemapState.UNAVAILABLE) }
        return
    }

    val listener by rememberUpdatedState(onGap)
    var session by remember { mutableStateOf<AmapViewSession?>(null) }
    var timedOut by remember { mutableStateOf(false) }

    DisposableEffect(context, lifecycle, interactive) {
        val created = AmapViewSession.create(context, interactive)
        if (created == null) {
            report(BasemapState.UNAVAILABLE)
            onDispose {}
        } else {
            session = created
            report(BasemapState.LOADING)
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_RESUME -> created.resume()
                    Lifecycle.Event.ON_PAUSE -> created.pause()
                    else -> Unit
                }
            }
            lifecycle.addObserver(observer)
            onDispose {
                lifecycle.removeObserver(observer)
                created.close()
            }
        }
    }

    val active = session ?: return
    if (timedOut) return
    var loaded by remember(active) { mutableStateOf(false) }
    val night = darkUi
    DisposableEffect(active) {
        active.map.setOnMapLoadedListener {
            active.view.post { if (!active.closed) loaded = true }
        }
        active.map.setOnMarkerClickListener { marker ->
            active.gaps[marker.id]?.let { listener(it) } != null
        }
        if (interactive && (live || route == null)) {
            active.map.setOnMapTouchListener { event ->
                if (event.actionMasked == MotionEvent.ACTION_MOVE ||
                    event.actionMasked == MotionEvent.ACTION_POINTER_DOWN) active.stopFollowing()
            }
        }
        onDispose {}
    }
    LaunchedEffect(active, loaded) {
        if (loaded) {
            report(BasemapState.READY)
        } else {
            delay(MAP_LOAD_TIMEOUT_MS)
            timedOut = true
            active.close()
            report(BasemapState.UNAVAILABLE)
        }
    }
    AndroidView(
        factory = { active.view },
        modifier = modifier,
        update = { view ->
            if (loaded && !active.closed) {
                try {
                    active.draw(position, route, centerRequest, night, live, hasCurrentPosition)
                } catch (_: RuntimeException) {
                    view.post {
                        if (!active.closed) {
                            timedOut = true
                            active.close()
                            report(BasemapState.UNAVAILABLE)
                        }
                    }
                }
            }
        }
    )
}

internal fun revokeMapConsent(context: Context) {
    if (Build.SUPPORTED_ABIS.any { it == "arm64-v8a" || it == "armeabi-v7a" }) {
        runCatching { MapsInitializer.updatePrivacyAgree(context.applicationContext, false) }
    }
}

private fun Context.hasMapNetwork(): Boolean {
    val connections = getSystemService(ConnectivityManager::class.java)
    return connections.getNetworkCapabilities(connections.activeNetwork)
        ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
}

private class AmapViewSession(val view: TextureMapView, val map: AMap) {
    var closed = false
        private set
    private var resumed = false
    val gaps = mutableMapOf<String, LocationGap>()
    private var drawnRoute: RouteSnapshot? = null
    private var positionMarker: Marker? = null
    private var lastPosition: LatLng? = null
    private var lastCenterRequest = 0
    private var followPosition = true
    private var cameraStarted = false
    private var lastTarget: LatLng? = null
    private var nightMode: Boolean? = null
    private var endMarker: Marker? = null
    private val coordinates = mutableListOf<LatLng>()
    private val section = mutableListOf<LatLng>()
    private var line: Polyline? = null
    private val converter = CoordinateConverter(view.context).from(CoordinateConverter.CoordType.GPS)

    fun stopFollowing() {
        if (followPosition && !closed) {
            followPosition = false
            map.stopAnimation()
        }
    }

    // Panning and pinching always win. Only the explicit locate button resumes tracking.
    private fun follow(point: LatLng, recenter: Boolean) {
        if (recenter) followPosition = true
        if (!followPosition || (!recenter && point == lastTarget)) return
        lastTarget = point
        if (!cameraStarted || recenter) {
            cameraStarted = true
            map.moveCamera(CameraUpdateFactory.newLatLngZoom(point, 17f))
            return
        }
        // Let the marker move within the map instead of shifting the tiles with every GPS fix.
        val pixel = map.projection.toScreenLocation(point) ?: return
        val x = pixel.x.toFloat() / view.width.coerceAtLeast(1)
        val y = pixel.y.toFloat() / view.height.coerceAtLeast(1)
        if (x !in 0.22f..0.78f || y !in 0.32f..0.78f) {
            map.animateCamera(CameraUpdateFactory.changeLatLng(point), 350, null)
        }
    }

    fun draw(
        position: GpsFix?, route: RouteSnapshot?, centerRequest: Int, night: Boolean,
        live: Boolean, hasCurrentPosition: Boolean
    ) {
        if (nightMode != night) {
            map.mapType = if (night) AMap.MAP_TYPE_NIGHT else AMap.MAP_TYPE_NORMAL
            // Show an overview until a real GPS fix arrives. Never invent a user position.
            if (nightMode == null && position == null && route?.points.isNullOrEmpty()) {
                map.moveCamera(CameraUpdateFactory.zoomTo(3f))
            }
            nightMode = night
        }
        val recenter = centerRequest != lastCenterRequest
        lastCenterRequest = centerRequest
        if (route != null) {
            if (route !== drawnRoute) drawTrack(route, live)
            if (live) drawLivePosition(hasCurrentPosition, recenter)
            return
        }
        if (position == null) {
            positionMarker?.remove()
            positionMarker = null
            lastPosition = null
            return
        }
        val point = convert(position.lat, position.lon)
        if (point != lastPosition || recenter) {
            val marker = positionMarker
            if (marker == null) positionMarker = pin(point, appText(R.string.current_location), BitmapDescriptorFactory.HUE_AZURE)
            else marker.position = point
            follow(point, recenter)
            lastPosition = point
        }
    }

    // A pause or signal loss changes the live pin without changing the track.
    // Update it independently from the append-only drawing path.
    private fun drawLivePosition(hasCurrentPosition: Boolean, recenter: Boolean) {
        val point = coordinates.lastOrNull() ?: return
        if (!hasCurrentPosition) {
            if (positionMarker != null) {
                positionMarker?.remove()
                positionMarker = null
                lastTarget = null
                map.stopAnimation()
            }
            // Reopening a paused workout should still frame the recorded route.
            if (!cameraStarted && followPosition) {
                fit(coordinates)
                cameraStarted = true
            }
            return
        }
        val marker = positionMarker
        if (marker == null) {
            positionMarker = pin(point, appText(R.string.current_location), BitmapDescriptorFactory.HUE_AZURE)
        } else if (marker.position != point) marker.position = point
        follow(point, recenter)
    }

    // Room emits an ordered, append-only track during a workout. Convert each new fix once
    // and leave completed segments on the map when the current line grows.
    private fun drawTrack(route: RouteSnapshot, live: Boolean) {
        val previous = drawnRoute
        val points = route.points
        val reset = previous != null && previous.points.isNotEmpty() &&
            (points.getOrNull(previous.points.lastIndex) != previous.points.last() ||
                points.firstOrNull() != previous.points.first())
        if (reset) {
            map.clear()
            coordinates.clear()
            gaps.clear()
            gapMarkers.clear()
            section.clear()
            line = null
            endMarker = null
            positionMarker = null
            lastTarget = null
        }
        val firstNew = coordinates.size
        for (i in firstNew until points.size) {
            val sample = points[i]
            if (i > 0 && sample.segment != points[i - 1].segment) {
                line = null
                section.clear()
            }
            val prior = points.getOrNull(i - 1)
            val point = if (prior != null && sample.lat == prior.lat && sample.lon == prior.lon)
                coordinates.last() else convert(sample.lat, sample.lon)
            coordinates.add(point)
            if (point == section.lastOrNull() && firstNew == points.lastIndex) continue
            if (point != section.lastOrNull()) section.add(point)
            val full = section.size >= MAX_LINE_POINTS
            if (section.size >= 2 && (full || i == points.lastIndex || sample.segment != points[i + 1].segment)) {
                val current = line
                if (current == null) {
                    line = map.addPolyline(PolylineOptions().addAll(section.toList())
                        .width(4f * view.resources.displayMetrics.density).color((if (live) Coral else Aqua).toArgb()))
                } else current.points = section.toList()
                if (full) {
                    // Keep a shared endpoint, never a link across a GPS gap or pause.
                    line = null
                    section.clear()
                    section.add(point)
                }
            }
        }
        if (coordinates.size > firstNew) {
            if (firstNew == 0) pin(coordinates.first(), appText(R.string.start), BitmapDescriptorFactory.HUE_GREEN)
            if (!live && coordinates.size > 1 && coordinates.last() != coordinates.first()) {
                val end = endMarker
                if (end == null) {
                    endMarker = pin(coordinates.last(), appText(R.string.finish), BitmapDescriptorFactory.HUE_RED)
                } else if (end.position != coordinates.last()) end.position = coordinates.last()
            }
            if (!live) fit(coordinates)
        }
        if (previous?.gaps != route.gaps || firstNew == 0) {
            gapMarkers.forEach { it.remove() }
            gapMarkers.clear()
            gaps.clear()
            route.gaps.forEach { gap ->
                val index = gapPointIndex(points, gap) ?: return@forEach
                val marker = pin(coordinates[index], appText(R.string.gps_gap), BitmapDescriptorFactory.HUE_ORANGE)
                    ?: return@forEach
                gapMarkers.add(marker)
                gaps[marker.id] = gap
            }
        }
        drawnRoute = route
    }

    private val gapMarkers = mutableListOf<Marker>()

    private fun convert(lat: Double, lon: Double): LatLng = converter.coord(LatLng(lat, lon)).convert()

    private fun pin(point: LatLng, label: String, hue: Float): Marker? =
        map.addMarker(MarkerOptions().position(point).title(label).icon(BitmapDescriptorFactory.defaultMarker(hue))
            .zIndex(if (label == appText(R.string.gps_gap)) 2f else 1f))

    private fun fit(coordinates: List<LatLng>) {
        if (coordinates.all { it == coordinates.first() }) {
            map.moveCamera(CameraUpdateFactory.newLatLngZoom(coordinates.first(), 17f))
        } else {
            val bounds = LatLngBounds.builder()
            coordinates.forEach { bounds.include(it) }
            val padding = (view.resources.displayMetrics.density * 28).toInt()
            map.moveCamera(CameraUpdateFactory.newLatLngBounds(bounds.build(), padding))
        }
    }

    fun resume() {
        if (closed || resumed) return
        view.onResume()
        resumed = true
    }

    fun pause() {
        if (!resumed) return
        resumed = false
        view.onPause()
    }

    fun close() {
        if (closed) return
        closed = true
        pause()
        view.onDestroy()
    }

    companion object {
        fun create(context: Context, interactive: Boolean): AmapViewSession? {
            var view: TextureMapView? = null
            try {
                MapsInitializer.updatePrivacyShow(context.applicationContext, true, true)
                MapsInitializer.updatePrivacyAgree(context.applicationContext, true)
                MapsInitializer.setProtocol(MapsInitializer.HTTPS)
                AMapUtilCoreApi.setCollectInfoEnable(false)
                val activeView = TextureMapView(context)
                view = activeView
                activeView.onCreate(null)
                val map = checkNotNull(activeView.map)
                if (interactive) map.setRenderFps(60)
                map.uiSettings.apply {
                    setAllGesturesEnabled(interactive)
                    isRotateGesturesEnabled = false
                    isTiltGesturesEnabled = false
                    isZoomControlsEnabled = false
                    isCompassEnabled = false
                    isScaleControlsEnabled = true
                }
                map.showBuildings(false)
                return AmapViewSession(activeView, map)
            } catch (_: RuntimeException) {
                view?.let { runCatching(it::onDestroy) }
                return null
            } catch (_: LinkageError) {
                view?.let { runCatching(it::onDestroy) }
                return null
            }
        }
    }
}
