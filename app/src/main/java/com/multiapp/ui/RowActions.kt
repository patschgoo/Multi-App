package com.multiapp.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics

/**
 * TalkBack reads a whole list row at once and offers its actions in the actions menu (picked look 16A, like Aufgaben):
 * „Einkauf, Milch, Brot, Eier, 14:02. Aktionen: Anheften, Teilen, Löschen“. Pairs of label and action; a null action is left out.
 */
fun Modifier.rowActions(vararg actions: Pair<String, (() -> Any?)?>): Modifier = this.semantics(mergeDescendants = true) {
    customActions = actions.mapNotNull { (label, act) -> act?.let { a -> CustomAccessibilityAction(label) { a(); true } } }
}
