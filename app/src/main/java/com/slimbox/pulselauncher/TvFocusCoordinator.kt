package com.slimbox.pulselauncher

import androidx.compose.ui.focus.FocusRequester

/**
 * Centralizes safe D-pad focus requests.
 * A requester can be temporarily detached while Compose changes pages or dialogs.
 */
internal object TvFocusCoordinator {
    fun request(requester: FocusRequester): Boolean =
        runCatching {
            requester.requestFocus()
            true
        }.getOrDefault(false)

    fun restore(preferred: FocusRequester, fallback: FocusRequester): Boolean =
        request(preferred) || request(fallback)
}
