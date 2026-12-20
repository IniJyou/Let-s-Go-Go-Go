package app.letsgogogo

import android.graphics.Color.colorToHSV
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

private val patternColors = linkedMapOf(
    0xffa388ff.toInt() to R.string.mood_twilight,
    0xffff8fb6.toInt() to R.string.mood_blossom,
    0xff469dff.toInt() to R.string.mood_ocean,
    0xff48d9b2.toInt() to R.string.mood_mint,
    0xffff864c.toInt() to R.string.mood_sunset,
    0xffffd353.toInt() to R.string.mood_sun
)

internal fun moodPatternName(rgb: Int?): String = when (rgb) {
    null -> appText(R.string.mood_follow)
    else -> appText(patternColors[rgb] ?: R.string.custom)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MoodPatternSheet(close: () -> Unit) {
    // Keep the draft local until Save. Hue is retained when saturation or brightness reaches zero.
    var chosen by rememberSaveable { mutableStateOf(DisplayOptions.moodPatternColor) }
    var custom by rememberSaveable { mutableStateOf(false) }
    var hsv by rememberSaveable { mutableStateOf(FloatArray(3)) }
    val preview = if (custom) Color.hsv(hsv[0], hsv[1], hsv[2]).toArgb() else chosen
    ModalBottomSheet(
        onDismissRequest = close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp), dragHandle = null,
        containerColor = CanvasGray
    ) {
        DetailBar(appText(R.string.mood_pattern), close, appText(R.string.save), cancel = true) {
            DisplayOptions.chooseMoodPattern(preview)
            close()
        }
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp, 4.dp, 16.dp, 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color(0xff4a3459),
                Color(0xff833d58))), DashboardCard).padding(6.dp), contentAlignment = Alignment.Center) {
                MoodOrb(3, Modifier.size(148.dp), moving = true, patternColor = preview)
            }
            DetailCard {
                Choice(appText(R.string.mood_follow), preview == null, Modifier.fillMaxWidth(), Sky) {
                    chosen = null
                    custom = false
                }
                if (custom) {
                    MoodColorPicker(hsv) { channel, value -> hsv = hsv.copyOf().also { it[channel] = value } }
                    TextButton({
                        chosen = preview
                        custom = false
                    }, Modifier.fillMaxWidth()) {
                        Text(appText(R.string.mood_back_to_palette), color = Sky)
                    }
                } else {
                    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        patternColors.entries.chunked(3).forEach { row ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                for ((rgb, name) in row) {
                                    val active = rgb == chosen
                                    Column(Modifier.weight(1f).pressSelect(active, Role.RadioButton) { chosen = rgb }
                                        .padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Box(Modifier.size(38.dp).border(2.dp, if (active) Ink else Color.Transparent, CircleShape)
                                            .padding(4.dp).background(Color(rgb), CircleShape))
                                        Text(appText(name), color = if (active) Ink else Muted, textAlign = TextAlign.Center,
                                            fontSize = 13.sp, lineHeight = 17.sp,
                                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal)
                                    }
                                }
                            }
                        }
                    }
                    HorizontalDivider(color = Hairline)
                    val fixed = chosen
                    Row(Modifier.fillMaxWidth().pressClick {
                        hsv = FloatArray(3).also { colorToHSV(fixed ?: moodColor(3).toArgb(), it) }
                        custom = true
                    }.heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        val customColor = fixed?.takeUnless { it in patternColors }
                        if (customColor != null) {
                            Box(Modifier.size(23.dp).background(Color(customColor), CircleShape).border(1.dp, Hairline, CircleShape))
                        }
                        Text(appText(R.string.custom), Modifier.weight(1f), fontSize = 16.sp)
                        if (customColor != null) Text(hexColor(customColor), color = Muted, fontSize = 14.sp)
                        DashboardChevron()
                    }
                }
            }
            Text(appText(R.string.mood_pattern_scope), Modifier.padding(horizontal = 4.dp),
                fontSize = 13.sp, lineHeight = 19.sp, color = Muted)
        }
    }
}

private fun hexColor(rgb: Int) = String.format(Locale.ROOT, "#%06X", rgb and 0xffffff)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MoodColorPicker(hsv: FloatArray, change: (Int, Float) -> Unit) {
    val (hue, saturation, brightness) = hsv
    val color = Color.hsv(hue, saturation, brightness)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(appText(R.string.custom), Modifier.weight(1f), fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
        Text(hexColor(color.toArgb()), color = Muted, fontSize = 14.sp)
    }
    val labels = listOf(R.string.mood_hue, R.string.mood_saturation, R.string.mood_brightness)
    labels.forEachIndexed { index, id ->
        val label = appText(id)
        val gradient = when (index) {
            0 -> (0..6).map { Color.hsv(60f * it, 1f, 1f) }
            1 -> listOf(Color.hsv(hue, 0f, brightness), Color.hsv(hue, 1f, brightness))
            else -> listOf(Color.Black, Color.hsv(hue, saturation, 1f))
        }
        Column {
            Text(label, fontSize = 13.sp, color = Muted)
            Slider(hsv[index], { change(index, it) },
                Modifier.fillMaxWidth().semantics { contentDescription = label },
                interactionSource = remember { MutableInteractionSource() },
                valueRange = if (index == 0) 0f..360f else 0f..1f,
                thumb = {
                    Box(Modifier.size(26.dp).shadow(3.dp, CircleShape).background(Color.White, CircleShape)
                        .padding(4.dp).background(color, CircleShape))
                },
                track = {
                    Box(Modifier.fillMaxWidth().height(14.dp).background(Brush.horizontalGradient(gradient), CircleShape)
                        .border(.5.dp, Hairline, CircleShape))
                })
        }
    }
}
