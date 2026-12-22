package com.multiapp.ui

import android.os.Build
import android.view.WindowManager
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import com.multiapp.data.Store

/*
 * Pages and sheets that lie over the app (second check 18): with „Durchsichtig“ on they must not show the page
 * behind through their text. „Milchglas“ (default): the page behind is blurred. „Deckend“, or a phone that can't blur: solid.
 */

/** „Milchglas“ is on and the phone can blur what is behind a window (Android 12+, not in battery saver). */
@Composable
private fun frosted(): Boolean {
    val l = Store.look
    if (!l.seeThrough || !l.frost || Build.VERSION.SDK_INT < 31) return false
    return LocalContext.current.getSystemService(WindowManager::class.java)?.isCrossWindowBlurEnabled == true
}

/** Blurs what is behind the dialog window this is called in. */
@Composable
private fun BlurBehind() {
    if (Build.VERSION.SDK_INT < 31) return
    val win = generateSequence(LocalView.current.parent) { it.parent }.filterIsInstance<DialogWindowProvider>().firstOrNull()?.window
        ?: (LocalView.current as? DialogWindowProvider)?.window ?: return
    val radius = (28 * LocalContext.current.resources.displayMetrics.density).toInt()
    SideEffect {
        val a = win.attributes
        if (a.blurBehindRadius != radius) {
            win.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            a.blurBehindRadius = radius
            win.attributes = a
        }
    }
}

/** The colour of a full-screen page in a dialog window; call it inside the Dialog. */
@Composable
fun overPage(base: Color = MaterialTheme.colorScheme.background): Color {
    if (!frosted()) return base.copy(alpha = 1f)
    BlurBehind()
    return base.copy(alpha = .8f)
}

/** The app's bottom sheet: as Material's, never half see-through over the list behind it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState = rememberModalBottomSheetState(),
    shape: Shape = BottomSheetDefaults.ExpandedShape,
    /** the page behind stays clearly visible, for settings whose effect shows there at once */
    showBehind: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val frost = frosted() && !showBehind
    ModalBottomSheet(onDismissRequest = onDismissRequest, modifier = modifier, sheetState = sheetState, shape = shape,
        scrimColor = if (showBehind) Color.Black.copy(alpha = .18f) else BottomSheetDefaults.ScrimColor,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = if (frost) .82f else 1f)) {
        if (frost) BlurBehind()
        content()
    }
}
