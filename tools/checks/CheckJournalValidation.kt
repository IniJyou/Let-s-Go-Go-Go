package app.letsgogogo

import java.time.LocalDate

fun main() {
    for (kg in listOf(10.0, 70.25, 500.0)) check(validWeightKg(kg))
    for (cm in listOf(50.0, 175.0, 259.75, 260.0)) check(validHeightCm(cm))
    for (n in listOf(-1.0, 0.0, 1.75, 9.99, 500.01, Double.NaN, Double.POSITIVE_INFINITY)) {
        check(!validWeightKg(n) && !validHeightCm(n))
    }
    check(!validHeightCm(49.99) && !validHeightCm(260.01))
    for (raw in listOf("", ".", "1e2", " 175 ", "1750", "170.999", "170cm", "NaN")) {
        check(journalNumber(raw) == null && suggestedHeightCm(raw) == null)
    }
    check(journalNumber("1.75") == 1.75 && suggestedHeightCm("1.75") == 175)
    check(journalNumber("175") == 175.0 && suggestedHeightCm("175") == null)
    check(suggestedHeightCm("1.15") == 115 && suggestedHeightCm(".50") == 50)
    check(suggestedHeightCm("2.60") == 260 && suggestedHeightCm("2.61") == null)
    check(journalBmi(70.0, 1.75) == null && journalBmi(70.0, null) == null)
    check(journalBmi(0.0, 175.0) == null && journalBmi(70.0, 0.0) == null)
    check(kotlin.math.round(journalBmi(70.0, 175.0)!! * 10) == 229.0)

    val today = LocalDate.of(2026, 12, 31)
    val early = today.atTime(3, 34, 59)
    val bed = 23 * 60
    check(initialWakeMinute(early) == 214)
    check(sleepLogIssue(today, bed, 215, early) == SleepLogIssue.FUTURE_WAKE)
    check(sleepLogIssue(today, 125, 214, early) == null)
    check(sleepLogIssue(today, 125, 125, early) == SleepLogIssue.SAME_TIME)
    check(sleepLogIssue(today, -1, 5, early) == SleepLogIssue.INVALID_TIME)
    check(sleepLogIssue(today, bed, 1440, early) == SleepLogIssue.INVALID_TIME)
    val midnight = today.plusDays(1).atStartOfDay()
    check(sleepLogIssue(today, bed, 0, midnight) == SleepLogIssue.DAY_CHANGED)
    check(sleepLogIssue(today, bed, 0, early.minusDays(1)) == SleepLogIssue.DAY_CHANGED)
    for (minute in 0 until 1440) {
        val now = today.atStartOfDay().plusMinutes(minute.toLong())
        val wake = initialWakeMinute(now)
        check(wake == minOf(minute, 420))
        check(sleepLogIssue(today, bed, wake, now) == null)
    }
    println("Journal validation: input limits, unit conversion, wake date and 1440 defaults passed")
}
