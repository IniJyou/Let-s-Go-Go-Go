package app.letsgogogo

internal const val SPEED_BINS = 24
internal const val MILLIS_PER_TURN = 3_600_000L

// The recorder stores only real links: the first point after a pause, timeout
// or GPS outage has linkMs == 0. No coordinates are needed in the weekly list.
data class SignatureLink(
    val workoutId: Long, val offsetMs: Long, val linkMs: Long, val linkMeters: Double
)

internal data class LocatedSpan(val startMs: Long, val endMs: Long)

// Deliberately separate from speed bins. Only stored GPS interruptions count.
internal class GapTimeline(val totalMs: Long, val gaps: List<LocatedSpan>) {
    val lostMs = gaps.sumOf { it.endMs - it.startMs }

    fun hit(x: Float, width: Float, touchRadius: Float): Int? {
        if (width <= 0 || totalMs <= 0) return null
        val time = x.toDouble() / width * totalMs
        val reach = touchRadius.toDouble() / width * totalMs
        // Exact hits take precedence when nearby touch targets overlap.
        return gaps.indices.minByOrNull { i ->
            maxOf(gaps[i].startMs - time, time - gaps[i].endMs)
        }?.takeIf { time >= gaps[it].startMs - reach && time <= gaps[it].endMs + reach }
    }
}

internal class WorkoutSignature(
    val activeMs: Long,
    val pausedMs: Long,
    val speeds: List<Float?>,
    val located: List<LocatedSpan>
) {
    val totalMs = activeMs + pausedMs
    val ratio = if (totalMs > 0) activeMs.toFloat() / totalMs else null
    val completeTurns = activeMs / MILLIS_PER_TURN
    val compact = activeMs > 3 * MILLIS_PER_TURN
    val rings = buildList {
        repeat(if (compact) 1 else completeTurns.toInt()) { add(1f) }
        val remaining = activeMs % MILLIS_PER_TURN
        if (remaining > 0 || isEmpty()) add(remaining.toFloat() / MILLIS_PER_TURN)
    }
    val speedCount = speeds.count { it != null }
    // Avoid overemphasizing small variations at nearly constant speeds.
    val relative = if (speedCount == 0) emptyList() else {
        val values = speeds.filterNotNull()
        val high = values.max()
        val low = values.min()
        val width = maxOf(high - low, high * .22f, .01f)
        speeds.map { v -> when (v) {
            null -> null
            0f -> 0f // A valid stationary interval still gets a short bar.
            else -> (.5f + (v - (high + low) / 2) / width).coerceIn(0f, 1f)
        } }
    }
}

// Input links are sorted by session-relative offset. Split a link that spans
// multiple bins proportionally in both distance and time. Never fill holes.
internal fun workoutSignature(
    activeMs: Long, pausedMs: Long, links: Sequence<SignatureLink> = emptySequence()
): WorkoutSignature {
    val total = activeMs + pausedMs
    val meters = DoubleArray(SPEED_BINS)
    val time = DoubleArray(SPEED_BINS)
    val located = mutableListOf<LocatedSpan>()
    val continuity = IntArray(SPEED_BINS)
    var spanStart = -1L
    var spanEnd = -1L
    if (total > 0) for (link in links) {
        if (link.linkMs <= 0 || link.linkMeters < 0 || !link.linkMeters.isFinite()) continue
        val start = (link.offsetMs - link.linkMs).coerceAtLeast(0)
        val end = minOf(link.offsetMs, total)
        if (start >= end) continue
        if (start != spanEnd) {
            if (spanStart >= 0) located.add(LocatedSpan(spanStart, spanEnd))
            spanStart = start
        }
        spanEnd = end
        val first = (start.toDouble() * SPEED_BINS / total).toInt()
        for (i in first until SPEED_BINS) {
            val from = maxOf(start.toDouble(), total.toDouble() * i / SPEED_BINS)
            if (from >= end) break
            val to = minOf(end.toDouble(), total.toDouble() * (i + 1) / SPEED_BINS)
            meters[i] += link.linkMeters * (to - from) / link.linkMs
            time[i] += to - from
            val segment = located.size + 1
            if (continuity[i] == 0) continuity[i] = segment
            else if (continuity[i] != segment) continuity[i] = -1
        }
    }
    if (spanStart >= 0) located.add(LocatedSpan(spanStart, spanEnd))
    val raw = List(SPEED_BINS) { i -> if (time[i] > 0) (meters[i] * 1000 / time[i]).toFloat() else null }
    val speeds = raw.mapIndexed { i, speed ->
        if (speed == null || i == 0 || i == raw.lastIndex || continuity[i] <= 0 ||
            continuity[i - 1] != continuity[i] || continuity[i + 1] != continuity[i]) speed
        else {
            // Blend the local median only inside an uninterrupted stretch.
            val left = checkNotNull(raw[i - 1])
            val right = checkNotNull(raw[i + 1])
            val median = speed.coerceIn(minOf(left, right), maxOf(left, right))
            (speed + 2 * median) / 3
        }
    }
    return WorkoutSignature(activeMs, pausedMs, speeds, located)
}
