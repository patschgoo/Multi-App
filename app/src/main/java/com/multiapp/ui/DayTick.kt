package com.multiapp.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

/** "Today" as state: changes at midnight and when the app comes back after the day changed (picked 15A). */
object DayTick {
    var day by mutableStateOf(LocalDate.now())
        private set

    fun check() { val d = LocalDate.now(); if (d != day) day = d }
}

/** The current day; a screen that reads it is drawn again at midnight and on resume when the date changed. */
@Composable
fun rememberToday(): LocalDate {
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) DayTick.check() }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    val day = DayTick.day
    LaunchedEffect(day) {
        DayTick.check()
        while (true) {
            val next = LocalDate.now().plusDays(1).atStartOfDay()
            delay(Duration.between(LocalDateTime.now(), next).toMillis().coerceAtLeast(0) + 1_000)
            DayTick.check()
        }
    }
    return day
}
