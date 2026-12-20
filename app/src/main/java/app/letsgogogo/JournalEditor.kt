package app.letsgogogo

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.graphics.*
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.text.input.KeyboardType
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JournalEditor(
    kind: LogType, today: LocalDate, journal: Journal, back: () -> Unit,
    openedOn: LocalDate, save: (LogValue) -> Unit
) {
    val mood = kind == LogType.MOOD
    ModalBottomSheet(
        onDismissRequest = back, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp), dragHandle = null,
        containerColor = if (mood) Color(0xff4a3459) else CanvasGray
    ) {
        if (mood) MoodForm(back, save) else {
            Box(Modifier.padding(top = 10.dp).align(Alignment.CenterHorizontally)
                .size(38.dp, 4.dp).background(Hairline, CircleShape))
            when (kind) {
                LogType.WATER -> {
                    var ml by rememberSaveable { mutableStateOf("250") }
                    val amount = ml.toIntOrNull() ?: 0
                    DetailBar(kind.title, back, appText(R.string.save), enabled = amount > 0, cancel = true) {
                        save(LogValue.Water(amount))
                    }
                    JournalBody {
                        DetailCard {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                WaterGlass(amount / 500f, Modifier.size(92.dp))
                                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                                    Text(appText(R.string.logged_today), color = Muted, fontSize = 13.sp)
                                    DashboardNumber(journal.water.toString(), "mL", 30)
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(150, 250, 500).forEach { size ->
                                    Choice("$size mL", amount == size, Modifier.weight(1f), Sky) { ml = size.toString() }
                                }
                            }
                            FormField(appText(R.string.amount), ml, { ml = it.filter(Char::isDigit).take(4) },
                                unit = "mL", type = KeyboardType.Number, invalid = ml.isNotEmpty() && amount == 0)
                        }
                    }
                }
                LogType.WEIGHT -> {
                    var kg by rememberSaveable { mutableStateOf("") }
                    val previous = journal.weights.firstOrNull()?.cm
                    var height by rememberSaveable { mutableStateOf(previous?.takeIf(::validHeightCm)?.toString().orEmpty()) }
                    val number = journalNumber(kg)?.takeIf(::validWeightKg)
                    val cm = journalNumber(height)?.takeIf(::validHeightCm)
                    val suggestion = suggestedHeightCm(height)
                    DetailBar(kind.title, back, appText(R.string.save), enabled = number != null && (height.isEmpty() || cm != null),
                        cancel = true) { number?.let { save(LogValue.Weight(it, cm)) } }
                    JournalBody {
                        DetailCard {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TopicIcon(Topic.BODY, 20.dp)
                                Text(appText(R.string.date), Modifier.weight(1f).padding(start = 8.dp), fontSize = 15.sp)
                                Text(today.format(DateTimeFormatter.ofPattern(appText(R.string.date_long), DisplayOptions.locale)),
                                    color = Muted, fontSize = 14.sp)
                            }
                            HorizontalDivider(color = Hairline, thickness = .5.dp)
                            DecimalField(appText(R.string.weight), kg, "kg", number == null) { kg = it }
                            if (kg.isNotEmpty() && number == null) ValidationNote(appText(R.string.journal_weight_range))
                            DecimalField(appText(R.string.height_optional), height, "cm", cm == null) { height = it }
                            when {
                                suggestion != null -> {
                                    ValidationNote(appText(R.string.journal_meter_hint, height, suggestion))
                                    ActionPill(appText(R.string.journal_convert_cm, suggestion),
                                        { height = suggestion.toString() }, Modifier.fillMaxWidth(), primary = false)
                                }
                                height.isNotEmpty() && cm == null -> ValidationNote(appText(R.string.journal_height_range))
                                height.isEmpty() && previous != null && !validHeightCm(previous) ->
                                    Text(appText(R.string.journal_height_skipped), color = Muted, fontSize = 13.sp)
                            }
                            number?.let { journalBmi(it, cm) }?.let { bmi ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("BMI", Modifier.weight(1f), color = Muted, fontSize = 15.sp)
                                    DashboardNumber(decimal(bmi), size = 25, color = Purple)
                                }
                            }
                        }
                        Text(appText(R.string.view_saved_entries_in_today_and), Modifier.padding(horizontal = 5.dp),
                            color = Muted, fontSize = 13.sp)
                    }
                }
                LogType.SLEEP -> {
                    val now by produceState(LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES), today) {
                        while (true) {
                            val clock = LocalDateTime.now()
                            value = clock.truncatedTo(ChronoUnit.MINUTES)
                            delay((60 - clock.second) * 1000L - clock.nano / 1_000_000)
                        }
                    }
                    val night = journal.night?.takeIf { it.day == openedOn.toString() }
                    var bed by rememberSaveable(openedOn) { mutableIntStateOf(night?.bed ?: 23 * 60) }
                    var wake by rememberSaveable(openedOn) { mutableIntStateOf(night?.wake ?: initialWakeMinute(now)) }
                    val issue = sleepLogIssue(openedOn, bed, wake, now)
                    DetailBar(kind.title, back, if (night == null) appText(R.string.save) else appText(R.string.update),
                        enabled = issue == null, cancel = true) { save(LogValue.Rest(bed, wake)) }
                    JournalBody {
                        Column(Modifier.padding(horizontal = 5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            val date = openedOn.format(DateTimeFormatter.ofPattern(appText(R.string.date_long), DisplayOptions.locale))
                            Text(appText(R.string.journal_wake_day, date), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            if (issue != null) ValidationNote(issue.message())
                            else Text(appText(R.string.enter_last_night_s_bedtime_and),
                                color = Muted, fontSize = 13.sp, lineHeight = 19.sp)
                        }
                        SleepClock(bed, wake, { bed = it }, { wake = it }, actual = true)
                    }
                }
                LogType.MOOD -> Unit
            }
        }
    }
}

