package app.letsgogogo

fun main() {
    check(pacePerKm(0L, 1000.0) == "—")
    check(pacePerKm(360_000L, 0.0) == "—")
    check(pacePerKm(180_000L, 500.0) == "06:00")
    check(pacePerKm(3_599_999L, 1000.0) == "59:59")
    check(pacePerKm(3_600_000L, 1000.0) == "60:00")
    check(pacePerKm(5_066_000L, 1000.0) == "84:26")
    check(pacePerKm(7_200_000L, 1000.0) == "120:00")

    val thirdKm = 3000.0
    val justShort = Math.nextDown(thirdKm)
    check(distanceKm(0.0) == "0.00")
    check(distanceKm(.999) == "0.00")
    check(distanceKm(1.0) == "0.001")
    check(distanceKm(10.0) == "0.01")
    check(distanceKm(2990.0) == "2.99")
    check(distanceKm(2996.0) == "2.996")
    check(distanceKm(justShort) == "2.999")
    check(distanceKm(thirdKm) == "3.00")
    check(distanceKm(3001.75) == "3.001")
    check(distanceKm(42_195.0) == "42.195")
    check((goalFraction(2996.0, thirdKm) * 100).toInt() == 99)
    check((goalFraction(justShort, thirdKm) * 100).toInt() == 99)
    check(goalFraction(thirdKm, thirdKm) == 1f)
    check(goalFraction(3001.0, thirdKm) == 1f)
    check(goalFraction(1.0, 1.0) == 1f)
    check(goalFraction(0.0, 1.0) == 0f)
    check(goalFraction(5_999_939_999.0, 5_999_940_000.0) < 1f)

    // Every metre threshold must agree with the actual, unrounded distance.
    for (goal in listOf(1, 9, 10, 999, 1000, 1001, 3000, 5000, 42195, 9999999)) {
        val target = goal.toDouble()
        for (actual in listOf(Math.nextDown(target), target, Math.nextUp(target))) {
            val reportedMeters = distanceKm(actual).toBigDecimal().movePointRight(3).longValueExact()
            check((reportedMeters >= goal) == (actual >= goal))
            check((goalFraction(actual, target) == 1f) == (actual >= goal))
        }
    }
    println("Workout distance, pace and goal checks passed")
}
