package app.letsgogogo

import java.util.Locale

// A pace is measured in minutes per kilometre, even beyond 59:59.
// Milliseconds per metre and seconds per kilometre have the same numeric value.
internal fun pacePerKm(locatedMs: Long, meters: Double): String {
    if (locatedMs <= 0L || !meters.isFinite() || meters <= 0.0) return "—"
    val seconds = (locatedMs / meters).toLong()
    return String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60)
}

// Never round across a goal. Custom goals start at one metre. Keep the familiar
// two decimals on multiples of ten metres and show the last metre when needed.
internal fun distanceKm(meters: Double): String {
    val wholeMeters = meters.toLong().coerceAtLeast(0L)
    return String.format(Locale.ROOT, "%d.%03d", wholeMeters / 1000, wholeMeters % 1000)
        .removeSuffix("0")
}

// Compare before narrowing to a Float. Even a value just below the target
// can round to 1f, which would disagree with the exact goal notification.
internal fun goalFraction(actual: Double, target: Double): Float =
    if (actual >= target) 1f else (actual / target).toFloat().coerceIn(0f, Math.nextDown(1f))
