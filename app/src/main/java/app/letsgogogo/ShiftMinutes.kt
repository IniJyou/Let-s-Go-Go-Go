package app.letsgogogo

internal const val MINUTES_PER_DAY = 24 * 60
internal const val DIAL_STEP = 5

// Keep each end on its original calendar date, including the wake date of an overnight plan.
internal fun validShift(start: Int, wake: Int?, minutes: Int): Boolean =
    minutes in -MINUTES_PER_DAY..MINUTES_PER_DAY && minutes % DIAL_STEP == 0 &&
        start + minutes in 0 until MINUTES_PER_DAY &&
        (wake == null || wake + minutes in 0 until MINUTES_PER_DAY)

internal fun dialDelta(from: Float, to: Float): Float {
    val diff = to - from
    return when {
        diff > 30f -> diff - 60f
        diff < -30f -> diff + 60f
        else -> diff
    }
}
