package app.letsgogogo

internal fun validMoodWord(word: String) = word.isNotBlank() && word.codePointCount(0, word.length) <= 8 &&
    word.none { it.isISOControl() }

// Each pair is one built-in choice in Chinese and English. A duplicate warning
// names the button in the current language, even when the user typed its alias.
internal class MoodVocabulary(private val presets: List<Pair<String, String>>) {
    fun duplicate(input: String, custom: List<String>, english: Boolean): String? {
        val word = input.trim()
        val preset = presets.find { (zh, en) -> zh.equals(word, true) || en.equals(word, true) }
        if (preset != null) return if (english) preset.second else preset.first
        return custom.firstOrNull { it.equals(word, ignoreCase = true) }
    }

    // An older version could save "Calm" on a Chinese screen. Only suppress the
    // duplicate chip where the translation collides. Keep the original in storage.
    fun visibleCustom(custom: List<String>, english: Boolean): List<String> {
        val seen = sortedSetOf(String.CASE_INSENSITIVE_ORDER)
        presets.forEach { seen.add(if (english) it.second else it.first) }
        return custom.filter { seen.add(it) }
    }
}
