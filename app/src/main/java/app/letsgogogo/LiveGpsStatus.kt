package app.letsgogogo

internal enum class LiveGpsStatus { PAUSED, WAITING, LOST, RECORDING }

internal fun liveGpsStatus(
    paused: Boolean,
    trackBeginMs: Long?,
    trackWindowMs: Long?,
    lastPointOffsetMs: Long?,
    openGapStartMs: Long?
): LiveGpsStatus {
    if (paused) return LiveGpsStatus.PAUSED
    if (trackBeginMs == null || trackWindowMs == null) return LiveGpsStatus.WAITING
    // A resume starts a new window. Route points and gaps use offsets from the original start.
    val windowOffset = trackWindowMs - trackBeginMs
    return when {
        openGapStartMs != null && openGapStartMs >= windowOffset -> LiveGpsStatus.LOST
        lastPointOffsetMs == null || lastPointOffsetMs < windowOffset -> LiveGpsStatus.WAITING
        else -> LiveGpsStatus.RECORDING
    }
}
