package app.letsgogogo

fun main() {
    for (size in (0..33) + listOf(100, 512, 10_000)) {
        val records = List(size) { it * 10L }
        var labelsRead = 0
        val actions = RecordActions(records) { index, item ->
            labelsRead++
            "Gap ${index + 1} · $item"
        }
        check(actions.needsPicker == (size >= 32))
        check(actions.shortcuts.size < 32)
        if (actions.needsPicker) {
            check(actions.shortcuts.isEmpty() && labelsRead == 0)
            check(actions.entries == records)
            for (i in records.indices) check(actions.label(i) == "Gap ${i + 1} · ${records[i]}")
        } else {
            check(actions.shortcuts == records.mapIndexed { i, item -> "Gap ${i + 1} · $item" })
        }
        check(labelsRead == size)
    }

    // Equal descriptions must not cause two separate entries to share an action.
    val repeated = RecordActions((1..31).toList()) { _, _ -> "Walk 08:00" }
    check(repeated.shortcuts.distinct().size == 31)
    check(repeated.shortcuts.last() == "31. Walk 08:00")
    println("Record accessibility checks passed for 0-33, 100, 512 and 10,000 entries")
}
