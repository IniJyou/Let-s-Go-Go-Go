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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.text.input.KeyboardType
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JournalEditor(kind: LogType, today: LocalDate, journal: Journal, back: () -> Unit, save: (LogValue) -> Unit) {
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
                    var height by rememberSaveable { mutableStateOf(journal.weights.firstOrNull()?.cm?.toString().orEmpty()) }
                    val number = kg.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 }
                    val cm = height.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 }
                    DetailBar(kind.title, back, appText(R.string.save), enabled = number != null && (height.isBlank() || cm != null),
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
                            DecimalField(appText(R.string.height_optional), height, "cm", cm == null) { height = it }
                            if (number != null && cm != null) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("BMI", Modifier.weight(1f), color = Muted, fontSize = 15.sp)
                                    DashboardNumber(decimal(number * 10000.0 / (cm * cm)), size = 25, color = Purple)
                                }
                            }
                        }
                        Text(appText(R.string.view_saved_entries_in_today_and), Modifier.padding(horizontal = 5.dp),
                            color = Muted, fontSize = 13.sp)
                    }
                }
                LogType.SLEEP -> {
                    var bed by rememberSaveable { mutableIntStateOf(journal.night?.bed ?: 23*60) }
                    var wake by rememberSaveable { mutableIntStateOf(journal.night?.wake ?: 7*60) }
                    DetailBar(kind.title, back, if (journal.night == null) appText(R.string.save) else appText(R.string.update),
                        enabled = bed != wake, cancel = true) { save(LogValue.Rest(bed, wake)) }
                    JournalBody {
                        Text(appText(R.string.enter_last_night_s_bedtime_and),
                            Modifier.padding(horizontal = 5.dp), color = Muted, fontSize = 13.sp, lineHeight = 19.sp)
                        SleepClock(bed, wake, { bed = it }, { wake = it }, actual = true)
                    }
                }
                LogType.MOOD -> Unit
            }
        }
    }
}

@Composable
private fun JournalBody(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
        .padding(16.dp, 5.dp, 16.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
}

@Composable
private fun DecimalField(label: String, value: String, unit: String, invalid: Boolean, change: (String) -> Unit) {
    FormField(label, value, { raw ->
        val normalized = raw.replace(',', '.')
        if (normalized.matches(Regex("[0-9]{0,3}([.][0-9]{0,2})?"))) change(normalized)
    }, unit = unit, type = KeyboardType.Decimal, accent = Purple, invalid = value.isNotEmpty() && invalid)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MoodForm(back: () -> Unit, save: (LogValue) -> Unit) {
    var level by rememberSaveable { mutableIntStateOf(3) }
    val names = listOf(appText(R.string.very_low), appText(R.string.low), appText(R.string.calm), appText(R.string.good), appText(R.string.great))
    val words = listOf(appText(R.string.calm), appText(R.string.focused), appText(R.string.fulfilled), appText(R.string.content), appText(R.string.tired), appText(R.string.anxious))
    var selected by rememberSaveable { mutableStateOf("") }
    val shade by animateColorAsState(lerp(moodColor(level), Color(0xff842e54), .57f), tween(500), label = "氛围")
    BoxWithConstraints(Modifier.fillMaxWidth().fillMaxHeight(.96f)
        .background(Brush.verticalGradient(listOf(Color(0xff4a3459), lerp(shade, Color(0xff51294f), .45f), shade)))) {
        val height = maxHeight
        val orb = (height - 484.dp).coerceIn(132.dp, 254.dp)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).heightIn(min = height)
            .padding(bottom = 18.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween) {
            DetailBar(appText(R.string.log_mood_alt), back, cancel = true, light = true)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(appText(R.string.how_do_you_feel), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Text(appText(R.string.move_the_slider_then_choose_a), fontSize = 13.sp, color = Color.White.copy(.82f))
            }
            MoodOrb(level, Modifier.size(orb), moving = true)
            Column(Modifier.padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(names[level], fontSize = 25.sp, fontWeight = FontWeight.Bold, color = Color.White)
                val touch = remember { MutableInteractionSource() }
                Slider(value = level.toFloat(), onValueChange = { level = it.roundToInt() },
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
            Column(Modifier.padding(horizontal = 24.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                words.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { word ->
                            val active = selected == word
                            Box(Modifier.weight(1f).heightIn(min = 40.dp)
                                .pressSelect(active, Role.RadioButton) { selected = if (active) "" else word }
                                .background(Color.White.copy(if (active) 1f else .17f), CircleShape),
                                contentAlignment = Alignment.Center) {
                                Text(word, color = if (active) Color.Black else Color.White, fontSize = 14.sp)
                            }
                        }
                    }
                }
            }
            ActionPill(appText(R.string.save_mood), { save(LogValue.Feeling(storedMood(selected.ifEmpty { names[level] }), level)) },
                Modifier.padding(horizontal = 24.dp).fillMaxWidth(), white = true)
        }
    }
}
