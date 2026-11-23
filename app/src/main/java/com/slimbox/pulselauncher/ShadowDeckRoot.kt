package com.slimbox.pulselauncher

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyEvent
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.os.SystemClock

private enum class ShadowDeckDestination(val title: String) {
    HOME("Главная"),
    APPS("Приложения"),
    SETTINGS("Настройки")
}

private val DeckBackground = Color(0xFF090B10)
private val DeckSurface = Color(0xFF171C26)
private val DeckSurfaceFocused = Color(0xFF263448)
private val DeckText = Color(0xFFF4F6FA)
private val DeckMuted = Color(0xFF9AA6B7)
private val DeckAccent = Color(0xFF69B7FF)

/**
 * New navigation shell. Kept intentionally small: no theme engine, preview provider,
 * background player or legacy focus requesters are mounted in this root.
 */
@Composable
fun ShadowDeckRoot(homeTick: Int) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("gedyhome_slimbox_ru", android.content.Context.MODE_PRIVATE) }
    val initialFocus = remember { FocusRequester() }

    var destination by remember { mutableStateOf(ShadowDeckDestination.HOME) }
    var apps by remember { mutableStateOf<List<InstalledApp>>(emptyList()) }
    var pinnedPackages by remember { mutableStateOf(loadPinned(prefs)) }
    var loading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        initialFocus.requestFocus()
    }

    LaunchedEffect(homeTick) {
        loading = true
        loadError = false
        try {
            apps = scanDeviceApps(context, DeckAccent)
            pinnedPackages = loadPinned(prefs)
        } catch (_: Exception) {
            loadError = true
        } finally {
            loading = false
        }
    }

    val pinnedApps = remember(apps, pinnedPackages) {
        pinnedPackages.mapNotNull { pkg -> apps.firstOrNull { it.packageName == pkg } }
    }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(DeckBackground)
            .padding(horizontal = 48.dp, vertical = 34.dp)
    ) {
        Column(modifier = Modifier.width(220.dp).fillMaxSize()) {
            Text(
                text = "SHADOWDECK",
                color = DeckText,
                fontSize = 23.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp
            )
            Spacer(Modifier.height(42.dp))
            ShadowDeckDestination.entries.forEachIndexed { index, item ->
                DeckNavItem(
                    title = item.title,
                    selected = destination == item,
                    modifier = if (index == 0) Modifier.focusRequester(initialFocus) else Modifier,
                    onClick = { destination = item }
                )
                Spacer(Modifier.height(10.dp))
            }
            Spacer(Modifier.weight(1f))
            Text("Новая архитектура · этап 1", color = DeckMuted, fontSize = 12.sp)
        }

        Column(
            modifier = Modifier.fillMaxSize().padding(start = 42.dp, top = 8.dp)
        ) {
            when (destination) {
                ShadowDeckDestination.HOME -> {
                    Text("Ваше пространство", color = DeckText, fontSize = 34.sp, fontWeight = FontWeight.SemiBold)
                    Text("Быстрый доступ к любимым приложениям", color = DeckMuted, fontSize = 16.sp, modifier = Modifier.padding(top = 8.dp, bottom = 30.dp))
                    when {
                        loading -> LoadingState()
                        loadError -> EmptyState("Не удалось загрузить список приложений")
                        pinnedApps.isEmpty() -> EmptyState("Пока нет избранных приложений. Откройте раздел «Приложения».")
                        else -> AppGrid(
                            apps = pinnedApps,
                            pinnedPackages = pinnedPackages.toSet(),
                            onLaunch = { launchPackage(context, it.packageName) },
                            onTogglePin = { app ->
                                val updated = pinnedPackages.filterNot { it == app.packageName }
                                savePinned(prefs, updated)
                                pinnedPackages = updated
                            }
                        )
                    }
                }
                ShadowDeckDestination.APPS -> {
                    Text("Приложения", color = DeckText, fontSize = 34.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        if (loading) "Сканируем установленные приложения…" else "${apps.size} приложений на устройстве · удерживайте OK, чтобы добавить в избранное",
                        color = DeckMuted, fontSize = 15.sp,
                        modifier = Modifier.padding(top = 8.dp, bottom = 24.dp)
                    )
                    when {
                        loading -> LoadingState()
                        loadError -> EmptyState("Не удалось получить список приложений")
                        apps.isEmpty() -> EmptyState("На устройстве не найдено приложений для запуска")
                        else -> AppGrid(
                            apps = apps,
                            pinnedPackages = pinnedPackages.toSet(),
                            onLaunch = { launchPackage(context, it.packageName) },
                            onTogglePin = { app ->
                                val updated = if (app.packageName in pinnedPackages) {
                                    pinnedPackages.filterNot { it == app.packageName }
                                } else {
                                    pinnedPackages + app.packageName
                                }
                                savePinned(prefs, updated)
                                pinnedPackages = updated
                            }
                        )
                    }
                }
                ShadowDeckDestination.SETTINGS -> {
                    Text("Настройки", color = DeckText, fontSize = 34.sp, fontWeight = FontWeight.SemiBold)
                    Text("Основа ShadowDeck", color = DeckMuted, fontSize = 16.sp, modifier = Modifier.padding(top = 8.dp, bottom = 26.dp))
                    Column(
                        modifier = Modifier.fillMaxWidth()
                            .background(DeckSurface, RoundedCornerShape(18.dp))
                            .padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Стабильная оболочка", color = DeckText, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Сейчас создаётся базовая навигация и каталог приложений. Старые темы, предпросмотры и настройки будут подключаться отдельными модулями после проверки D-pad.",
                            color = DeckMuted,
                            fontSize = 15.sp,
                            lineHeight = 22.sp
                        )
                        Text("Существующие настройки и данные не сбрасываются.", color = DeckAccent, fontSize = 14.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun DeckNavItem(
    title: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp)
            .onFocusChanged { focused = it.isFocused }
            .background(
                color = when {
                    focused -> DeckSurfaceFocused
                    selected -> DeckSurface
                    else -> Color.Transparent
                },
                shape = RoundedCornerShape(14.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(
            title,
            color = if (focused || selected) DeckText else DeckMuted,
            fontSize = 16.sp,
            fontWeight = if (selected || focused) FontWeight.SemiBold else FontWeight.Normal
        )
    }
}

@Composable
private fun AppGrid(
    apps: List<InstalledApp>,
    pinnedPackages: Set<String>,
    onLaunch: (InstalledApp) -> Unit,
    onTogglePin: (InstalledApp) -> Unit
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 168.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp, end = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        items(apps, key = { it.packageName }) { app ->
            DeckAppCard(
                app = app,
                pinned = app.packageName in pinnedPackages,
                onClick = { onLaunch(app) },
                onLongClick = { onTogglePin(app) }
            )
        }
    }
}

@Composable
private fun DeckAppCard(
    app: InstalledApp,
    pinned: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    var centerDownAt by remember { mutableStateOf(0L) }
    var longPressHandled by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(140.dp)
            .onFocusChanged { focused = it.isFocused }
            .background(
                if (focused) DeckSurfaceFocused else DeckSurface,
                RoundedCornerShape(16.dp)
            )
            .focusable()
            .onKeyEvent { event ->
                if (event.key != Key.DirectionCenter && event.key != Key.Enter && event.key != Key.NumPadEnter) {
                    false
                } else {
                    when (event.type) {
                        KeyEventType.KeyDown -> {
                            if (centerDownAt == 0L) {
                                centerDownAt = SystemClock.elapsedRealtime()
                                longPressHandled = false
                            }
                            val heldFor = SystemClock.elapsedRealtime() - centerDownAt
                            if (!longPressHandled && heldFor >= 550L) {
                                longPressHandled = true
                                onLongClick()
                            }
                            true
                        }
                        KeyEventType.KeyUp -> {
                            val heldFor = if (centerDownAt == 0L) 0L else SystemClock.elapsedRealtime() - centerDownAt
                            if (!longPressHandled && heldFor >= 550L) {
                                onLongClick()
                            } else if (!longPressHandled) {
                                onClick()
                            }
                            centerDownAt = 0L
                            longPressHandled = false
                            true
                        }
                        else -> false
                    }
                }
            }
            .padding(14.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Image(
                bitmap = app.icon,
                contentDescription = null,
                modifier = Modifier.size(54.dp)
            )
            Spacer(Modifier.height(9.dp))
            Text(
                app.label,
                color = DeckText,
                fontSize = 14.sp,
                fontWeight = if (focused) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (pinned) {
            Text(
                "★",
                color = DeckAccent,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 1.dp, end = 2.dp)
            )
        }
    }
}

@Composable
private fun LoadingState() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = DeckAccent)
    }
}

@Composable
private fun EmptyState(message: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(message, color = DeckMuted, fontSize = 16.sp)
    }
}
