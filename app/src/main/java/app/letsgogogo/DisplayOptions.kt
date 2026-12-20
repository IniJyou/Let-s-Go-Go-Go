package app.letsgogogo

import android.app.Application
import android.content.SharedPreferences
import android.content.res.Configuration
import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.runtime.*
import androidx.core.content.edit
import java.util.Locale

class FitnessApp : Application() {
    override fun onCreate() {
        super.onCreate()
        DisplayOptions.initialize(this)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        DisplayOptions.updateSystem(newConfig)
    }
}

internal enum class Appearance(@StringRes val label: Int) {
    SYSTEM(R.string.system), LIGHT(R.string.light), DARK(R.string.dark)
}

// Keep UI and the workout notification on the same language without restarting an active session.
internal object DisplayOptions {
    private lateinit var preferences: SharedPreferences
    private lateinit var chinese: Resources
    private lateinit var english: Resources
    private var night by mutableStateOf(false)
    var appearance by mutableStateOf(Appearance.SYSTEM)
        private set
    var useEnglish by mutableStateOf(false)
        private set
    private var moodWords by mutableStateOf<List<String>>(emptyList())
    private lateinit var vocabulary: MoodVocabulary
    var moodPatternColor by mutableStateOf<Int?>(null)
        private set

    val locale get() = if (useEnglish) Locale.ENGLISH else Locale.SIMPLIFIED_CHINESE
    val dark get() = when (appearance) {
        Appearance.SYSTEM -> night
        Appearance.LIGHT -> false
        Appearance.DARK -> true
    }
    val resources get() = if (useEnglish) english else chinese
    fun chineseText(@StringRes id: Int) = chinese.getString(id)

    fun initialize(app: Application) {
        preferences = app.getSharedPreferences("display", Application.MODE_PRIVATE)
        appearance = Appearance.entries.find { it.name == preferences.getString("appearance", null) }
            ?: Appearance.SYSTEM
        useEnglish = preferences.getBoolean("english", false)
        moodWords = preferences.getString("moodWords", null).orEmpty().lines().filter(::validMoodWord)
        moodPatternColor = if (preferences.contains("moodPatternColor")) preferences.getInt("moodPatternColor", 0) else null
        fun localized(language: Locale) = app.createConfigurationContext(
            Configuration().apply { setLocale(language) }
        ).resources
        chinese = localized(Locale.SIMPLIFIED_CHINESE)
        english = localized(Locale.ENGLISH)
        vocabulary = MoodVocabulary(moodPresetIds.map { chinese.getString(it) to english.getString(it) })
        updateSystem(app.resources.configuration)
    }

    fun updateSystem(config: Configuration) {
        night = config.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    }

    fun chooseAppearance(choice: Appearance) {
        appearance = choice
        preferences.edit { putString("appearance", choice.name) }
    }

    fun chooseEnglish(enabled: Boolean) {
        useEnglish = enabled
        preferences.edit { putBoolean("english", enabled) }
    }

    fun duplicateMoodWord(word: String) = vocabulary.duplicate(word, moodWords, useEnglish)

    fun visibleMoodWords() = vocabulary.visibleCustom(moodWords, useEnglish)

    fun addMoodWord(input: String): Boolean {
        val word = input.trim()
        if (!validMoodWord(word) || duplicateMoodWord(word) != null) return false
        updateWords(moodWords + word)
        return true
    }

    fun removeMoodWord(word: String) = updateWords(moodWords - word)

    // Labels are single-line. Keep insertion order stable across launches.
    private fun updateWords(words: List<String>) {
        moodWords = words
        preferences.edit { putString("moodWords", words.joinToString("\n")) }
    }

    fun chooseMoodPattern(color: Int?) {
        moodPatternColor = color
        preferences.edit {
            if (color == null) remove("moodPatternColor") else putInt("moodPatternColor", color)
        }
    }
}

internal val darkUi get() = DisplayOptions.dark
internal fun appText(@StringRes id: Int) = DisplayOptions.resources.getString(id)
internal fun appText(@StringRes id: Int, vararg args: Any) = DisplayOptions.resources.getString(id, *args)
internal fun baseText(@StringRes id: Int) = DisplayOptions.chineseText(id)

// Room v5 stores the built-in mood labels in Chinese. Preserve that format across language changes.
internal val moodScaleIds = listOf(R.string.very_low, R.string.low, R.string.neutral, R.string.good, R.string.great)
internal val moodPresetIds = listOf(R.string.calm, R.string.focused, R.string.fulfilled,
    R.string.content, R.string.tired, R.string.anxious)
private val moodIds = moodScaleIds + moodPresetIds
// The stored label is self-contained, even if the custom word has since been deleted.
private const val CUSTOM_MOOD = "custom:"
internal fun customMood(word: String) = CUSTOM_MOOD + word
internal val Mood.displayLabel get() = if (label.startsWith(CUSTOM_MOOD)) label.removePrefix(CUSTOM_MOOD)
    else moodIds.find { baseText(it) == label }?.let { appText(it) } ?: label

internal val PlanItem.displayTitle get() = when {
    kind == PlanKind.SPORT && sport != null -> sport.title
    kind == PlanKind.SLEEP && title == baseText(R.string.sleep_plan) -> appText(R.string.sleep_plan)
    else -> title
}
