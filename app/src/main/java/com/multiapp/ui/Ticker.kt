package com.multiapp.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay

/**
 * One shared ticker for live times and progress bars (picked 7A): the current time every [ms] milliseconds, but only
 * while the screen is visible (lifecycle STARTED or more) and [running] is true. Paused players, the app in the
 * background or a switched-off screen cost nothing.
 */
@Composable
fun rememberTicker(ms: Long, running: Boolean = true): Long {
    val owner = LocalLifecycleOwner.current
    var tick by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(owner, ms, running) {
        tick = System.currentTimeMillis()
        if (!running) return@LaunchedEffect
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) { tick = System.currentTimeMillis(); delay(ms) }
        }
    }
    return tick
}
