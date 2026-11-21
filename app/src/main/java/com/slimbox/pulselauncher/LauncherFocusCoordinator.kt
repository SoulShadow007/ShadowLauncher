package com.slimbox.pulselauncher

import androidx.compose.runtime.Stable
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusRequester

/**
 * Единственный владелец долгоживущих целей фокуса лаунчера.
 *
 * Requester-ы представляют зоны экрана. Для LazyList они перепривязываются к
 * первому видимому элементу, чтобы цель всегда оставалась в Compose-дереве после прокрутки.
 */
@Stable
class LauncherFocusCoordinator {
    val homeEntry = FocusRequester()
    val homeNavEntry = FocusRequester()
    val previewEntry = FocusRequester()
    val recentEntry = FocusRequester()
    val appsEntry = FocusRequester()
    val settingsEntry = FocusRequester()

    // Внутренний D-pad-граф Reelo Cinema.
    val reeloHeaderApps = FocusRequester()
    val reeloSecondaryAction = FocusRequester()
    val reeloSectionPicker = FocusRequester()
    val reeloShelf = FocusRequester()

    /**
     * Вызывается после композиции целевого экрана. Ожидание кадра заменяет
     * произвольные задержки и не зависит от скорости конкретной приставки.
     */
    suspend fun requestInitialFocus(destination: Screen, hasInstalledApps: Boolean) {
        withFrameNanos { }
        when (destination) {
            Screen.HOME -> homeEntry.requestFocus()
            Screen.ALL_APPS -> if (hasInstalledApps) appsEntry.requestFocus()
            else -> Unit
        }
    }

    suspend fun requestSettingsFocus() {
        withFrameNanos { }
        settingsEntry.requestFocus()
    }
}
