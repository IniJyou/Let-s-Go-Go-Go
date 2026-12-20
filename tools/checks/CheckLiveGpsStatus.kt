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
    check(liveGpsStatus(false, begin, resume, 20_000L, 35_000L) == LiveGpsStatus.WAITING)
    check(liveGpsStatus(false, begin, resume, 50_000L, null) == LiveGpsStatus.RECORDING)
    check(liveGpsStatus(false, begin, resume, 50_000L, 50_000L) == LiveGpsStatus.LOST)
    check(liveGpsStatus(false, begin, null, 50_000L, null) == LiveGpsStatus.WAITING)
    // A cold start and each resume must first acquire their own point, even
    // after the timeout or an explicit provider-disabled callback.
    check(gapStartInWindow(0, null, 65_000L) == null)
    check(gapStartInWindow(0, null, 65_000L, providerDisabled = true) == null)
    check(gapStartInWindow(35_000L, 20_000L, 65_000L) == null)
    check(gapStartInWindow(35_000L, 34_999L, 65_000L, providerDisabled = true) == null)
    check(gapStartInWindow(35_000L, 35_000L, 44_999L) == null)
    check(gapStartInWindow(35_000L, 35_000L, 45_000L) == 35_000L)
    check(gapStartInWindow(35_000L, 35_000L, 35_000L, providerDisabled = true) == null)
    check(gapStartInWindow(35_000L, 35_000L, 35_001L, providerDisabled = true) == 35_000L)

    val late = resume + 65_000L
    check(liveGpsStatus(false, begin, begin, null, 0L, late) == LiveGpsStatus.WAITING)
    check(liveGpsStatus(false, begin, resume, 20_000L, null, late) == LiveGpsStatus.WAITING)
    check(liveGpsStatus(false, begin, resume, 35_000L, null, resume + 9_999L).hasCurrentPosition)
    check(liveGpsStatus(false, begin, resume, 35_000L, null, resume + 10_000L) == LiveGpsStatus.LOST)
    check(liveGpsStatus(false, begin, resume, 35_000L, 35_000L, resume + 1L) == LiveGpsStatus.LOST)
    check(liveGpsStatus(false, begin, resume, 100_000L, 35_000L, late).hasCurrentPosition)
    for (status in LiveGpsStatus.values()) {
        check(status.hasCurrentPosition == (status == LiveGpsStatus.RECORDING))
    }
    println("Live GPS window, timeout and marker checks passed")
}
