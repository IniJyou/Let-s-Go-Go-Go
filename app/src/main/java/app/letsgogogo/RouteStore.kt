package app.letsgogogo

import android.location.Location
import android.os.SystemClock
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.Query
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn

private const val MAX_FIX_AGE_MS = 5_000L

fun Location.validFix(now: Long = SystemClock.elapsedRealtime()): GpsFix? {
    val elapsedMs = elapsedRealtimeNanos / 1_000_000
    if (!hasAccuracy() || accuracy !in 0f..MAX_ACCURACY_METERS ||
        now - elapsedMs !in 0..MAX_FIX_AGE_MS ||
        latitude !in -90.0..90.0 || longitude !in -180.0..180.0
    ) return null
    val reportedSpeed = speed.takeIf {
        hasSpeed() && it.isFinite() && it >= 0f &&
            (!hasSpeedAccuracy() || speedAccuracyMetersPerSecond <= 1.0f)
    }
    return GpsFix(latitude, longitude, elapsedMs, accuracy, reportedSpeed)
}

internal fun fixDistance(first: GpsFix, second: GpsFix): Double {
    if (first.lat == second.lat && first.lon == second.lon) return 0.0
    val result = FloatArray(1)
    Location.distanceBetween(first.lat, first.lon, second.lat, second.lon, result)
    return result[0].toDouble()
}

@Entity(
    tableName = "track_points", primaryKeys = ["workoutId", "offsetMs"],
    foreignKeys = [ForeignKey(
        entity = Workout::class, parentColumns = ["id"], childColumns = ["workoutId"],
        onDelete = ForeignKey.CASCADE
    )]
)
data class TrackPoint(
    val workoutId: Long,
    val offsetMs: Long,
    val segment: Int,
    val lat: Double,
    val lon: Double,
    val accuracy: Float,
    val linkMeters: Double,
    val linkMs: Long
)

