package app.letsgogogo

import android.content.Context
import android.os.SystemClock
import androidx.room.AutoMigration
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.ZoneId

enum class Sport(private val titleId: Int, val maxRouteSpeed: Double? = null) {
    RUN(R.string.sport_run, 11.0), WALK(R.string.sport_walk, 4.0), CYCLE(R.string.sport_ride, 26.0),
    BADMINTON(R.string.sport_badminton), STRETCH(R.string.sport_stretch);

    val title get() = appText(titleId)

    internal val storageTitle get() = baseText(titleId)
    val outdoor get() = maxRouteSpeed != null
}

enum class PlanKind(private val titleId: Int) {
    SPORT(R.string.workout), MEAL(R.string.meal), SLEEP(R.string.sleep), MEDICATION(R.string.medication);

    val title get() = appText(titleId)
}

enum class Phase { RUNNING, PAUSED, FINISHED, INTERRUPTED, SAVED }

@Entity(tableName = "plan_items", indices = [Index(value = ["date", "minuteOfDay"])])
data class PlanItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: String,
    val minuteOfDay: Int,
    val kind: PlanKind,
    val title: String,
    val sport: Sport? = null,
    val checked: Boolean = false,
    val wakeMinute: Int? = null
)

@Entity(
    tableName = "workouts",
    foreignKeys = [ForeignKey(
        entity = PlanItem::class,
        parentColumns = ["id"],
        childColumns = ["planItemId"],
        onDelete = ForeignKey.SET_NULL
    )],
    indices = [
        Index(value = ["planItemId"], unique = true),
        Index(value = ["draftSlot"], unique = true)
    ]
)
data class Workout(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sport: Sport,
    val startedAt: Long,
    val startDate: String,
    val startZone: String,
    val planItemId: Long?,
    val phase: Phase = Phase.RUNNING,
    val draftSlot: Int? = 1,
    val activeMs: Long = 0,
    val pausedMs: Long = 0,
    val anchorMs: Long? = null,
    val trackingKey: String? = null,
    val trackBeginMs: Long? = null,
    val trackWindowMs: Long? = null,
    val goalMeters: Int? = null,
    val goalSeconds: Int? = null
) {
    fun activeAt(now: Long): Long = activeMs + if (phase == Phase.RUNNING) sinceAnchor(now) else 0
    fun pausedAt(now: Long): Long = pausedMs + if (phase == Phase.PAUSED) sinceAnchor(now) else 0

    private fun sinceAnchor(now: Long): Long = anchorMs?.let { (now - it).coerceAtLeast(0) } ?: 0

    fun checkpoint(now: Long, next: Phase = phase): Workout = copy(
        phase = next,
        activeMs = activeAt(now),
        pausedMs = pausedAt(now),
        anchorMs = if (next == Phase.RUNNING || next == Phase.PAUSED) now else null
    )
}

@Dao
interface WorkoutDao {
    @Query("SELECT * FROM plan_items WHERE date = :date ORDER BY minuteOfDay, id")
    fun plans(date: String): Flow<List<PlanItem>>

    @Query("SELECT * FROM workouts ORDER BY startedAt DESC, id DESC")
    fun workouts(): Flow<List<Workout>>

    @Query("SELECT * FROM plan_items WHERE id = :id")
    suspend fun plan(id: Long): PlanItem?

    @Query("SELECT * FROM workouts WHERE id = :id")
    suspend fun workout(id: Long): Workout?

    @Query("SELECT * FROM workouts WHERE planItemId = :planId")
    suspend fun workoutForPlan(planId: Long): Workout?

    @Query("SELECT * FROM workouts WHERE draftSlot = 1")
    suspend fun draft(): Workout?

    @Query("SELECT * FROM workouts WHERE draftSlot = 1")
    fun watchDraft(): Flow<Workout?>

    @Insert
    suspend fun insertPlan(plan: PlanItem): Long

    @Insert
    suspend fun insertWorkout(workout: Workout): Long

    @Update
    suspend fun updatePlan(plan: PlanItem)

    @Update
    suspend fun updateWorkout(workout: Workout)

    @Query("DELETE FROM plan_items WHERE id = :id")
    suspend fun removePlan(id: Long)

    @Query("DELETE FROM workouts WHERE id = :id")
    suspend fun removeWorkout(id: Long)
}

