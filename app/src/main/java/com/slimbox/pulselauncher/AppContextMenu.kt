package com.slimbox.pulselauncher

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class MenuSource { HOME_CAROUSEL, APP_LIBRARY }

data class AppItem(
    val packageName: String,
    val label: String,
    val icon: androidx.compose.ui.graphics.ImageBitmap,
    val isSystemApp: Boolean,
    val isFavorite: Boolean,
    val isHidden: Boolean,
    val installedApp: InstalledApp
)

/**
 * Unified Android TV / pointer activation.
 * D-pad center is handled before clickable semantics, so one press can never
 * dispatch both a long action and the normal click.
 */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.tvLongClickable(
    onClick: () -> Unit,
    onLongClick: (fromKeyHold: Boolean) -> Unit
): Modifier = composed {
    val scope = rememberCoroutineScope()
    val latestClick by rememberUpdatedState(onClick)
    val latestLongClick by rememberUpdatedState(onLongClick)
    var keyPressed by remember { mutableStateOf(false) }
    var longPressTriggered by remember { mutableStateOf(false) }
    var longPressJob by remember { mutableStateOf<Job?>(null) }
    val interactionSource = remember { MutableInteractionSource() }
    val pointerPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (keyPressed || pointerPressed) 0.96f else 1f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 520f),
        label = "tvPressScale"
    )

    DisposableEffect(Unit) {
        onDispose { longPressJob?.cancel() }
    }

    this
        .graphicsLayer { scaleX = pressScale; scaleY = pressScale }
        .onFocusChanged { state ->
            if (!state.isFocused && keyPressed) {
                longPressJob?.cancel()
                longPressJob = null
                keyPressed = false
            }
        }
        .onPreviewKeyEvent { event ->
            val centerKey = event.key == Key.DirectionCenter ||
                event.key == Key.Enter ||
                event.key == Key.NumPadEnter

            when {
                event.key == Key.Menu -> {
                    if (event.type == KeyEventType.KeyDown) {
                        longPressJob?.cancel()
                        longPressJob = null
                        keyPressed = false
                        longPressTriggered = false
                        // MENU key doesn't need OK KeyUp suppression inside the dialog.
                        latestLongClick(false)
                    }
                    true
                }
                centerKey && event.type == KeyEventType.KeyDown -> {
                    if (!keyPressed) {
                        keyPressed = true
                        longPressTriggered = false
                        longPressJob?.cancel()
                        longPressJob = scope.launch {
                            delay(500L)
                            if (keyPressed && !longPressTriggered) {
                                longPressTriggered = true
                                latestLongClick(true)
                            }
                        }
                    }
                    true
                }
                centerKey && event.type == KeyEventType.KeyUp -> {
                    if (keyPressed || longPressTriggered) {
                        longPressJob?.cancel()
                        longPressJob = null
                        keyPressed = false
                        if (!longPressTriggered) latestClick()
                        longPressTriggered = false
                    }
                    true
                }
                event.type == KeyEventType.KeyDown && keyPressed -> {
                    longPressJob?.cancel()
                    longPressJob = null
                    keyPressed = false
                    longPressTriggered = false
                    false
                }
                else -> false
            }
        }
        .pointerInput(Unit) {
            detectTapGestures(
                onPress = { offset ->
                    val press = PressInteraction.Press(offset)
                    interactionSource.emit(press)
                    val released = tryAwaitRelease()
                    interactionSource.emit(
                        if (released) PressInteraction.Release(press) else PressInteraction.Cancel(press)
                    )
                },
                onTap = { latestClick() },
                onLongPress = { latestLongClick(false) }
            )
        }
}

