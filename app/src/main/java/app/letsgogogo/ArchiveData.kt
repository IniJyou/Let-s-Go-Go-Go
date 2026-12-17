package app.letsgogogo

import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.round
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

enum class ArchiveKind(private val titleId: Int) {
    STEPS(R.string.steps), SLEEP(R.string.sleep), WEIGHT(R.string.weight_bmi), WATER(R.string.water),
    PLANS(R.string.plan_history), MOOD(R.string.mood);

    val title get() = appText(titleId)
}

data class PathTotal(val workoutId: Long, val meters: Double, val locatedMs: Long)

data class ArchiveData(
    val steps: List<StepDay> = emptyList(),
    val nights: List<SleepLog> = emptyList(),
    val drinks: List<Drink> = emptyList(),
    val weights: List<WeighIn> = emptyList(),
    val plans: List<PlanItem> = emptyList(),
    val moods: List<Mood> = emptyList()
)

class ArchiveReader(private val dao: JournalDao) {
    fun paths(monday: LocalDate) = dao.paths(monday.toString(), monday.plusDays(6).toString())
        .map { paths -> paths.associateBy { it.workoutId } }

    fun trends(today: LocalDate) = combine(
        dao.steps(today.minusDays(13).toString(), today.toString()),
        dao.nights(today.minusDays(6).toString(), today.toString())
    ) { steps, nights -> ArchiveData(steps = steps, nights = nights) }

    fun load(kind: ArchiveKind, from: LocalDate, to: LocalDate) = with(dao) {
        val start = from.toString()
        val end = to.toString()
        when (kind) {
            ArchiveKind.STEPS -> steps(start, end).map { ArchiveData(steps = it) }
            ArchiveKind.WATER -> drinks(start, end).map { ArchiveData(drinks = it) }
            ArchiveKind.WEIGHT -> weights(start, end).map { ArchiveData(weights = it) }
            ArchiveKind.MOOD -> moods(start, end).map { ArchiveData(moods = it) }
            ArchiveKind.PLANS -> plans(start, end).map { ArchiveData(plans = it) }
            ArchiveKind.SLEEP -> combine(nights(start, end), plans(from.minusDays(1).toString(), end)) { logs, plans ->
                ArchiveData(nights = logs, plans = plans.filter { it.kind == PlanKind.SLEEP })
            }
        }
    }
}

enum class Span(private val titleId: Int, val days: Int, private val intervalId: Int) {
    DAY(R.string.day, 1, R.string.one_day), WEEK(R.string.week, 7, R.string.seven_days), MONTH(R.string.month, 30, R.string.thirty_days), HALF(R.string.six_months, 0, R.string.half_year);

    val title get() = appText(titleId)
    val interval get() = appText(intervalId)

    fun window(today: LocalDate, back: Int): Pair<LocalDate, LocalDate> {
        if (this == HALF) {
            val month = YearMonth.from(today).minusMonths(back * 6L)
            return month.minusMonths(5).atDay(1) to minOf(today, month.atEndOfMonth())
        }
        val end = today.minusDays(back.toLong() * days)
        return end.minusDays(days - 1L) to end
    }
}

// Sleep coordinates are minutes relative to midnight on the wake date.
internal data class Sample(
    val date: LocalDate, val value: Double? = null, val wake: Double? = null,
    val at: Long? = null, val weight: WeighIn? = null, val count: Int = if (value == null) 0 else 1
)

// Cut the clock at the largest empty gap, keeping nearby wakes together even
// across midnight. Move the whole group by full days toward the usual 07:00
// wake so its bars fit the overnight chart. Dates and durations never change.
internal fun List<Sample>.alignedWakes(): List<Sample> {
    val times = mapNotNull { it.wake }.sorted()
    if (times.isEmpty()) return this
    val first = times.indices.maxBy { i ->
        times[i] - (times.getOrNull(i - 1) ?: (times.last() - MINUTES_PER_DAY))
    }
    val start = times[first]
    val end = if (first == 0) times.last() else times[first - 1] + MINUTES_PER_DAY
    val shift = round(((start + end) / 2 - 7 * 60) / MINUTES_PER_DAY) * MINUTES_PER_DAY
    return map { sample ->
        val wake = sample.wake ?: return@map sample
        sample.copy(wake = (if (wake < start) wake + MINUTES_PER_DAY else wake) - shift)
    }
}

internal fun ArchiveData.samples(kind: ArchiveKind, span: Span, start: LocalDate): List<Sample> {
    if (span == Span.DAY) {
        if (drinks.isNotEmpty()) return drinks.map { Sample(start, it.ml.toDouble(), at = it.at) }
        if (weights.isNotEmpty()) return weights.map { Sample(start, it.kg, at = it.at, weight = it) }
    }
    val daily = when (kind) {
        ArchiveKind.WATER -> drinks.groupBy { it.day }.mapValues { (day, items) ->
            Sample(LocalDate.parse(day), items.sumOf { it.ml }.toDouble())
        }
        ArchiveKind.WEIGHT -> weights.associate { it.day to Sample(LocalDate.parse(it.day), it.kg, at = it.at, weight = it) }
        ArchiveKind.SLEEP -> nights.associate { night ->
            night.day to Sample(LocalDate.parse(night.day), SleepPeriod(night.bed, night.wake).minutes.toDouble(),
                night.wake.toDouble())
        }
        ArchiveKind.STEPS -> steps.associate { it.day to Sample(LocalDate.parse(it.day), it.count.toDouble()) }
        else -> error("Calendar category")
    }
    if (span == Span.HALF) {
        return List(6) { index ->
            val month = start.plusMonths(index.toLong())
            val rows = daily.values.filter { YearMonth.from(it.date) == YearMonth.from(month) }
            if (rows.isEmpty()) return@List Sample(month)
            val wake = if (kind == ArchiveKind.SLEEP) {
                val mean = rows.alignedWakes().mapNotNull { it.wake }.average()
                (mean + MINUTES_PER_DAY) % MINUTES_PER_DAY
            } else null
            Sample(month, rows.mapNotNull { it.value }.average(), wake,
                weight = rows.maxBy { it.date }.weight, count = rows.size)
        }
    }
    return List(span.days) { index ->
        val date = start.plusDays(index.toLong())
        daily[date.toString()] ?: Sample(date)
    }
}
