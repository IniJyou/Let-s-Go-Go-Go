package app.letsgogogo

// Standalone JVM check with SignatureData.kt. Relative times are in milliseconds.
fun main() {
    fun link(start: Long, end: Long, speed: Double) =
        SignatureLink(1, end, end - start, (end - start) / 1000.0 * speed)

    val gap = LocatedSpan(945_000L, 1_260_000L)
    val duration = 2_520_000L
    val walk = workoutSignature(duration, 0, sequenceOf(
        link(0, 945_000, 1.0), link(1_260_000, 1_260_000, 0.0), link(1_260_000, duration, 1.75)
    ))
    check(walk.rings == listOf(.7f) && walk.ratio == 1f)
    check(walk.speedCount == 21)
    check(walk.speeds.take(9).all { it == 1f })
    check(walk.relative.slice(9..11).all { it == null })
    check(walk.speeds.drop(12).all { it == 1.75f })
    check(walk.located == listOf(LocatedSpan(0, gap.startMs), LocatedSpan(gap.endMs, duration)))

    val timeline = GapTimeline(duration, listOf(gap))
    check(timeline.lostMs == 315_000L)
    check(timeline.hit(89f, 240f, 22f) == 0 && timeline.hit(106f, 240f, 22f) == 0)
    check(timeline.hit(20f, 240f, 22f) == null)
    val close = GapTimeline(1_000, listOf(LocatedSpan(500, 502), LocatedSpan(504, 510)))
    check(close.hit(50.1f, 100f, 22f) == 0)
    check(close.hit(50.5f, 100f, 22f) == 1)

    // A deliberate pause also breaks links but never becomes a GPS outage.
    val pause = workoutSignature(18_000, 6_000, sequenceOf(link(0, 9_000, 2.0), link(15_000, 24_000, 0.0)))
    check(pause.ratio == .75f && pause.speedCount == 18)
    check(pause.speeds.slice(9..14).all { it == null })
    check(pause.speeds.drop(15).all { it == 0f })
    check(GapTimeline(pause.totalMs, emptyList()).lostMs == 0L)
    val still = workoutSignature(24_000, 0, sequenceOf(link(0, 24_000, 0.0)))
    check(still.speedCount == 24 && still.relative.all { it == 0f })
    val partial = workoutSignature(24_000, 0, sequenceOf(link(0, 500, 1.0), link(500, 1_500, 3.0)))
    check(partial.speeds.take(3) == listOf(2f, 3f, null))
    check(partial.located == listOf(LocatedSpan(0, 1_500)))
    val smooth = workoutSignature(24_000, 0, sequenceOf(
        link(0, 1_000, 2.0), link(1_000, 2_000, 8.0), link(2_000, 3_000, 2.0)
    ))
    check(smooth.speeds[1] == 4f)
    val broken = workoutSignature(24_000, 0, sequenceOf(
        link(0, 1_000, 2.0), link(1_000, 2_000, 8.0), link(2_200, 3_000, 2.0)
    ))
    check(broken.speeds[1] == 8f)

    fun timed(minutes: Int) = workoutSignature(minutes * 60_000L, 0)
    check(timed(0).ratio == null && timed(0).relative.isEmpty())
    check(timed(15).rings == listOf(.25f) && timed(15).speedCount == 0)
    check(timed(60).rings == listOf(1f))
    check(timed(90).rings == listOf(1f, .5f))
    check(timed(135).rings == listOf(1f, 1f, .25f))
    check(!timed(180).compact && timed(180).rings.size == 3)
    check(timed(240).compact && timed(240).completeTurns == 4L && timed(240).rings == listOf(1f))
    check(timed(255).rings == listOf(1f, .25f))
    println("Signature and GPS timeline checks passed")
}
