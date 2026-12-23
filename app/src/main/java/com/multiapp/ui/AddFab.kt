package com.multiapp.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties

/** One kind of new thing in the + fan-out (e.g. "Checkliste"). */
class AddKind(val icon: ImageVector, val label: String, val onClick: () -> Unit)

/**
 * The one + button of the app (picked 1A): wide, 56 dp, + and a word ("Aufgabe", "Termin", "Wecker" …),
 * primaryContainer, the same corners everywhere.
 */
@Composable
fun AddFab(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, open: Boolean = false) {
    ExtendedFloatingActionButton(
        onClick = onClick,
        // Material hides the text of this button from TalkBack, so the icon says it
        icon = { Icon(if (open) Icons.Rounded.Close else Icons.Rounded.Add, if (open) "Schließen" else label, Modifier.size(24.dp)) },
        text = { Text(label, maxLines = 1, style = MaterialTheme.typography.labelLarge) }, // fits: one word, the button grows
        shape = rs(16),
        containerColor = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = modifier.height(56.dp),
    )
}

/**
 * + for areas with several kinds of new things (Notizen, Dateien, Tresor): a tap fans out pills above the button
 * over a dim scrim; tapping outside, the button again or back closes them.
 */
@Composable
fun AddFabMenu(label: String, kinds: List<AddKind>, open: Boolean, onOpen: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    AddFab(label, { onOpen(!open) }, modifier, open = false)
    if (!open) return
    Popup(popupPositionProvider = FullWindow, onDismissRequest = { onOpen(false) }, properties = PopupProperties(focusable = true)) {
        val none = remember { MutableInteractionSource() }
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.32f)).clickable(none, null) { onOpen(false) }) {
            Column(
                Modifier.align(Alignment.BottomEnd).systemBarsPadding().padding(16.dp),
                horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val shown = remember { androidx.compose.animation.core.MutableTransitionState(false).apply { targetState = true } }
                AnimatedVisibility(visibleState = shown, modifier = Modifier.weight(1f, fill = false), enter = fadeIn() + slideInVertically { it / 4 }, exit = fadeOut() + slideOutVertically { it / 4 }) {
                    // landscape or split screen: more kinds than fit, they scroll (starting at the button)
                    Column(Modifier.verticalScroll(rememberScrollState(Int.MAX_VALUE)), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        kinds.forEach { k ->
                            Surface(
                                onClick = { onOpen(false); k.onClick() },
                                shape = rs(24), color = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Row(Modifier.padding(horizontal = 18.dp).height(48.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(k.icon, null, Modifier.size(20.dp)); Spacer(Modifier.width(10.dp))
                                    Text(k.label, maxLines = 1, style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }
                AddFab(label, { onOpen(false) }, open = true)
            }
        }
    }
}

/** Places a popup over the whole window, for the scrim behind the + fan-out. */
private object FullWindow : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize) = IntOffset.Zero
}
