package com.slimbox.pulselauncher

/**
 * Snapshot of the modal/navigation state relevant to one BACK press.
 * Keeping the priority order outside the composable makes it deterministic
 * and independently testable.
 */
internal data class LauncherBackState(
    val homeHintVisible: Boolean,
    val tokenDialogVisible: Boolean,
    val updateVisible: Boolean,
    val nameDialogVisible: Boolean,
    val pickerVisible: Boolean,
    val cityPickerVisible: Boolean,
    val weatherVisible: Boolean,
    val previewSettingsVisible: Boolean,
    val appMenuVisible: Boolean,
    val settingsVisible: Boolean,
    val currentScreen: Screen
)

internal data class LauncherBackActions(
    val dismissHomeHint: () -> Unit,
    val dismissTokenDialog: () -> Unit,
    val dismissUpdate: () -> Unit,
    val dismissNameDialog: () -> Unit,
    val dismissPicker: () -> Unit,
    val dismissCityPicker: () -> Unit,
    val dismissWeather: () -> Unit,
    val dismissPreviewSettings: () -> Unit,
    val dismissAppMenu: () -> Unit,
    val dismissSettings: () -> Unit,
    val returnHome: () -> Unit,
    val preserveHomeFocus: () -> Unit
)

/**
 * Single BACK priority chain shared by Android's BackHandler and TV KEYCODE_BACK.
 * Modal dismissal always wins over navigation; HOME never steals focus from a
 * scrolled/virtualized item.
 */
internal object LauncherBackDispatcher {
    fun dispatch(state: LauncherBackState, actions: LauncherBackActions) {
        when {
            state.homeHintVisible -> actions.dismissHomeHint()
            state.tokenDialogVisible -> actions.dismissTokenDialog()
            state.updateVisible -> actions.dismissUpdate()
            state.nameDialogVisible -> actions.dismissNameDialog()
            state.pickerVisible -> actions.dismissPicker()
            state.cityPickerVisible -> actions.dismissCityPicker()
            state.weatherVisible -> actions.dismissWeather()
            state.previewSettingsVisible -> actions.dismissPreviewSettings()
            state.appMenuVisible -> actions.dismissAppMenu()
            state.settingsVisible -> actions.dismissSettings()
            state.currentScreen != Screen.HOME -> actions.returnHome()
            else -> actions.preserveHomeFocus()
        }
    }
}
