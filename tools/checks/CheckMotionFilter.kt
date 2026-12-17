package app.letsgogogo

import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.cos
import kotlin.random.Random

// Standalone JVM check. Use a local metre grid instead of phone GPS or stored tracks.
private fun meters(a: GpsFix, b: GpsFix) = hypot(a.lat - b.lat, a.lon - b.lon)

private class Track(private val speedLimit: Double = 4.0) {
    private val filter = MotionFilter(::meters)
    var last: GpsFix? = null
    var distance = 0.0
    var time = 0L
    fun sample(t: Int, x: Double, y: Double = 0.0, speed: Float? = null, accuracy: Float = 5f): Boolean {
        val result = filter.filter(last, GpsFix(x, y, t * 1000L, accuracy, speed), speedLimit)
            ?: return false
        last?.let { distance += meters(it, result) }
        last = result
        time = result.elapsedMs
        return true
    }
}

// A stationary start does not exercise the filter's "already moving" branch.
private fun checkWalkStopResume() {
    for (walkingSpeed in listOf(null, 1.4f)) {
        for (drift in listOf(.5, 1.0, 1.5, 2.0)) {
            val walk = Track()
            for (t in 0..30) check(walk.sample(t, 1.4 * t, speed = walkingSpeed))
            val before = walk.distance
            check(before in 40.0..42.0)
            // The device may lose its speed estimate just as the user stops.
            for (t in 31..90) {
                check(walk.sample(t, 42.0 + if (t % 2 == 1) drift else -drift))
            }
            check(walk.time == 90_000L && walk.distance == before) {
                "Stationary drift: ${walk.distance - before} m, walking speed=$walkingSpeed, jitter=$drift"
            }
            for (t in 91..150) check(walk.sample(t, 42.0 + .7 * (t - 90)))
            check(walk.distance in 80.0..85.0)
            println("Walk speed=$walkingSpeed, stop without speed +/-$drift m: +0 m, after restart: ${walk.distance} m")
        }
    }

    // Vary where in the sampling cycle the user stops, and which side drifts first.
    // A final partial stride is possible, but no sustained back-and-forth distance.
    for (end in 28..33) for (sign in listOf(-1, 1)) {
        val walk = Track()
        for (t in 0..end) check(walk.sample(t, 1.4 * t))
        val before = walk.distance
        var settled = before
        for (s in 1..120) {
            val offset = sign * if (s % 2 == 1) 1.5 else -1.5
            check(walk.sample(end + s, 1.4 * end + offset, -offset / 2))
            if (s == 3) settled = walk.distance
        }
        check(settled - before <= 5.0 && walk.distance == settled)
    }
    println("Alternating 2D noise, 12 stop phases and directions: PASS")
}

fun main() {
    checkWalkStopResume()
    val still = Track()
    val unknown = Track()
    val rng = Random(92)
    for (t in 0..300) {
        check(still.sample(t, 6 * sin(t * .3), 4 * cos(t * .8), .1f, 12f))
        check(unknown.sample(t, rng.nextDouble(-4.0, 4.0), rng.nextDouble(-4.0, 4.0), null, 12f))
    }
    check(still.time == 300000L && still.distance == 0.0 && unknown.distance == 0.0)
    println("Stationary 300s, speed 0.1 / unknown: ${still.distance} / ${unknown.distance} m")

    for ((rate, limit) in listOf(.7 to 4.0, 1.4 to 4.0, 3.5 to 11.0, 8.0 to 26.0)) {
        for (reported in listOf(rate.toFloat(), null)) {
            val path = Track(limit)
            for (t in 0..120) check(path.sample(t, rate * t, speed = reported))
            val expected = rate * 120
            check(path.distance in expected * .96..expected * 1.01) { "Distance: ${path.distance} vs $expected" }
            println("Straight 120s, $rate m/s, speed=$reported, expected=$expected m, actual=${path.distance} m")
        }
    }
    val jumps = Track()
    check(jumps.sample(0, 0.0))
    check(!jumps.sample(1, 100.0))
    check(!jumps.sample(2, 0.0, accuracy = 32f))
    check(!jumps.sample(3, 3.0, speed = 13f))
    check(jumps.sample(4, 2.0, speed = 0f))
    check(!jumps.sample(4, 3.0))
    check(jumps.sample(5, 6.0))
    check(jumps.sample(6, 0.0))
    check(jumps.distance == 0.0)
    jumps.last = null // New leg after a pause or a GPS gap.
    check(jumps.sample(20, 80.0) && jumps.distance == 0.0)
    println("Outliers, stale time, poor accuracy, isolated drift and new segment: PASS")

    val mixed = Track()
    for (t in 0..40) mixed.sample(t, if (t == 21) 85.0 else 1.2 * t, speed = 1.2f)
    val beforeStop = mixed.distance
    for (t in 41..100) mixed.sample(t, 48 + 4 * sin(t * .3), speed = .1f, accuracy = 9f)
    check(mixed.distance == beforeStop)
    for (t in 101..140) mixed.sample(t, 48 + 1.2 * (t - 100), speed = 1.2f)
    check(mixed.distance in 92.0..97.0)
    println("Two 48m walks, GPS jump and 60s stop: ${mixed.distance} m")

    val noisy = Track()
    for (t in 0..300) {
        val speed = if (t % 9 in 2..3) .8f else .12f
        noisy.sample(t, 4 * sin(t * .29), 3 * cos(t * .18), speed, 9f)
    }
    println("Stationary with false two-second speed bursts: ${noisy.distance} m")
    check(noisy.distance == 0.0)
}
