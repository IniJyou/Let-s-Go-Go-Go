package app.letsgogogo

fun main() {
    val labels = listOf("平静" to "Calm", "专注" to "Focused", "充实" to "Fulfilled",
        "满足" to "Content", "疲惫" to "Tired", "焦虑" to "Anxious")
    val vocabulary = MoodVocabulary(labels)
    for ((zh, en) in labels) {
        for (input in listOf(zh, en, en.uppercase(), "  ${en.lowercase()}  ")) {
            check(vocabulary.duplicate(input, emptyList(), english = false) == zh)
            check(vocabulary.duplicate(input, emptyList(), english = true) == en)
        }
    }
    val saved = listOf("Calm", "Inspired", "专注", "inspired")
    check(vocabulary.visibleCustom(saved, false) == listOf("Calm", "Inspired"))
    check(vocabulary.visibleCustom(saved, true) == listOf("Inspired", "专注"))
    check(vocabulary.duplicate(" INSPIRED ", saved, true) == "Inspired")
    check(vocabulary.duplicate("放松", saved, false) == null)
    check(saved == listOf("Calm", "Inspired", "专注", "inspired"))
    check(validMoodWord("🙂".repeat(8)) && !validMoodWord("🙂".repeat(9)))
    check(!validMoodWord("   ") && !validMoodWord("a\nb"))
    println("Bilingual mood presets, legacy words, duplicate labels and input limits passed")
}
