package app.letsgogogo

// Standalone JVM check. Turn zero is 12 o'clock, radius one is the rim.
fun main() {
    fun time(hour: Int, minute: Int) = 60 * hour + minute
    fun grabMinute(hour: Int, minute: Int) =
        PlanClockGesture(time(hour, minute), true, minute / 60f, LONG_HAND_FRACTION)

    // Directly grab the unselected minute hand and reverse across the same boundary.
    val walk = grabMinute(18, 55)
    check(!walk.dragHour)
    walk.dragTo(5 / 60f)
    check(walk.time == time(19, 5))
    walk.dragTo(55 / 60f)
    check(walk.time == time(18, 55))

    // Explicit ticks never carry, including when the first touch is across the top.
    check(PlanClockGesture(time(23, 59), false, 0f, 0.94f).tap() == time(23, 0))
    check(PlanClockGesture(time(18, 55), false, 5 / 60f, 0.78f).tap() == time(18, 5))
    check(PlanClockGesture(time(18, 45), true, 9 / 12f, 0.78f).tap() == time(21, 45))
    val tickDrag = PlanClockGesture(time(11, 8), false, 56 / 60f, 0.95f)
    tickDrag.dragTo(2 / 60f)
    check(tickDrag.time == time(12, 2))

    // Preserve the displayed time on the short hand, even at near overlap.
    for (start in listOf(time(18, 45), time(23, 59), time(12, 0))) {
        for (selected in listOf(true, false)) {
            for (radius in listOf(0.3f, SHORT_HAND_FRACTION)) {
                val short = PlanClockGesture(start, selected, start % 720 / 720f, radius)
                check(short.tap() == start && short.dragHour)
                short.dragTo(11 / 12f)
                check(short.time == time(23, start % 60))
            }
        }
    }

    // Both directions, multiple full turns, noon and midnight, no accumulated drift.
    for (start in listOf(time(11, 55), time(23, 59), 0)) {
        for (direction in listOf(-1, 1)) {
            val clock = grabMinute(start / 60, start % 60)
            check(!clock.dragHour)
            for (i in 1..180) {
                val expected = Math.floorMod(start + direction * i, 24 * 60)
                clock.dragTo(expected % 60 / 60f)
                check(clock.time == expected)
            }
        }
    }
    println("Plan clock: taps, both hands, reversals and 1080 minute steps passed")
}
