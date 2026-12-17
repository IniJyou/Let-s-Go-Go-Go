package app.letsgogogo

import kotlin.math.max
import kotlin.math.min

internal const val MAX_ACCURACY_METERS = 20f

data class GpsFix(
    val lat: Double,
    val lon: Double,
    val elapsedMs: Long,
    val accuracy: Float,
    val speedMps: Float? = null
)

// Scoped to one continuous leg. An accepted stationary fix advances GPS time but
// holds the previous position. Returning null instead means the fix is unusable.
internal class MotionFilter(private val distance: (GpsFix, GpsFix) -> Double) {
    private var candidate: GpsFix? = null
    private var moving = false
    private var confirmations = 0

    private fun reset() {
        candidate = null
        moving = false
        confirmations = 0
    }

    fun filter(last: GpsFix?, fix: GpsFix, maxSpeed: Double): GpsFix? {
        if (fix.accuracy !in 0f..MAX_ACCURACY_METERS) return null
        if (last == null) {
            reset()
            return fix
        }
        val seconds = (fix.elapsedMs - last.elapsedMs) / 1000.0
        if (seconds <= 0) return null
        val shift = distance(last, fix)
        val uncertainty = max(last.accuracy, fix.accuracy).toDouble()
        val speed = fix.speedMps
        val radius = if (speed != null) (uncertainty * .4).coerceIn(1.4, 6.0)
                     else (uncertainty * .95).coerceIn(3.0, 15.0)
        fun hold() = last.copy(elapsedMs = fix.elapsedMs)

        // A large jump or an impossible speed must not keep a lost signal alive.
        if (shift > maxSpeed * seconds + uncertainty + radius || (speed != null && speed > maxSpeed)) {
            reset()
            return null
        }
        if ((speed != null && speed < .5f) || (!moving && shift < radius)) {
            reset()
            return hold()
        }

        // Require sustained travel away from the anchor. Without a usable GPS speed,
        // a wandering cluster outside the radius alone is not evidence of walking.
        val prior = candidate
        if (prior != null) {
            val step = distance(prior, fix)
            if (step > maxSpeed * (fix.elapsedMs - prior.elapsedMs) / 1000.0 + 1) {
                reset()
            } else if (speed == null && moving) {
                // A previous walk is not evidence that the user is still moving. Compare
                // both raw fixes with the same accepted position, even after startup.
                val priorShift = distance(last, prior)
                if (step > shift || (shift < radius && shift < priorShift + .25)) {
                    reset()
                    return hold()
                }
                // Inside the accuracy radius, wait for a second outward sample.
                // Keep the anchor fixed so slow progress can accumulate.
                if (shift < radius && priorShift < radius * .35) {
                    candidate = fix
                    return hold()
                }
            }
        }
        if (!moving) {
            val weakMotion = speed == null || speed < 1.2f
            // Short, spurious walking-speed bursts are common in the presence of drift.
            val previous = candidate
            if (weakMotion && previous != null && shift < distance(previous, last) + .25) confirmations = 0
            candidate = fix
            confirmations++
            if (confirmations < (if (weakMotion) 3 else 2)) return hold()
            moving = true
        }
        candidate = fix
        if (shift < .25) return hold()

        // Catch up gradually after the confirmation window, without a distance spike.
        val limit = min(maxSpeed, speed?.let { it * 1.6 + .6 } ?: maxSpeed) * seconds
        val fraction = min(if (uncertainty <= 8) .75 else .5, limit / shift)
        val deltaLon = (fix.lon - last.lon + 540) % 360 - 180
        return fix.copy(
            lat = last.lat + (fix.lat - last.lat) * fraction,
            lon = (last.lon + deltaLon * fraction + 540) % 360 - 180
        )
    }
}
