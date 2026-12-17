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
import androidx.compose.ui.graphics.*
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.window.Dialog

@Composable
internal fun DetailBar(
    title: String, back: () -> Unit, action: String? = null, enabled: Boolean = true,
    cancel: Boolean = false, light: Boolean = false, submit: () -> Unit = {}
) {
    val tint = if (light) Color.White else Sky
    Box(Modifier.fillMaxWidth().heightIn(min = 54.dp).padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center) {
        Text(title, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = if (light) Color.White else Ink)
        TextButton(back, Modifier.align(Alignment.CenterStart), contentPadding = PaddingValues(6.dp)) {
            if (!cancel) LineIcon(Symbol.BACK, tint, Modifier.size(17.dp))
            Text(if (cancel) appText(R.string.cancel) else appText(R.string.back), color = tint, fontSize = 16.sp)
        }
        if (action != null) TextButton(submit, Modifier.align(Alignment.CenterEnd), enabled = enabled,
            contentPadding = PaddingValues(6.dp)) {
            Text(action, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = if (enabled) tint else Muted.copy(.48f))
        }
    }
}

@Composable
internal fun DetailBody(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())
        .padding(DashboardInset, 6.dp, DashboardInset, 28.dp),
        verticalArrangement = Arrangement.spacedBy(DashboardGap), content = content)
}

@Composable
internal fun DetailCard(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().dashboardCard().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
}

@Composable
internal fun ActionPill(label: String, onClick: () -> Unit, modifier: Modifier = Modifier,
                        primary: Boolean = true, enabled: Boolean = true, white: Boolean = false) {
    val fill = when {
        !enabled -> SolidColor(Subtle)
        white -> SolidColor(Color.White)
        primary -> ActivityGradient
        else -> SolidColor(CanvasGray)
    }
    Box(modifier.heightIn(min = 48.dp).clickable(null, PressScale(.96f), enabled = enabled,
        role = Role.Button, onClick = onClick).background(fill, CircleShape).padding(10.dp),
        contentAlignment = Alignment.Center) {
        Text(label, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, textAlign = TextAlign.Center,
            color = if (!enabled) Muted else if (white) Color.Black else if (!primary) Ink else Color.White)
    }
}

@Composable
internal fun Choice(label: String, active: Boolean, modifier: Modifier, color: Color = Coral, pick: () -> Unit) {
    Box(modifier.heightIn(min = 42.dp).pressSelect(active, Role.RadioButton, pick)
        .padding(vertical = 3.dp).background(if (active) color.copy(.13f) else CanvasGray, CircleShape)
        .padding(horizontal = 3.dp, vertical = 7.dp), contentAlignment = Alignment.Center) {
        Text(label, fontSize = 13.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            color = if (active) color else Muted, letterSpacing = 0.sp, textAlign = TextAlign.Center)
    }
}

// Keep label and unit visible while editing. Tapping the whole row focuses the input.
@Composable
internal fun FormField(
    label: String, value: String, change: (String) -> Unit, modifier: Modifier = Modifier,
    unit: String = "", hint: String = appText(R.string.enter), type: KeyboardType = KeyboardType.Text,
    accent: Color = Sky, invalid: Boolean = false, stacked: Boolean = false
) {
    var focused by remember { mutableStateOf(false) }
    val numeric = type != KeyboardType.Text
    val shape = RoundedCornerShape(14.dp)
    val textColor = if (invalid) DeepCoral else if (numeric) accent else Ink
    BasicTextField(value, change, modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }
        .semantics { contentDescription = label + if (unit.isEmpty()) "" else " $unit" }
        .background(InputSurface, shape)
        .border(1.dp, if (invalid) DeepCoral else if (focused) accent.copy(.65f) else Color.Transparent, shape)
        .padding(horizontal = 13.dp, vertical = 10.dp),
        singleLine = true, cursorBrush = SolidColor(accent), keyboardOptions = KeyboardOptions(keyboardType = type),
        textStyle = TextStyle(color = textColor, fontWeight = if (numeric) FontWeight.Bold else FontWeight.Medium,
            fontSize = if (numeric) 20.sp else 16.sp, fontFeatureSettings = "tnum",
            textAlign = if (stacked) TextAlign.Start else TextAlign.End)) { input ->
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (stacked) Text(label, fontSize = 12.sp, lineHeight = 16.sp, color = Muted)
            Row(Modifier.fillMaxWidth().heightIn(min = 30.dp), verticalAlignment = Alignment.CenterVertically) {
                if (!stacked) Text(label, Modifier.padding(end = 8.dp), color = Ink, fontSize = 15.sp)
                Box(Modifier.weight(1f), contentAlignment = if (stacked) Alignment.CenterStart else Alignment.CenterEnd) {
                    if (value.isEmpty()) Text(hint, fontSize = 14.sp, color = DashboardSecondary)
                    input()
                }
                if (unit.isNotEmpty()) Text(unit, Modifier.padding(start = 6.dp), fontSize = 14.sp, color = Muted)
            }
        }
    }
}

@Composable
internal fun TimeFields(hours: String, minutes: String, setHours: (String) -> Unit, setMinutes: (String) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FormField(appText(R.string.hour_00_23), hours, { setHours(it.filter(Char::isDigit).take(2)) }, Modifier.weight(1f),
            hint = "00", type = KeyboardType.Number, stacked = true, invalid = hours.toIntOrNull() !in 0..23)
        FormField(appText(R.string.min_00_59), minutes, { setMinutes(it.filter(Char::isDigit).take(2)) }, Modifier.weight(1f),
            hint = "00", type = KeyboardType.Number, stacked = true, invalid = minutes.toIntOrNull() !in 0..59)
    }
}

@Composable
internal fun DetailDialog(
    title: String, action: String, cancel: () -> Unit, confirm: () -> Unit, enabled: Boolean = true,
    destructive: Boolean = false, showCancel: Boolean = true, content: @Composable ColumnScope.() -> Unit
) {
    Dialog(onDismissRequest = cancel) {
        Column(Modifier.fillMaxWidth().clip(DashboardCard).background(CardSurface)
            .verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.fillMaxWidth().padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 18.sp, textAlign = TextAlign.Center)
                content()
            }
            HorizontalDivider(thickness = .5.dp, color = Hairline)
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (showCancel) {
                    TextButton(cancel, Modifier.weight(1f).heightIn(min = 51.dp)) {
                        Text(appText(R.string.cancel), color = Sky, fontSize = 16.sp)
                    }
                    Box(Modifier.size(1.dp, 30.dp).background(Hairline))
                }
                TextButton(confirm, Modifier.weight(1f).heightIn(min = 51.dp), enabled = enabled) {
                    Text(action, color = if (!enabled) Muted.copy(.4f) else if (destructive) Coral else Sky,
                        fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