@Database(
    entities = [PlanItem::class, Workout::class, TrackPoint::class, LocationGap::class,
        Drink::class, WeighIn::class, Mood::class, SleepLog::class, StepDay::class],
    version = 5,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4), AutoMigration(from = 4, to = 5)]
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun workouts(): WorkoutDao
    abstract fun routes(): RouteDao
    abstract fun journal(): JournalDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        fun open(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext, AppDatabase::class.java, "lets-go.db"
            ).build().also { instance = it }
        }
    }
}

class ActionDenied(message: String) : IllegalStateException(message)

internal fun PlanItem.canShift(linked: Workout?) = !checked && linked == null &&
    kind != PlanKind.MEDICATION && (kind != PlanKind.SLEEP || wakeMinute != null)

internal fun PlanItem.shiftedBy(minutes: Int): PlanItem? =
    if (validShift(minuteOfDay, wakeMinute, minutes))
        copy(minuteOfDay = minuteOfDay + minutes, wakeMinute = wakeMinute?.plus(minutes))
    else null

class WorkoutStore(private val database: AppDatabase) {
    private val dao = database.workouts()
    private val routes = database.routes()

    fun plans(date: String) = dao.plans(date)
    val workouts = dao.workouts()
    val activeDraft = dao.watchDraft()

    suspend fun recover(recordingKey: String?): Workout? = database.withTransaction {
        val draft = dao.draft() ?: return@withTransaction null
        if (recordingKey != null && draft.trackingKey == recordingKey) return@withTransaction draft
        if (draft.phase == Phase.RUNNING || draft.phase == Phase.PAUSED) {
            // The monotonic anchor may be from an earlier boot. Recover the committed totals.
            routes.closeGap(draft.id, draft.activeMs + draft.pausedMs)
            return@withTransaction draft.copy(phase = Phase.INTERRUPTED, anchorMs = null)
                .also { dao.updateWorkout(it) }
        }
        draft
    }

    suspend fun draft() = dao.draft()

    suspend fun addPlan(item: PlanItem) {
        validatePlan(item)
        dao.insertPlan(item)
    }

    suspend fun editPlan(original: PlanItem, draft: PlanItem) = database.withTransaction {
        val (current, saved) = editablePlan(original)
        // A saved workout is the source of truth for completion, not the manual check flag.
        val updated = when {
            saved || current.checked && current.kind == PlanKind.SPORT -> current.copy(minuteOfDay = draft.minuteOfDay)
            current.checked && current.kind != draft.kind -> throw ActionDenied(appText(R.string.plan_changed_return_to_plans))
            else -> draft.copy(id = current.id, date = current.date, checked = current.checked)
        }
        validatePlan(updated)
        dao.updatePlan(updated)
    }

    // Save and undo use the same optimistic check inside a single Room transaction.
    internal suspend fun shiftPlans(expected: List<PlanItem>, minutes: Int): List<PlanItem> = database.withTransaction {
        require(expected.isNotEmpty() && minutes != 0 && expected.distinctBy { it.id }.size == expected.size)
        val day = java.time.LocalDate.now().toString()
        val changes = expected.map { before ->
            if (before.date != day || dao.plan(before.id) != before || !before.canShift(dao.workoutForPlan(before.id))) {
                throw ActionDenied(appText(R.string.plan_changed_return_to_plans))
            }
            val updated = before.shiftedBy(minutes)
                ?: throw ActionDenied(appText(R.string.shift_blocked, before.displayTitle))
            validatePlan(updated)
            updated
        }
        changes.forEach { dao.updatePlan(it) }
        changes
    }

    private fun validatePlan(item: PlanItem) {
        val minute = item.minuteOfDay
        val wakeMinute = item.wakeMinute
        if (item.title.isBlank()) throw ActionDenied(appText(R.string.enter_a_name))
        require((item.kind == PlanKind.SPORT) == (item.sport != null))
        require(item.kind == PlanKind.SLEEP || wakeMinute == null)
        if (minute !in 0 until MINUTES_PER_DAY) throw ActionDenied(appText(R.string.enter_a_valid_time))
        if (item.kind == PlanKind.SLEEP) {
            if (wakeMinute == null || wakeMinute !in 0 until MINUTES_PER_DAY) throw ActionDenied(appText(R.string.set_a_wake_time_alt))
            if (wakeMinute == minute) throw ActionDenied(appText(R.string.bedtime_and_wake_time_must_differ_alt))
        }
    }

    suspend fun removePlan(original: PlanItem) = database.withTransaction {
        editablePlan(original)
        dao.removePlan(original.id)
    }

