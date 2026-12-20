package app.letsgogogo

fun main() {
    check(validShift(1380, 450, 30))
    check(!validShift(1380, 450, 60))
    check(!validShift(1380, 450, -455))
    check(!validShift(1080, 1420, 20))
    check(!validShift(1, null, -5))
    check(!validShift(500, null, 7))
    check(validShift(1434, null, 5))
    check(dialDelta(59f, 1f) == 2f && dialDelta(1f, 59f) == -2f)
    for (dir in listOf(-1, 1)) {
        var value = 0f
        for (n in 1..150) {
            value += dialDelta(Math.floorMod((n-1)*dir,60).toFloat(), Math.floorMod(n*dir,60).toFloat())
            check(value == (n*dir).toFloat())
        }
    }
    for (start in 0..1439 step 13) for (wake in 0..1439 step 29) for (delta in -1440..1440 step 5) {
        if (validShift(start, wake, delta)) {
            check(validShift(start+delta, wake+delta, -delta))
            check((start > wake) == (start+delta > wake+delta))
        }
    }
    println("Batch time shift boundaries and reversals passed")
}
