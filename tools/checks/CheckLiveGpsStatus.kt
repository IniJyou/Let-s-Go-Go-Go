package app.letsgogogo

// Standalone JVM check with elapsed-realtime timestamps and session-relative route offsets.
fun main() {
    val begin = 8_000_000L
    val resume = begin + 35_000L
    check(liveGpsStatus(false, begin, begin, null, null) == LiveGpsStatus.WAITING)
    check(liveGpsStatus(false, begin, begin, 0L, null) == LiveGpsStatus.RECORDING)
    check(liveGpsStatus(true, begin, null, 20_000L, 20_000L) == LiveGpsStatus.PAUSED)
    check(liveGpsStatus(false, begin, resume, 20_000L, null) == LiveGpsStatus.WAITING)
    check(liveGpsStatus(false, begin, resume, 20_000L, 20_000L) == LiveGpsStatus.WAITING)
    check(liveGpsStatus(false, begin, resume, 34_999L, null) == LiveGpsStatus.WAITING)
    check(liveGpsStatus(false, begin, resume, 35_000L, null) == LiveGpsStatus.RECORDING)
    check(liveGpsStatus(false, begin, resume, 20_000L, 35_000L) == LiveGpsStatus.LOST)
    check(liveGpsStatus(false, begin, resume, 50_000L, null) == LiveGpsStatus.RECORDING)
    check(liveGpsStatus(false, begin, resume, 50_000L, 50_000L) == LiveGpsStatus.LOST)
    check(liveGpsStatus(false, begin, null, 50_000L, null) == LiveGpsStatus.WAITING)
    println("Live GPS status: 11 checks passed")
}