internal fun SleepLogIssue.message(): String = appText(when (this) {
    SleepLogIssue.DAY_CHANGED -> R.string.journal_day_changed
    SleepLogIssue.INVALID_TIME -> R.string.enter_a_valid_time
    SleepLogIssue.SAME_TIME -> R.string.bedtime_and_wake_time_must_differ
    SleepLogIssue.FUTURE_WAKE -> R.string.journal_future_wake
})

@Composable
private fun ValidationNote(message: String) {
    Text(message, Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        color = DeepCoral, fontSize = 13.sp, lineHeight = 19.sp)
}

@Composable
private fun JournalBody(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
        .padding(16.dp, 5.dp, 16.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
}

@Composable
private fun DecimalField(label: String, value: String, unit: String, invalid: Boolean, change: (String) -> Unit) {
    // Keep malformed input visible. Discarding the last digit could turn 1750 into a valid 175.
    FormField(label, value, { change(it.replace(',', '.')) }, unit = unit, type = KeyboardType.Decimal,
        accent = Purple, invalid = value.isNotEmpty() && invalid)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MoodForm(back: () -> Unit, save: (LogValue) -> Unit) {
    var level by rememberSaveable { mutableIntStateOf(3) }
    val levelId = moodScaleIds[level]
    var selection by rememberSaveable { mutableStateOf("") }
    val shade by animateColorAsState(lerp(moodColor(level), Color(0xff842e54), .57f), tween(500), label = "氛围")
    Column(Modifier.fillMaxWidth().fillMaxHeight(.96f)
        .background(Brush.verticalGradient(listOf(Color(0xff4a3459), lerp(shade, Color(0xff51294f), .45f), shade)))
        .padding(bottom = 18.dp)) {
        DetailBar(appText(R.string.log_mood_alt), back, cancel = true, light = true)
        MoodBody(level, { level = it }, appText(levelId), selection, { selection = it }, Modifier.weight(1f))
        ActionPill(appText(R.string.save_mood), {
            save(LogValue.Feeling(selection.ifEmpty { baseText(levelId) }, level))
        }, Modifier.padding(horizontal = 24.dp).fillMaxWidth(), white = true)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MoodBody(
    level: Int, setLevel: (Int) -> Unit, levelName: String,
    selection: String, select: (String) -> Unit, modifier: Modifier
) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val height = maxHeight
        val orb = (height - 388.dp).coerceIn(132.dp, 254.dp)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).heightIn(min = height)
            .padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(appText(R.string.how_do_you_feel), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Text(appText(R.string.move_the_slider_then_choose_a), fontSize = 13.sp, color = Color.White.copy(.82f))
            }
            MoodOrb(level, Modifier.size(orb), moving = true, patternColor = DisplayOptions.moodPatternColor)
            Column(Modifier.padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(levelName, fontSize = 25.sp, fontWeight = FontWeight.Bold, color = Color.White)
                val touch = remember { MutableInteractionSource() }
                Slider(value = level.toFloat(), onValueChange = { setLevel(it.roundToInt()) },
                    valueRange = 0f..4f, steps = 3, interactionSource = touch,
                    thumb = {
                        Box(Modifier.size(28.dp).shadow(5.dp, CircleShape).background(Color.White, CircleShape))
                    },
                    track = {
                        Box(Modifier.fillMaxWidth().height(6.dp).background(Color.White.copy(.28f), CircleShape))
                    })
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    listOf(appText(R.string.very_low), appText(R.string.neutral), appText(R.string.great)).forEach { Text(it, color = Color.White, fontSize = 12.sp) }
                }
            }
            MoodWords(selection, select)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun MoodWords(selection: String, select: (String) -> Unit) {
    val presets = moodPresetIds.map { appText(it) }
    val custom = DisplayOptions.visibleMoodWords()
    var adding by rememberSaveable { mutableStateOf(false) }
    var removing by rememberSaveable { mutableStateOf<String?>(null) }
    Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FlowRow(Modifier.fillMaxWidth(), maxItemsInEachRow = 3,
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(7.dp)) {
            (presets + custom).forEachIndexed { index, word ->
                val personal = index >= presets.size
                val value = if (personal) customMood(word) else baseText(moodPresetIds[index])
                val active = selection == value
                val toggle = { select(if (active) "" else value) }
                val action = if (personal) {
                    Modifier.border(1.dp, Color.White.copy(.55f), CircleShape).semantics { selected = active }
                        .combinedClickable(role = Role.RadioButton, onClick = toggle,
                            onLongClickLabel = appText(R.string.mood_remove_word), onLongClick = { removing = word })
                } else Modifier.pressSelect(active, Role.RadioButton, toggle)
                Box(Modifier.widthIn(min = 86.dp).heightIn(min = 42.dp).clip(CircleShape)
                    .background(Color.White.copy(if (active) 1f else .17f)).then(action)
                    .padding(horizontal = 11.dp, vertical = 7.dp), contentAlignment = Alignment.Center) {
                    Text(word, color = if (active) Color.Black else Color.White, fontSize = 14.sp)
                }
            }
            Box(Modifier.heightIn(min = 42.dp).border(1.dp, Color.White.copy(.60f), CircleShape)
                .pressClick { adding = true }.padding(horizontal = 16.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center) {
                Text(appText(R.string.mood_add_word), color = Color.White, fontSize = 14.sp)
            }
        }
        if (custom.isNotEmpty()) {
            Text(appText(R.string.mood_word_hold), fontSize = 12.sp, color = Color.White.copy(.82f))
        }
    }
    if (adding) {
        var input by rememberSaveable { mutableStateOf("") }
        val word = input.trim()
        val duplicate = DisplayOptions.duplicateMoodWord(word)
        val valid = validMoodWord(word) && duplicate == null
        DetailDialog(appText(R.string.mood_new_word), appText(R.string.add_alt),
            cancel = { adding = false }, enabled = valid, confirm = {
                if (DisplayOptions.addMoodWord(word)) {
                    select(customMood(word))
                    adding = false
                }
            }) {
            FormField(appText(R.string.mood_word), input, { input = it }, stacked = true,
                hint = appText(R.string.mood_word_hint), invalid = input.isNotEmpty() && !valid)
            Text(if (duplicate == null) appText(R.string.mood_word_limit) else appText(R.string.mood_duplicate, duplicate),
                color = if (input.isNotEmpty() && !valid) DeepCoral else Muted, fontSize = 13.sp)
        }
    }
    removing?.let { word ->
        Confirm(appText(R.string.mood_confirm_remove, word), appText(R.string.mood_keep_history),
            appText(R.string.delete), { removing = null }) {
            DisplayOptions.removeMoodWord(word)
            if (selection == customMood(word)) select("")
            removing = null
        }
    }
}
