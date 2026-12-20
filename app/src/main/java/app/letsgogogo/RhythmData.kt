package app.letsgogogo

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

// The plan belongs to its start date. A recorded night belongs to its wake date.
// Keep the original interval for the caption. Only the dial clips at midnight.
internal data class RhythmSpan(val start: Int, val end: Int? = null) {
    fun caption(): String {
        val prefix = if (start < 0) appText(R.string.rhythm_yesterday) else ""
        val from = prefix + clockTime(Math.floorMod(start, MINUTES_PER_DAY))
        if (end == null) return from
        val days = Math.floorDiv(end, MINUTES_PER_DAY) - Math.floorDiv(start, MINUTES_PER_DAY)
        val day = when (days) {
            0 -> ""
            1 -> appText(R.string.next_day_alt)
            else -> appText(R.string.rhythm_days_later, days)
        }
        return from + " – " + day + clockTime(Math.floorMod(end, MINUTES_PER_DAY))
    }
}

internal data class RhythmEvent(
    val key: String,
    val kind: PlanKind,
    val plan: PlanItem? = null,
    val workout: Workout? = null,
    val planned: RhythmSpan? = null,
    val actual: RhythmSpan? = null,
    val activeMs: Long = 0L,
    val pausedMs: Long = 0L
) {
    val title get() = plan?.displayTitle ?: workout?.sport?.title ?: appText(R.string.sleep)
    val minute get() = (planned ?: requireNotNull(actual)).start
    val completed get() = plan?.checked == true || workout?.phase == Phase.SAVED
    val pending get() = workout != null && workout.phase != Phase.SAVED
    val todayPlan get() = plan?.takeIf { minute >= 0 }
}

private fun PlanItem.schedule(offset: Int = 0) = RhythmSpan(
    minuteOfDay + offset,
    wakeMinute?.let { wake -> wake + offset + if (wake < minuteOfDay) MINUTES_PER_DAY else 0 }
)

private fun ZonedDateTime.minuteOn(day: LocalDate): Int =
    (toLocalDate().toEpochDay() - day.toEpochDay()).toInt() * MINUTES_PER_DAY + hour * 60 + minute

internal fun rhythmEvents(
    day: LocalDate, plans: List<PlanItem>, workouts: List<Workout>, night: SleepLog?,
    previousPlans: List<PlanItem>, elapsed: Long
): List<RhythmEvent> {
    val date = day.toString()
    val yesterday = day.minusDays(1).toString()
    val timeline = linkedMapOf<String, RhythmEvent>()
    for (p in previousPlans) {
        if (p.date != yesterday || p.kind != PlanKind.SLEEP || p.wakeMinute == null ||
            p.wakeMinute !in 1 until p.minuteOfDay) continue
        val key = "p${p.id}"
        timeline[key] = RhythmEvent(key, p.kind, p, planned = p.schedule(-MINUTES_PER_DAY))
    }
    for (p in plans) {
        if (p.date != date) continue
        val key = "p${p.id}"
        timeline[key] = RhythmEvent(key, p.kind, p, planned = p.schedule())
    }
    if (night?.day == date && night.bed != night.wake) {
        val start = night.bed - if (night.wake < night.bed) MINUTES_PER_DAY else 0
        timeline["night"] = RhythmEvent("night", PlanKind.SLEEP, actual = RhythmSpan(start, night.wake))
    }
    for (w in workouts) {
        val active = w.activeAt(elapsed)
        val paused = w.pausedAt(elapsed)
        val length = active + paused
        // Skip historical sessions without doing time-zone conversions per record.
        if (w.startDate > date || (w.startDate < yesterday && length < 23 * 3600_000L)) continue
        val start = Instant.ofEpochMilli(w.startedAt).atZone(ZoneId.of(w.startZone))
        val end = start.plusNanos(length * 1_000_000)
        if (start.toLocalDate() < day && !end.toInstant().isAfter(day.atStartOfDay(start.zone).toInstant())) continue
        val plan = w.planItemId?.let { timeline["p$it"] }
        val key = plan?.key ?: "w${w.id}"
        timeline[key] = RhythmEvent(
            key, PlanKind.SPORT, plan?.plan, w, plan?.planned,
            RhythmSpan(start.minuteOn(day), end.minuteOn(day)), active, paused
        )
    }
    return timeline.values.sortedWith(compareBy<RhythmEvent> { it.minute }
        .thenBy { it.plan?.id ?: Long.MAX_VALUE }.thenBy { it.workout?.id })
}

internal data class RhythmMark(
    val entries: List<RhythmEvent>, val inner: Boolean,
    val from: Int, val to: Int
) {
    val item get() = entries.first()
    val key get() = (if (inner) "actual" else "plan") + item.key
    val filled get() = inner || entries.all {
        it.completed && (it.kind == PlanKind.MEAL || it.kind == PlanKind.MEDICATION)
    }
    val radius get() = if (inner) 102f else 125f
    fun contains(minute: Float) = rhythmHit(minute, from, to)
}

internal fun rhythmMarks(events: List<RhythmEvent>, selected: String? = null): List<RhythmMark> {
    val marks = mutableListOf<RhythmMark>()
    val points = mutableListOf<RhythmEvent>()
    for (event in events) {
        fun interval(span: RhythmSpan, inner: Boolean) {
            val from = span.start.coerceAtLeast(0)
            val to = requireNotNull(span.end).coerceAtMost(MINUTES_PER_DAY)
            // A sub-minute record is still selectable, including an exact midnight endpoint.
            marks += RhythmMark(listOf(event), inner, from, to.coerceAtLeast(from))
        }
        event.actual?.let { interval(it, true) }
        val planned = event.planned ?: continue
        if (planned.end != null) interval(planned, false)
        else points += event
    }
    val focus = points.firstOrNull { it.key == selected }
    for ((at, entries) in rhythmPoints(points, focus) { it.minute }) {
        marks += RhythmMark(entries, false, at - POINT_HALF_WIDTH, at + POINT_HALF_WIDTH)
    }
    return marks.sortedBy { it.from }
}
