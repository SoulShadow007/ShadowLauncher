package com.slimbox.pulselauncher

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Top-level destinations; presentation remains owned by their screen composables. */
enum class Screen { HOME, ALL_APPS, SETTINGS, ZEN }

/**
 * Единственная точка изменения активного раздела приложения.
 * UI не должен напрямую менять состояние маршрута из разных composable-веток.
 */
@Stable
class LauncherNavigationState(initial: Screen = Screen.HOME) {
    var current by mutableStateOf(initial)
        private set

    fun navigate(destination: Screen) {
        if (current != destination) current = destination
    }

    fun returnHome() {
        navigate(Screen.HOME)
    }
}
