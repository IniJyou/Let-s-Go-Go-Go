package app.letsgogogo

// The outer ring can fit two distinct point markers 44 minutes apart.
private const val POINT_SPACING = 44
internal const val POINT_HALF_WIDTH = 8

internal data class RhythmPoint<T>(val minute: Int, val entries: List<T>)

internal fun <T : Any> rhythmPoints(
    points: List<T>, selected: T?, minute: (T) -> Int
): List<RhythmPoint<T>> {
    if (points.isEmpty()) return emptyList()
    val sorted = points.sortedBy(minute)
    // Start after the largest empty arc so that 23:55 and 00:05 stay neighbours.
    val start = sorted.indices.maxBy { i ->
        val before = if (i == 0) minute(sorted.last()) - MINUTES_PER_DAY else minute(sorted[i - 1])
        minute(sorted[i]) - before
    }
    val ordered = sorted.drop(start) + sorted.take(start)
    fun span(first: T, last: T) = Math.floorMod(minute(last) - minute(first), MINUTES_PER_DAY)
    val result = mutableListOf<RhythmPoint<T>>()
    fun addGroup(entries: List<T>) {
        // Even at the maximum span, both endpoints remain within the badge's tap target.
        val first = entries.first()
        val center = (minute(first) + span(first, entries.last()) / 2) % MINUTES_PER_DAY
        result += RhythmPoint(center, entries)
    }

    var first = 0
    while (first < ordered.size) {
        var end = first + 1
        while (end < ordered.size && span(ordered[first], ordered[end]) < POINT_SPACING) end++
        val group = ordered.subList(first, end)
        // Split only the selected group. Keep coincident neighbours for the overlap picker.
        if (group.size > 1 && selected != null && selected in group) {
            addGroup(group.filterNot { it == selected })
            addGroup(listOf(selected))
        } else addGroup(group)
        first = end
    }
    return result
}

internal fun rhythmHit(minute: Float, from: Int, to: Int): Boolean {
    // Rounded tips and midnight-adjacent markers need a circular hit target.
    fun hit(at: Float) = at >= from - 21 && at <= to + 21
    return hit(minute) || hit(minute - MINUTES_PER_DAY) || hit(minute + MINUTES_PER_DAY)
}
