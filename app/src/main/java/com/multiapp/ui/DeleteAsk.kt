package com.multiapp.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.multiapp.data.Store

/**
 * „Vor dem Löschen fragen“ (second check 22): the same everywhere for what only goes into the Papierkorb.
 * 0 = never (default, there is „Rückgängig“), 1 = from 10 things on, 2 = always. „Endgültig löschen“ always asks and doesn't use this.
 */
object DeleteAsk {
    const val MANY = 10
    internal var open by mutableStateOf<Pair<Int, () -> Unit>?>(null)

    fun needed(count: Int, mode: Int = Store.prefs.askDelete): Boolean = when (mode) { 0 -> false; 1 -> count >= MANY; else -> true }

    /** Runs [ok] at once, or after the question. */
    fun run(count: Int, ok: () -> Unit) { if (needed(count)) open = count to ok else ok() }
}

/** The question, shown by the app's root. */
@Composable
fun DeleteAskHost() {
    val (n, ok) = DeleteAsk.open ?: return
    ConfirmDialog("In den Papierkorb?", if (n == 1) "1 Element wird in den Papierkorb gelegt. Du kannst es dort wiederherstellen."
        else "${anz(n, "Element")} ${wird(n)} in den Papierkorb gelegt. Du kannst sie dort wiederherstellen.", "Papierkorb",
        { DeleteAsk.open = null }) { DeleteAsk.open = null; ok() }
}