@Composable
fun AppContextMenuDialog(
    app: AppItem,
    source: MenuSource,
    accent: Color,
    previewChannelName: String = "Не выбран",
    onCyclePreviewChannel: (() -> Unit)? = null,
    onManagePreviewChannels: (() -> Unit)? = null,
    onOpen: () -> Unit,
    onToggleFavorite: () -> Unit,
    onMove: () -> Unit,
    onAppInfo: () -> Unit,
    onHide: () -> Unit,
    onUninstall: () -> Unit,
    onDismiss: () -> Unit,
    suppressOpeningKeyUp: Boolean = false
) {
    var suppressInitialKeyUp by remember(app.packageName, source) {
        mutableStateOf(suppressOpeningKeyUp)
    }
    val visibleState = remember(app.packageName, source) {
        MutableTransitionState(false).apply { targetState = true }
    }
    val actions = buildList {
        add(MenuAction("Открыть", "▶", false, onOpen))
        if (source == MenuSource.HOME_CAROUSEL) {
            if (onCyclePreviewChannel != null) {
                add(MenuAction("Канал: $previewChannelName", "▤", false, onCyclePreviewChannel))
            }
            if (onManagePreviewChannels != null) {
                add(MenuAction("Управление каналами", "☷", false, onManagePreviewChannels))
            }
            add(MenuAction("Переместить плитку", "↔", false, onMove))
            add(MenuAction("Убрать с главного экрана", "−", false, onToggleFavorite))
        } else {
            add(
                MenuAction(
                    if (app.isFavorite) "Убрать с главного экрана" else "Добавить на главный экран",
                    if (app.isFavorite) "−" else "＋",
                    false,
                    onToggleFavorite
                )
            )
        }
        add(MenuAction("О приложении", "ⓘ", false, onAppInfo))
        add(
            MenuAction(
                if (app.isHidden) "Показать в библиотеке" else "Скрыть",
                if (app.isHidden) "◉" else "⊘",
                false,
                onHide
            )
        )
        if (!app.isSystemApp) add(MenuAction("Удалить приложение", "×", true, onUninstall))
    }
    val requesters = remember(app.packageName, source, actions.size) {
        List(actions.size) { FocusRequester() }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        Box(
            Modifier.fillMaxSize()
                .onPreviewKeyEvent { event ->
                    val centerKey = event.key == Key.DirectionCenter ||
                        event.key == Key.Enter || event.key == Key.NumPadEnter
                    when {
                        event.key == Key.Back || event.key == Key.Escape -> {
                            if (event.type == KeyEventType.KeyDown) onDismiss()
                            true
                        }
                        suppressInitialKeyUp && centerKey && event.type == KeyEventType.KeyUp -> {
                            suppressInitialKeyUp = false
                            true
                        }
                        else -> false
                    }
                }
                .background(Color.Black.copy(alpha = 0.62f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                ),
            contentAlignment = Alignment.Center
        ) {
            AnimatedVisibility(
                visibleState = visibleState,
                enter = fadeIn(tween(160)) + scaleIn(initialScale = 0.94f, animationSpec = tween(180))
            ) {
                Column(
                    Modifier.width(430.dp)
                        .shadow(28.dp, RoundedCornerShape(22.dp))
                        .clip(RoundedCornerShape(22.dp))
                        .background(Color(0xF21A1F28))
                        .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(22.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            bitmap = app.icon,
                            contentDescription = app.label,
                            modifier = Modifier.size(54.dp).clip(RoundedCornerShape(13.dp))
                        )
                        Column(Modifier.weight(1f).padding(start = 13.dp)) {
                            Text(
                                app.label,
                                color = Color.White,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                app.packageName,
                                color = Color(0xFF929AA7),
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(Modifier.height(3.dp))
                    actions.forEachIndexed { index, action ->
                        ContextMenuActionRow(
                            action = action,
                            accent = if (action.destructive) Color(0xFFFF7777) else accent,
                            requester = requesters[index],
                            onUp = { requesters[(index - 1 + requesters.size) % requesters.size].requestFocus() },
                            onDown = { requesters[(index + 1) % requesters.size].requestFocus() },
                            onClick = action.onClick
                        )
                    }
                }
            }
        }
    }

    LaunchedEffect(app.packageName, source) {
        delay(80L)
        runCatching { requesters.firstOrNull()?.requestFocus() }
    }
}

private data class MenuAction(
    val label: String,
    val symbol: String,
    val destructive: Boolean,
    val onClick: () -> Unit
)

@Composable
private fun ContextMenuActionRow(
    action: MenuAction,
    accent: Color,
    requester: FocusRequester,
    onUp: () -> Unit,
    onDown: () -> Unit,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(12.dp)
    val scale by animateFloatAsState(
        targetValue = if (focused) 1.025f else 1f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f),
        label = "contextMenuFocusScale"
    )
    Row(
        Modifier.fillMaxWidth()
            .height(46.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .focusRequester(requester)
            .onFocusChanged { focused = it.isFocused }
            .clip(shape)
            .background(if (focused) accent.copy(alpha = 0.17f) else Color.White.copy(alpha = 0.045f))
            .border(if (focused) 1.6.dp else 1.dp, if (focused) accent else Color.White.copy(alpha = 0.09f), shape)
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown) {
                    when (event.key) {
                        Key.DirectionUp -> { onUp(); true }
                        Key.DirectionDown -> { onDown(); true }
                        Key.DirectionLeft, Key.DirectionRight -> true
                        else -> false
                    }
                } else false
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(action.symbol, color = accent, fontSize = 18.sp, modifier = Modifier.width(32.dp))
        Text(action.label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        if (focused) {
            Spacer(Modifier.weight(1f))
            Text("›", color = accent, fontSize = 19.sp)
        }
    }
}

@androidx.compose.ui.tooling.preview.Preview(showBackground = true, widthDp = 520, heightDp = 620)
@Composable
private fun AppContextMenuDialogPreview() {
    val icon = remember { androidx.compose.ui.graphics.ImageBitmap(96, 96) }
    val demo = remember {
        val app = InstalledApp(
            label = "YouTube",
            packageName = "com.google.android.youtube.tv",
            icon = icon,
            banner = null,
            dominantColor = Color(0xFFD6BD83),
            isSystemApp = false,
            bannerBg = Color(0xFF252D38)
        )
        AppItem(app.packageName, app.label, app.icon, app.isSystemApp, true, false, app)
    }
    AppContextMenuDialog(
        app = demo,
        source = MenuSource.APP_LIBRARY,
        accent = Color(0xFFD6BD83),
        onOpen = {},
        onToggleFavorite = {},
        onMove = {},
        onAppInfo = {},
        onHide = {},
        onUninstall = {},
        onDismiss = {}
    )
}