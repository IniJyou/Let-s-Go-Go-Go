package app.letsgogogo

private data class PlanDot(val id: Int, val minute: Int, val kind: String)

private fun layout(points: List<PlanDot>, selection: PlanDot? = null) =
    rhythmPoints(points, selection) { it.minute }

private fun RhythmPoint<PlanDot>.hit(at: Int) =
    rhythmHit(at.toFloat(), minute - POINT_HALF_WIDTH, minute + POINT_HALF_WIDTH)

private fun verify(points: List<PlanDot>) {
    val original = layout(points)
    for (selected in listOf(null) + points) {
        val marks = layout(points, selected)
        check(marks.flatMap { it.entries }.sortedBy { it.id } == points.sortedBy { it.id })
        for (mark in marks) {
            val span = Math.floorMod(mark.entries.last().minute - mark.entries.first().minute, MINUTES_PER_DAY)
            check(span < 44)
            check(mark.entries.all { mark.hit(it.minute) })
        }
        if (selected != null) {
            val focus = marks.single { selected in it.entries }
            check(focus.minute == selected.minute)
            check(focus.entries.single() === selected)
            check(marks.containsAll(original.filter { selected !in it.entries }))
        }
    }
    check(layout(points) == original)
}

fun main() {
    verify(emptyList())
    val chain = listOf(480, 515, 550, 585).mapIndexed { i, time -> PlanDot(i, time, "meal") }
    check(layout(chain.reversed()).map { it.minute } == listOf(497, 567))
    verify(chain)

    val same = listOf("meal", "sport", "medication").mapIndexed { i, kind -> PlanDot(i, 1080, kind) }
    check(layout(same).size == 1)
    for (focus in same) {
        // All coincident items must still appear in the chooser after one is highlighted.
        val choices = layout(same, focus).filter { it.hit(focus.minute) }.flatMap { it.entries }
        check(choices.size == same.size && choices.containsAll(same))
    }
    verify(same)

    for (start in 0 until MINUTES_PER_DAY) {
        fun dots(vararg offsets: Int) = offsets.mapIndexed { i, offset ->
            PlanDot(i, (start + offset) % MINUTES_PER_DAY, if (i % 2 == 0) "meal" else "sport")
        }
        check(layout(dots(0, 43)).size == 1)
        check(layout(dots(0, 44)).size == 2)
        val wrapped = dots(0, 10, 40, 50, 85, 85)
        check(layout(wrapped).size == 2)
        verify(wrapped)
    }
    println("Rhythm grouping, selection, overlap and midnight hit tests passed")
}
