package app.letsgogogo

// Compose UI 1.7 rejects a custom action count >= its 32 action IDs.
// Keep every entry available to the picker, including those beyond the limit.
internal const val RECORD_PICKER_THRESHOLD = 32

internal class RecordActions<T>(
    val entries: List<T>,
    private val describe: (Int, T) -> String
) {
    val needsPicker = entries.size >= RECORD_PICKER_THRESHOLD

    // TalkBack identifies custom actions by label. Two identically named plans
    // at the same time must still select distinct records.
    val shortcuts = if (needsPicker) emptyList() else entries.mapIndexed(describe).let { labels ->
        if (labels.distinct().size == labels.size) labels
        else labels.mapIndexed { index, text -> "${index + 1}. $text" }
    }

    fun label(index: Int) = describe(index, entries[index])
}
