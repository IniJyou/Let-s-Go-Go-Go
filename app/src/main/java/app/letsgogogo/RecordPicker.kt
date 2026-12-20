package app.letsgogogo

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Semantics only. Keep the dial and GPS timeline's physical hit tests intact.
@Composable
internal fun <T> Modifier.recordAccessibility(
    records: List<T>, title: String, key: (T) -> Any, label: (Int, T) -> String,
    firstAction: String? = null, select: (T) -> Unit
): Modifier {
    if (records.isEmpty()) return this
    val actions = RecordActions(records, label)
    if (!actions.needsPicker) return semantics {
        if (firstAction != null) onClick(firstAction) { select(records.first()); true }
        customActions = actions.shortcuts.mapIndexed { index, name ->
            CustomAccessibilityAction(name) { select(records[index]); true }
        }
    }

    var open by remember { mutableStateOf(false) }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(title) },
            text = {
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 360.dp)) {
                    itemsIndexed(actions.entries, key = { _, item -> key(item) }) { index, item ->
                        Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).pressClick {
                            open = false
                            select(item)
                        }.padding(vertical = 10.dp), contentAlignment = Alignment.CenterStart) {
                            Text(actions.label(index), color = Ink, fontSize = 15.sp, lineHeight = 21.sp)
                        }
                    }
                }
            },
            confirmButton = { TextButton({ open = false }) { Text(appText(R.string.cancel)) } }
        )
    }
    val show = { open = true; true }
    return semantics {
        onClick(title, show)
        customActions = listOf(CustomAccessibilityAction(title, show))
    }
}
