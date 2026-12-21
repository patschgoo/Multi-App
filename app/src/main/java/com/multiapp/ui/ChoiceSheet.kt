package com.multiapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** One row of a [ChoiceSheet]. [header] starts a new group above the row; [sub] is a grey second line. */
class Choice<T>(val value: T, val label: String, val icon: ImageVector? = null, val sub: String? = null, val header: String? = null)

/** A row under the choices that does something else, e.g. „Neue Gruppe …“. */
class ChoiceAction(val label: String, val icon: ImageVector, val onClick: () -> Unit)

/**
 * The one way to pick from a list (picked 5A): a sheet from the bottom with big rows, the chosen one tinted with a ✓.
 * A tap applies and closes. Dialogs stay only for questions (Löschen?) and for typing.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> ChoiceSheet(
    title: String,
    options: List<Choice<T>>,
    selected: T?,
    onDismiss: () -> Unit,
    actions: List<ChoiceAction> = emptyList(),
    onPick: (T) -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = options.size > 7),
        shape = rs(28)) {
        ChoiceBody(title, options, { it == selected }, actions = actions, onDismiss = onDismiss) { onPick(it); onDismiss() }
    }
}

/**
 * The same sheet for picking several: ✓ toggles, „Fertig“ applies. [actions] work like in [ChoiceSheet]; values that
 * come into [selected] later (e.g. a just-made „Neues Regal …“) get ticked without losing the other ticks.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> MultiChoiceSheet(
    title: String,
    options: List<Choice<T>>,
    selected: Set<T>,
    onDismiss: () -> Unit,
    actions: List<ChoiceAction> = emptyList(),
    onDone: (Set<T>) -> Unit,
) {
    var picked by remember { mutableStateOf(selected) }
    val before = remember { arrayOf(selected) }
    LaunchedEffect(selected) {
        if (selected != before[0]) { picked = picked + (selected - before[0]); before[0] = selected }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = options.size > 7), shape = rs(28)) {
        ChoiceBody(title, options, { it in picked }, multi = true, actions = actions, onDismiss = onDismiss) { v -> picked = if (v in picked) picked - v else picked + v }
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onDismiss) { Text("Abbrechen") }
            Spacer(Modifier.width(8.dp))
            Button(onClick = { onDone(picked); onDismiss() }) { Text("Fertig") }
        }
        Spacer(Modifier.navigationBarsPadding())
    }
}

@Composable
private fun <T> ChoiceBody(
    title: String,
    options: List<Choice<T>>,
    isOn: (T) -> Boolean,
    multi: Boolean = false,
    actions: List<ChoiceAction> = emptyList(),
    onDismiss: () -> Unit,
    onTap: (T) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp).semantics { heading() })
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = if (multi) 0.dp else 16.dp)) {
        options.forEach { o ->
            o.header?.let { h ->
                Text(h, style = MaterialTheme.typography.labelLarge, color = cs.primary,
                    modifier = Modifier.padding(start = 24.dp, top = 14.dp, bottom = 4.dp).semantics { heading() })
            }
            val on = isOn(o.value)
            val click = if (multi) Modifier.toggleable(on, role = Role.Checkbox) { onTap(o.value) }
                else Modifier.selectable(on, role = Role.RadioButton) { onTap(o.value) }
            Row(Modifier.padding(horizontal = 12.dp).fillMaxWidth().heightIn(min = 52.dp).clip(rs(12))
                .then(if (on) Modifier.background(cs.secondaryContainer) else Modifier).then(click)
                .padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (o.icon != null) {
                    Icon(o.icon, null, Modifier.size(24.dp), tint = if (on) cs.onSecondaryContainer else cs.onSurfaceVariant)
                    Spacer(Modifier.width(16.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(o.label, style = MaterialTheme.typography.bodyLarge, color = if (on) cs.onSecondaryContainer else cs.onSurface,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    o.sub?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                }
                Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                    if (on) Icon(Icons.Rounded.Check, null, tint = cs.primary)
                }
            }
        }
        actions.forEach { a ->
            Row(Modifier.padding(horizontal = 12.dp).fillMaxWidth().heightIn(min = 52.dp).clip(rs(12))
                .clickable { a.onClick() }.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(a.icon, null, Modifier.size(24.dp), tint = cs.primary)
                Spacer(Modifier.width(16.dp))
                Text(a.label, style = MaterialTheme.typography.bodyLarge, color = cs.primary)
            }
        }
    }
}
