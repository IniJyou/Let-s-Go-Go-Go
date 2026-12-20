package app.letsgogogo

const val FIX_TIMEOUT_MS = 10_000L

internal enum class LiveGpsStatus {
    PAUSED, WAITING, LOST, RECORDING;

    val hasCurrentPosition get() = this == RECORDING
}

// Offsets here all use the session start. After a pause, the first fix in the
// new window establishes an anchor. Waiting for it is never a GPS outage.
internal fun gapStartInWindow(
    windowOffset: Long, lastPointOffsetMs: Long?, offsetMs: Long, providerDisabled: Boolean = false
): Long? {
    if (lastPointOffsetMs == null || lastPointOffsetMs < windowOffset || offsetMs <= lastPointOffsetMs) return null
    return lastPointOffsetMs.takeIf { providerDisabled || offsetMs - it >= FIX_TIMEOUT_MS }
}

internal fun liveGpsStatus(
    paused: Boolean,
    trackBeginMs: Long?,
    trackWindowMs: Long?,
    lastPointOffsetMs: Long?,
    openGapStartMs: Long?,
    nowMs: Long? = null
): LiveGpsStatus {
    if (paused) return LiveGpsStatus.PAUSED
    if (trackBeginMs == null || trackWindowMs == null) return LiveGpsStatus.WAITING
    // A resume starts a new window. Route points and gaps use offsets from the original start.
    val windowOffset = trackWindowMs - trackBeginMs
    return when {
        lastPointOffsetMs == null || lastPointOffsetMs < windowOffset -> LiveGpsStatus.WAITING
        openGapStartMs != null && openGapStartMs >= lastPointOffsetMs -> LiveGpsStatus.LOST
        nowMs != null && gapStartInWindow(windowOffset, lastPointOffsetMs, nowMs - trackBeginMs) != null ->
            LiveGpsStatus.LOST
        else -> LiveGpsStatus.RECORDING
    }
}
