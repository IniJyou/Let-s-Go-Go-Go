package app.letsgogogo

import androidx.room.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.LocalDate

@Entity
data class Drink(val day: String, val ml: Int, val at: Long = System.currentTimeMillis(),
                 @PrimaryKey(autoGenerate = true) val id: Long = 0)

@Entity
data class WeighIn(val day: String, val kg: Double, val cm: Double?, val at: Long = System.currentTimeMillis(),
                   @PrimaryKey(autoGenerate = true) val id: Long = 0) {
    val bmi get() = cm?.let { kg * 10000.0 / (it * it) }
}

@Entity
data class Mood(val day: String, val label: String, val level: Int, val at: Long = System.currentTimeMillis(),
                @PrimaryKey(autoGenerate = true) val id: Long = 0)

// A night belongs to its wake date, even when bedtime was before midnight.
@Entity
data class SleepLog(@PrimaryKey val day: String, val bed: Int, val wake: Int)

@Entity
data class StepDay(@PrimaryKey val day: String, val count: Int, val lastReading: Int, val boot: Int)

const val STEP_GOAL = 10000

@Dao
interface JournalDao {
    @Insert suspend fun add(drink: Drink)
    @Insert suspend fun add(weight: WeighIn)
    @Insert suspend fun add(mood: Mood)
    @Upsert suspend fun put(night: SleepLog)
    @Upsert suspend fun put(steps: StepDay)

    @Query("SELECT COALESCE(SUM(ml),0) FROM Drink WHERE day = :day")
    fun water(day: String): Flow<Int>

    @Query("SELECT * FROM WeighIn ORDER BY at DESC, id DESC LIMIT 12")
    fun weights(): Flow<List<WeighIn>>

    @Query("SELECT * FROM Mood WHERE day = :day ORDER BY at DESC, id DESC LIMIT 1")
    fun mood(day: String): Flow<Mood?>

    @Query("SELECT * FROM SleepLog WHERE day = :day")
    fun sleep(day: String): Flow<SleepLog?>

    @Query("SELECT * FROM StepDay WHERE day <= :day ORDER BY day DESC")
    fun steps(day: String): Flow<List<StepDay>>

    @Query("SELECT * FROM StepDay WHERE day BETWEEN :start AND :end ORDER BY day")
    fun steps(start: String, end: String): Flow<List<StepDay>>

    @Query("SELECT * FROM SleepLog WHERE day BETWEEN :start AND :end ORDER BY day")
    fun nights(start: String, end: String): Flow<List<SleepLog>>

    @Query("SELECT * FROM Drink WHERE day BETWEEN :start AND :end ORDER BY at, id")
    fun drinks(start: String, end: String): Flow<List<Drink>>

    @Query("SELECT * FROM WeighIn WHERE day BETWEEN :start AND :end ORDER BY at, id")
    fun weights(start: String, end: String): Flow<List<WeighIn>>

    @Query("SELECT * FROM Mood WHERE day BETWEEN :start AND :end ORDER BY at, id")
    fun moods(start: String, end: String): Flow<List<Mood>>

    @Query("SELECT * FROM plan_items WHERE date BETWEEN :start AND :end ORDER BY date, minuteOfDay, id")
    fun plans(start: String, end: String): Flow<List<PlanItem>>

    @Query("""
        SELECT p.workoutId, SUM(p.linkMeters) AS meters, SUM(p.linkMs) AS locatedMs
        FROM track_points p JOIN workouts w ON w.id = p.workoutId
        WHERE w.phase = 'SAVED' AND w.startDate BETWEEN :start AND :end GROUP BY p.workoutId
    """)
    fun paths(start: String, end: String): Flow<List<PathTotal>>

    @Query("SELECT * FROM StepDay WHERE day = :day")
    suspend fun last(day: String): StepDay?

    @Transaction
    suspend fun sample(day: String, reading: Int, boot: Int) {
        val prev = last(day)
        // Never assign a previous day's or a previous boot's counter to today.
        val delta = if (prev == null || boot != prev.boot) 0 else (reading - prev.lastReading).coerceAtLeast(0)
        val updated = StepDay(day, (prev?.count ?: 0) + delta, reading, boot)
        if (updated != prev) put(updated)
    }
}

data class Journal(
    val water: Int = 0,
    val weights: List<WeighIn> = emptyList(),
    val mood: Mood? = null,
    val night: SleepLog? = null,
    val steps: Int? = null,
    val streak: Int = 0
)

fun JournalDao.entries(date: LocalDate): Flow<Journal> {
    val day = date.toString()
    return combine(water(day), weights(), mood(day), sleep(day), steps(day)) { water, weights, mood, night, days ->
        val steps = days.firstOrNull { it.day == day }?.count
        var next = if ((steps ?: 0) >= STEP_GOAL) date else date.minusDays(1)
        var streak = 0
        for (entry in days) {
            if (entry.day > next.toString()) continue
            if (entry.day != next.toString() || entry.count < STEP_GOAL) break
            streak++
            next = next.minusDays(1)
        }
        Journal(water, weights, mood, night, steps, streak)
    }
}
