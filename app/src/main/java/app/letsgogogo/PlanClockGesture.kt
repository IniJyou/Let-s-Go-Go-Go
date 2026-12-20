package app.letsgogogo

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt

internal const val SHORT_HAND_FRACTION = 0.49f
internal const val LONG_HAND_FRACTION = 0.71f

// A turn is measured clockwise from 12, distances are fractions of the dial radius.
internal class PlanClockGesture(
    private val start: Int,
    private val hourSelected: Boolean,
    private val downTurn: Float,
    private val downRadius: Float
) {
    private fun distanceSquared(turn: Float, length: Float): Float {
        val projected = downRadius * cos(2 * PI * (turn - downTurn)).toFloat()
        val nearest = projected.coerceIn(0f, length)
        return downRadius * downRadius - nearest * (2 * projected - nearest)
    }

    private val shortDistance = distanceSquared(start % 720 / 720f, SHORT_HAND_FRACTION)
    private val longDistance = distanceSquared(start % 60 / 60f, LONG_HAND_FRACTION)
    private val grabbed = minOf(shortDistance, longDistance) <= 0.10f * 0.10f
    // At overlap the short tip is still accessible. The exposed end grabs the minute hand.
    val dragHour = if (grabbed) shortDistance <= longDistance + 0.0004f else hourSelected

    private fun selectHour(turn: Float): Int =
        start / 720 * 720 + (turn * 12).roundToInt() % 12 * 60 + start % 60

    private val dialTime = if (hourSelected) selectHour(downTurn)
        else start / 60 * 60 + (downTurn * 60).roundToInt() % 60

    // The outer labels remain directly selectable even when a hand points at one.
    fun tap(): Int = if (grabbed && downRadius < 0.75f) start else dialTime

    var time = if (grabbed) start else dialTime
        private set

    fun dragTo(turn: Float) {
        time = if (dragHour) {
            selectHour(turn)
        } else {
            // Unwrap successive samples. An absolute tap never advances the hour.
            val delta = (turn * 60).roundToInt() % 60 - time % 60
            val step = when {
                delta > 30 -> delta - 60
                delta < -30 -> delta + 60
                else -> delta
            }
            Math.floorMod(time + step, 24 * 60)
        }
    }
}
