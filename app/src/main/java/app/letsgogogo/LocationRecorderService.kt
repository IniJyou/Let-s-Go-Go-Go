package app.letsgogogo

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID

fun Context.hasPreciseLocation(): Boolean =
    ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED

fun Context.gpsEnabled(): Boolean =
    getSystemService(LocationManager::class.java).isProviderEnabled(LocationManager.GPS_PROVIDER)

sealed interface GpsSignal {
    data class Sample(val location: Location) : GpsSignal
    data object Unavailable : GpsSignal
}

@SuppressLint("MissingPermission")
fun Context.gpsSignals(): Flow<GpsSignal> = callbackFlow {
    if (!hasPreciseLocation()) {
        trySend(GpsSignal.Unavailable)
        close()
        return@callbackFlow
    }
    val manager = getSystemService(LocationManager::class.java)
    val listener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            trySend(GpsSignal.Sample(location))
        }
        override fun onProviderDisabled(provider: String) {
            trySend(GpsSignal.Unavailable)
        }
        override fun onProviderEnabled(provider: String) = Unit
        @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
    }
    try {
        manager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, listener, Looper.getMainLooper())
        if (!gpsEnabled()) trySend(GpsSignal.Unavailable)
    } catch (_: SecurityException) {
        trySend(GpsSignal.Unavailable)
        close()
    } catch (_: IllegalArgumentException) {
        trySend(GpsSignal.Unavailable)
        close()
    }
    awaitClose { manager.removeUpdates(listener) }
}

class LocationRecorderService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null
    private var key: String? = null
    private val manager get() = getSystemService(NotificationManager::class.java)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val token = intent?.getStringExtra(EXTRA_TOKEN)
        if (token == null || !hasPreciseLocation()) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        manager.createNotificationChannel(NotificationChannel(CHANNEL, appText(R.string.workouts), NotificationManager.IMPORTANCE_LOW))
        try {
            val serviceType = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(appText(R.string.preparing_outdoor_workout)), serviceType)
        } catch (e: Exception) {
            Log.w(TAG, "Could not promote location recorder", e)
            stopSelf(startId)
            return START_NOT_STICKY
        }
        job?.cancel()
        key = token
        recordingKey = token
        job = scope.launch {
            try {
                observeWorkout(token)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Location recorder ended unexpectedly", e)
            } finally {
                if (key == token) stopSelf(startId)
            }
        }
        return START_NOT_STICKY
    }

    private suspend fun observeWorkout(token: String) {
        val database = AppDatabase.open(this)
        val store = WorkoutStore(database)
        val routes = RouteStore(database)
        val workout = withTimeoutOrNull(15_000) {
            store.activeDraft.filterNotNull().first { it.trackingKey == token }
        } ?: return
        store.activeDraft.map { draft -> draft?.takeIf { it.id == workout.id }?.phase }
            .distinctUntilChanged().collectLatest { phase ->
                when (phase) {
                    Phase.RUNNING -> {
                        manager.notify(NOTIFICATION_ID, notification(workout.sport.title + appText(R.string.recording)))
                        coroutineScope {
                            launch {
                                while (true) {
                                    routes.checkGap(workout.id, token, providerDisabled = !gpsEnabled())
                                    store.checkpoint(token, fromService = true)
                                    delay(2000)
                                }
                            }
                            gpsSignals().collect { event ->
                                when (event) {
                                    is GpsSignal.Sample -> event.location.validFix()?.let {
                                        routes.accept(workout.id, token, it)
                                    }
                                    GpsSignal.Unavailable -> routes.checkGap(workout.id, token, providerDisabled = true)
                                }
                            }
                        }
                    }
                    Phase.PAUSED -> {
                        manager.notify(NOTIFICATION_ID, notification(workout.sport.title + appText(R.string.paused)))
                        while (true) {
                            delay(2000)
                            store.checkpoint(token, fromService = true)
                        }
                    }
                    else -> stopSelf()
                }
            }
    }

    private fun notification(title: String): Notification {
        val open = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(EXTRA_OPEN_WORKOUT, true)
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_recording)
            .setContentTitle(title)
            .setContentText(appText(R.string.tap_to_return_to_workout))
            .setContentIntent(PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_IMMUTABLE))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
    }

    override fun onDestroy() {
        if (recordingKey == key) recordingKey = null
        scope.cancel()
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    companion object {
        const val EXTRA_OPEN_WORKOUT = "app.letsgogogo.OPEN_WORKOUT"
        private const val EXTRA_TOKEN = "recordingToken"
        private const val CHANNEL = "outdoor_workout"
        private const val NOTIFICATION_ID = 1
        private const val TAG = "LocationRecorder"

        @Volatile var recordingKey: String? = null
            private set

        fun begin(context: Context): String? {
            if (!context.hasPreciseLocation() || !context.gpsEnabled()) return null
            val token = UUID.randomUUID().toString()
            return try {
                val intent = Intent(context, LocationRecorderService::class.java).putExtra(EXTRA_TOKEN, token)
                ContextCompat.startForegroundService(context, intent)
                token
            } catch (e: Exception) {
                Log.w(TAG, "Could not start location recorder", e)
                null
            }
        }

        fun cancel(context: Context) {
            context.stopService(Intent(context, LocationRecorderService::class.java))
        }
    }
}