    private suspend fun editablePlan(original: PlanItem): Pair<PlanItem, Boolean> {
        val id = original.id
        val item = dao.plan(id) ?: throw ActionDenied(appText(R.string.plan_deleted))
        if (item != original || item.date != java.time.LocalDate.now().toString()) {
            throw ActionDenied(appText(R.string.plan_changed_return_to_plans))
        }
        val linked = dao.workoutForPlan(id)
        if (linked != null && linked.phase != Phase.SAVED) {
            throw ActionDenied(appText(R.string.return_to_the_workout_and_save))
        }
        return item to (linked != null)
    }

    suspend fun checkPlan(id: Long) = database.withTransaction {
        val item = dao.plan(id) ?: return@withTransaction
        if (item.kind != PlanKind.SPORT) dao.updatePlan(item.copy(checked = !item.checked))
    }

    suspend fun start(sport: Sport, planId: Long?, trackingKey: String?, goal: WorkoutGoal): Workout = database.withTransaction {
        dao.draft()?.let { return@withTransaction it }
        if (planId != null) {
            val plan = dao.plan(planId)
            if (plan?.sport != sport || plan.date != java.time.LocalDate.now().toString())
                throw ActionDenied(appText(R.string.plan_changed_return_to_plans))
            if (dao.workoutForPlan(planId) != null) throw ActionDenied(appText(R.string.plan_already_complete))
        }
        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        val elapsed = SystemClock.elapsedRealtime()
        val session = Workout(
            sport = sport,
            startedAt = now,
            startDate = Instant.ofEpochMilli(now).atZone(zone).toLocalDate().toString(),
            startZone = zone.id,
            planItemId = planId,
            anchorMs = elapsed,
            trackingKey = trackingKey,
            goalMeters = goal.meters.takeIf { trackingKey != null && sport.outdoor },
            goalSeconds = goal.seconds,
            trackBeginMs = elapsed.takeIf { trackingKey != null },
            trackWindowMs = elapsed.takeIf { trackingKey != null }
        )
        session.copy(id = dao.insertWorkout(session))
    }

    suspend fun checkpoint(serviceKey: String?, fromService: Boolean = false) = database.withTransaction {
        val draft = dao.draft() ?: return@withTransaction
        val serviceOwnsDraft = serviceKey != null && serviceKey == draft.trackingKey
        if (serviceOwnsDraft != fromService) return@withTransaction
        if (draft.phase == Phase.RUNNING || draft.phase == Phase.PAUSED) {
            dao.updateWorkout(draft.checkpoint(SystemClock.elapsedRealtime()))
        }
    }

    suspend fun togglePause(id: Long) = database.withTransaction {
        val draft = dao.workout(id) ?: return@withTransaction
        val next = when (draft.phase) {
            Phase.RUNNING -> Phase.PAUSED
            Phase.PAUSED -> Phase.RUNNING
            else -> return@withTransaction
        }
        val now = SystemClock.elapsedRealtime()
        val updated = draft.checkpoint(now, next)
        if (next == Phase.PAUSED) routes.closeGap(id, updated.activeMs + updated.pausedMs)
        dao.updateWorkout(updated.copy(
            trackWindowMs = now.takeIf { next == Phase.RUNNING && draft.trackingKey != null }
        ))
    }

    suspend fun finish(id: Long) = database.withTransaction {
        val draft = dao.workout(id) ?: return@withTransaction
        if (draft.phase == Phase.RUNNING || draft.phase == Phase.PAUSED) {
            val ended = draft.checkpoint(SystemClock.elapsedRealtime(), Phase.FINISHED)
            routes.closeGap(id, ended.activeMs + ended.pausedMs)
            dao.updateWorkout(ended.copy(trackWindowMs = null))
        }
    }

    suspend fun save(id: Long) = database.withTransaction {
        val draft = dao.workout(id) ?: throw ActionDenied(appText(R.string.workout_removed))
        if (draft.phase == Phase.SAVED) return@withTransaction
        if (draft.phase != Phase.FINISHED && draft.phase != Phase.INTERRUPTED) {
            throw ActionDenied(appText(R.string.end_the_workout_before_saving))
        }
        if (draft.activeMs < 1000) throw ActionDenied(appText(R.string.record_at_least_1_second_to_alt))
        dao.updateWorkout(draft.copy(phase = Phase.SAVED, draftSlot = null))
    }

    suspend fun removeWorkout(id: Long) = database.withTransaction {
        dao.removeWorkout(id)
    }
}