@Entity(
    tableName = "location_gaps", primaryKeys = ["workoutId", "startMs"],
    foreignKeys = [ForeignKey(
        entity = Workout::class, parentColumns = ["id"], childColumns = ["workoutId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index(value = ["workoutId", "endMs"])]
)
data class LocationGap(val workoutId: Long, val startMs: Long, val endMs: Long? = null)

@Dao
interface RouteDao {
    @Query("SELECT * FROM track_points WHERE workoutId = :id ORDER BY offsetMs")
    fun points(id: Long): Flow<List<TrackPoint>>

    @Query("""
        SELECT workoutId, offsetMs, linkMs, linkMeters FROM track_points
        WHERE workoutId IN (:ids) AND linkMs > 0 ORDER BY workoutId, offsetMs
    """)
    suspend fun signatureLinks(ids: List<Long>): List<SignatureLink>

    @Query("SELECT * FROM location_gaps WHERE workoutId = :id ORDER BY startMs")
    fun gaps(id: Long): Flow<List<LocationGap>>

    @Query("SELECT * FROM track_points WHERE workoutId = :id ORDER BY offsetMs DESC LIMIT 1")
    suspend fun lastPoint(id: Long): TrackPoint?

    @Query("SELECT * FROM location_gaps WHERE workoutId = :id AND endMs IS NULL LIMIT 1")
    suspend fun openGap(id: Long): LocationGap?

    @Query("UPDATE location_gaps SET endMs = MAX(startMs, :endMs) WHERE workoutId = :id AND endMs IS NULL")
    suspend fun closeGap(id: Long, endMs: Long)

    @Insert
    suspend fun insertPoint(point: TrackPoint)

    @Insert
    suspend fun insertGap(gap: LocationGap)

    @Query("""
        SELECT COALESCE(SUM(track_points.linkMeters), 0.0)
        FROM track_points JOIN workouts ON workouts.id = track_points.workoutId
        WHERE workouts.phase = 'SAVED' AND workouts.startDate BETWEEN :start AND :end
    """)
    fun savedDistance(start: String, end: String): Flow<Double>

    @Query("SELECT COALESCE(SUM(linkMeters),0.0) FROM track_points WHERE workoutId = :id")
    fun distance(id: Long): Flow<Double>

    @Query("""
        SELECT SUM(p.linkMeters) FROM track_points p JOIN workouts w ON w.id = p.workoutId
        WHERE w.phase = 'SAVED' AND w.sport = 'WALK' AND w.startDate = :day
    """)
    fun walked(day: String): Flow<Double?>
}

data class RouteSnapshot(val points: List<TrackPoint> = emptyList(), val gaps: List<LocationGap> = emptyList()) {
    val distanceMeters = points.sumOf { it.linkMeters }
    val locatedMs = points.sumOf { it.linkMs }
    val hasContinuousTrack = locatedMs > 0
}

class RouteStore(private val database: AppDatabase) {
    private val workouts = database.workouts()
    private val routes = database.routes()
    private val motion = MotionFilter(::fixDistance)

    fun observe(id: Long): Flow<RouteSnapshot> = combine(routes.points(id), routes.gaps(id), ::RouteSnapshot)
        .flowOn(Dispatchers.Default)

    fun weeklyDistance(start: String, end: String) = routes.savedDistance(start, end)

    // Read the week once, without subscribing every row to full GPS coordinates.
    internal suspend fun signatures(week: List<Workout>): Map<Long, WorkoutSignature> = withContext(Dispatchers.Default) {
        val links = week.filter { it.phase == Phase.SAVED && it.sport.outdoor && it.trackingKey != null }
            .map { it.id }.chunked(500).flatMap { routes.signatureLinks(it) }.groupBy { it.workoutId }
        week.associate { item ->
            item.id to workoutSignature(item.activeMs, item.pausedMs, links[item.id].orEmpty().asSequence())
        }
    }

    suspend fun accept(id: Long, key: String, fix: GpsFix) = database.withTransaction {
        val workout = workouts.workout(id) ?: return@withTransaction
        val begin = workout.trackBeginMs ?: return@withTransaction
        val window = workout.trackWindowMs ?: return@withTransaction
        if (workout.phase != Phase.RUNNING || workout.trackingKey != key || fix.elapsedMs < window) {
            return@withTransaction
        }
        val offset = fix.elapsedMs - begin
        val last = routes.lastPoint(id)
        if (last != null && offset <= last.offsetMs) return@withTransaction
        val existingGap = routes.openGap(id)
        val missedSince = gapStartInWindow(window - begin, last?.offsetMs, offset)
        if (existingGap != null && offset <= existingGap.startMs) return@withTransaction
        val consecutive = last != null && last.offsetMs >= window - begin && missedSince == null && existingGap == null
        val previous = last?.takeIf { consecutive }?.let {
            GpsFix(it.lat, it.lon, begin + it.offsetMs, it.accuracy)
        }
        val accepted = motion.filter(previous, fix, checkNotNull(workout.sport.maxRouteSpeed))
            ?: return@withTransaction
        val linkMs = previous?.let { accepted.elapsedMs - it.elapsedMs } ?: 0L
        val meters = previous?.let { fixDistance(it, accepted) } ?: 0.0

        if (existingGap != null) {
            routes.closeGap(id, offset)
        } else if (missedSince != null) {
            routes.insertGap(LocationGap(id, missedSince, offset))
        }
        val segment = if (last == null) 0 else last.segment + if (consecutive) 0 else 1
        routes.insertPoint(TrackPoint(id, offset, segment, accepted.lat, accepted.lon, accepted.accuracy, meters, linkMs))
        workouts.updateWorkout(workout.checkpoint(SystemClock.elapsedRealtime()))
    }

    suspend fun checkGap(id: Long, key: String, providerDisabled: Boolean = false) = database.withTransaction {
        val workout = workouts.workout(id) ?: return@withTransaction
        val begin = workout.trackBeginMs ?: return@withTransaction
        val window = workout.trackWindowMs ?: return@withTransaction
        if (workout.phase != Phase.RUNNING || workout.trackingKey != key || routes.openGap(id) != null) {
            return@withTransaction
        }
        val now = SystemClock.elapsedRealtime()
        val offset = now - begin
        val from = gapStartInWindow(window - begin, routes.lastPoint(id)?.offsetMs, offset, providerDisabled)
            ?: return@withTransaction
        routes.insertGap(LocationGap(id, from))
        workouts.updateWorkout(workout.checkpoint(now))
    }

}
