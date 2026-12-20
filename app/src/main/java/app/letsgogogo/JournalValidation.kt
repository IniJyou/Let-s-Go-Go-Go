package app.letsgogogo

import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.roundToInt

// Product input limits for catching unit mistakes, not health classifications.
internal fun validWeightKg(kg: Double) = kg in 10.0..500.0
internal fun validHeightCm(cm: Double) = cm in 50.0..260.0

// Older releases allowed metres in the cm field. Preserve the input but never
// use an out-of-range measurement to derive a BMI or category.
internal fun journalBmi(kg: Double, cm: Double?): Double? =
    if (cm != null && validHeightCm(cm) && validWeightKg(kg)) kg * 10000.0 / (cm * cm) else null

private val decimalInput = Regex("""[0-9]{0,3}(\.[0-9]{0,2})?""")

internal fun journalNumber(text: String): Double? =
    text.takeIf { decimalInput.matches(it) }?.toDoubleOrNull()

// The editor accepts two decimal places, so a value in metres converts to whole cm.
// Return a suggestion only. A tap must explicitly replace the text before saving.
internal fun suggestedHeightCm(text: String): Int? =
    journalNumber(text)?.takeIf { it in 0.5..2.6 }?.let { (it * 100).roundToInt() }

internal enum class SleepLogIssue { DAY_CHANGED, INVALID_TIME, SAME_TIME, FUTURE_WAKE }

private val LocalDateTime.minuteOfDay get() = hour * 60 + minute

internal fun initialWakeMinute(now: LocalDateTime) = minOf(7 * 60, now.minuteOfDay)

// An actual night belongs to its wake date. A later bedtime is on the previous day.
// A sleep plan instead belongs to its start date and can extend into the future.
internal fun sleepLogIssue(openedOn: LocalDate, bed: Int, wake: Int, now: LocalDateTime): SleepLogIssue? = when {
    openedOn != now.toLocalDate() -> SleepLogIssue.DAY_CHANGED
    bed !in 0 until 24 * 60 || wake !in 0 until 24 * 60 -> SleepLogIssue.INVALID_TIME
    bed == wake -> SleepLogIssue.SAME_TIME
    wake > now.minuteOfDay -> SleepLogIssue.FUTURE_WAKE
    else -> null
}
