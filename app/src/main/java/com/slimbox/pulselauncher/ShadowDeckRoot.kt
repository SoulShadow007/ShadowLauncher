package com.slimbox.pulselauncher

import android.os.SystemClock
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class ShadowDeckDestination(val title: String, val symbol: String) {
    HOME("Главная", "⌂"),
    APPS("Приложения", "▦"),
    SETTINGS("Настройки", "⚙")
}

private val DeckBackground = Color(0xFF080B12)
private val DeckSurface = Color(0xFF141B28)
private val DeckSurfaceAlt = Color(0xFF1A2434)
private val DeckText = Color(0xFFF4F7FC)
private val DeckMuted = Color(0xFF91A0B5)
private val DeckAccent = Color(0xFF78B9FF)
private val DeckLine = Color(0x24FFFFFF)

/**
 * ShadowDeck visual pass 1. Navigation remains deliberately isolated from legacy
 * preview/theme code; artwork and decorative layers never participate in focus logic.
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

    LaunchedEffect(Unit) { initialFocus.requestFocus() }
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
    val dateLabel = remember { SimpleDateFormat("EEEE, d MMMM", Locale("ru")).format(Date()).replaceFirstChar { it.uppercase() } }

    Row(
        modifier = Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF101A2A), DeckBackground, Color(0xFF07090E))))
            .padding(start = 42.dp, end = 42.dp, top = 30.dp, bottom = 28.dp)
    ) {
        Column(modifier = Modifier.width(214.dp).fillMaxSize()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(42.dp).clip(RoundedCornerShape(13.dp))
                        .background(Brush.linearGradient(listOf(DeckAccent, Color(0xFF526DFF)))),
                    contentAlignment = Alignment.Center
                ) {
                    Text("S", color = Color(0xFF07101D), fontSize = 25.sp, fontWeight = FontWeight.Black)
                }
                Spacer(Modifier.width(11.dp))
                Column {
                    Text("SHADOW", color = DeckText, fontSize = 17.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                    Text("DECK", color = DeckAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 4.sp)
                }
            }
            Spacer(Modifier.height(52.dp))
            Text("МЕНЮ", color = DeckMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp, modifier = Modifier.padding(start = 15.dp, bottom = 13.dp))
            ShadowDeckDestination.entries.forEachIndexed { index, item ->
                DeckNavItem(
                    item = item,
                    selected = destination == item,
                    modifier = if (index == 0) Modifier.focusRequester(initialFocus) else Modifier,
                    onClick = { destination = item }
                )
                Spacer(Modifier.height(8.dp))
            }
            Spacer(Modifier.weight(1f))
            Box(Modifier.fillMaxWidth().height(1.dp).background(DeckLine))
            Spacer(Modifier.height(16.dp))
            Text("SHADOWDECK", color = DeckMuted, fontSize = 10.sp, letterSpacing = 1.4.sp)
            Text("ТВ-ОБОЛОЧКА", color = DeckMuted.copy(alpha = .55f), fontSize = 9.sp, letterSpacing = 1.2.sp, modifier = Modifier.padding(top = 4.dp))
        }

        Column(modifier = Modifier.fillMaxSize().padding(start = 38.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 26.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(dateLabel, color = DeckMuted, fontSize = 13.sp)
                    Text(
                        when (destination) {
                            ShadowDeckDestination.HOME -> "Всё под рукой"
                            ShadowDeckDestination.APPS -> "Ваша библиотека"
                            ShadowDeckDestination.SETTINGS -> "Персонализация"
                        },
                        color = DeckText, fontSize = 29.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 3.dp)
                    )
                }
                Spacer(Modifier.weight(1f))
                StatusPill(label = if (loading) "ЗАГРУЗКА" else "${apps.size} ПРИЛОЖЕНИЙ", dot = if (loading) DeckMuted else Color(0xFF62D6A2))
            }

            when (destination) {
                ShadowDeckDestination.HOME -> {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 15.dp)) {
                        Text("Избранное", color = DeckText, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.width(10.dp))
                        Text("${pinnedApps.size}", color = DeckAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.weight(1f))
                        Text("Удерживайте OK на приложении, чтобы закрепить", color = DeckMuted, fontSize = 11.sp)
                    }
                    when {
                        loading -> LoadingState()
                        loadError -> EmptyState("Не удалось загрузить приложения", "Попробуйте вернуться на главный экран.")
                        pinnedApps.isEmpty() -> EmptyState("Здесь появится ваше избранное", "Откройте «Приложения» и удерживайте OK на нужной карточке.")
                        else -> {
                            val featured = pinnedApps.first()
                            Column(modifier = Modifier.fillMaxSize()) {
                                FeaturedAppCard(
                                    app = featured,
                                    onClick = { launchPackage(context, featured.packageName) }
                                )
                                if (pinnedApps.size > 1) {
                                    Text("БЫСТРЫЙ ДОСТУП", color = DeckMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp, modifier = Modifier.padding(top = 21.dp, bottom = 12.dp))
                                    AppGrid(
                                        apps = pinnedApps.drop(1),
                                        pinnedPackages = pinnedPackages.toSet(),
                                        onLaunch = { launchPackage(context, it.packageName) },
                                        onTogglePin = { app ->
                                            val updated = pinnedPackages.filterNot { it == app.packageName }
                                            savePinned(prefs, updated)
                                            pinnedPackages = updated
                                        },
                                        compact = true
                                    )
                                }
                            }
                        }
                    }
                }
                ShadowDeckDestination.APPS -> {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 15.dp)) {
                        Text("Все установленные приложения", color = DeckMuted, fontSize = 13.sp)
                        Spacer(Modifier.weight(1f))
                        Text("OK — открыть   ·   удержание OK — избранное", color = DeckMuted, fontSize = 11.sp)
                    }
                    when {
                        loading -> LoadingState()
                        loadError -> EmptyState("Не удалось получить список приложений", "Проверьте доступ к каталогу приложений.")
                        apps.isEmpty() -> EmptyState("Приложения не найдены", "На устройстве пока нет доступных приложений для запуска.")
                        else -> AppGrid(
                            apps = apps,
                            pinnedPackages = pinnedPackages.toSet(),
                            onLaunch = { launchPackage(context, it.packageName) },
                            onTogglePin = { app ->
                                val updated = if (app.packageName in pinnedPackages) pinnedPackages.filterNot { it == app.packageName } else pinnedPackages + app.packageName
                                savePinned(prefs, updated)
                                pinnedPackages = updated
                            }
                        )
                    }
                }
                ShadowDeckDestination.SETTINGS -> SettingsOverview(
                    appCount = apps.size,
                    pinnedCount = pinnedApps.size,
                    loading = loading
                )
            }
        }
    }
}

@Composable
private fun StatusPill(label: String, dot: Color) {
    Row(
        modifier = Modifier.clip(CircleShape).background(Color(0xFF172232)).border(1.dp, DeckLine, CircleShape)
            .padding(horizontal = 13.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(6.dp).background(dot, CircleShape))
        Spacer(Modifier.width(8.dp))
        Text(label, color = DeckMuted, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
    }
}

@Composable
private fun DeckNavItem(
    item: ShadowDeckDestination,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = modifier.fillMaxWidth().height(54.dp)
            .onFocusChanged { focused = it.isFocused }
            .clip(RoundedCornerShape(14.dp))
            .background(
                when {
                    focused -> Color(0xFF263B55)
                    selected -> Color(0xFF18283B)
                    else -> Color.Transparent
                }
            )
            .then(if (focused) Modifier.border(1.dp, DeckAccent.copy(alpha = .75f), RoundedCornerShape(14.dp)) else Modifier)
            .clickable(onClick = onClick)
            .focusable()
            .padding(horizontal = 15.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(item.symbol, color = if (focused || selected) DeckAccent else DeckMuted, fontSize = 21.sp, modifier = Modifier.width(31.dp))
        Text(item.title, color = if (focused || selected) DeckText else DeckMuted, fontSize = 14.sp, fontWeight = if (selected || focused) FontWeight.SemiBold else FontWeight.Normal)
        Spacer(Modifier.weight(1f))
        if (selected) Box(Modifier.size(5.dp).background(DeckAccent, CircleShape))
    }
}

@Composable
private fun FeaturedAppCard(app: InstalledApp, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier.fillMaxWidth().height(218.dp)
            .onFocusChanged { focused = it.isFocused }
            .clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(app.bannerBg.copy(alpha = .95f), Color(0xFF182438), Color(0xFF111925))))
            .then(if (focused) Modifier.border(2.dp, DeckAccent, RoundedCornerShape(24.dp)) else Modifier.border(1.dp, Color(0x30FFFFFF), RoundedCornerShape(24.dp)))
            .clickable(onClick = onClick).focusable()
    ) {
        if (app.banner != null) {
            Image(bitmap = app.banner, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alpha = .42f)
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Color(0xFF0A101B), Color(0xBB0A101B), Color.Transparent))))
        } else {
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Color(0xFF0A101B), app.dominantColor.copy(alpha = .28f), Color(0xFF111925)))))
        }
        Row(Modifier.fillMaxSize().padding(horizontal = 30.dp, vertical = 24.dp), verticalAlignment = Alignment.CenterVertically) {
            Image(bitmap = app.icon, contentDescription = null, modifier = Modifier.size(84.dp).clip(RoundedCornerShape(20.dp)))
            Spacer(Modifier.width(23.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("ПРОДОЛЖИТЬ", color = DeckAccent, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                Text(app.label, color = DeckText, fontSize = 27.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 7.dp))
                Text(if (focused) "Нажмите OK, чтобы открыть" else "Ваше избранное приложение", color = DeckMuted, fontSize = 13.sp, modifier = Modifier.padding(top = 7.dp))
            }
            Box(Modifier.size(48.dp).clip(CircleShape).background(Color(0x4478B9FF)), contentAlignment = Alignment.Center) {
                Text("▶", color = DeckText, fontSize = 18.sp)
            }
        }
    }
}

@Composable
private fun AppGrid(
    apps: List<InstalledApp>,
    pinnedPackages: Set<String>,
    onLaunch: (InstalledApp) -> Unit,
    onTogglePin: (InstalledApp) -> Unit,
    compact: Boolean = false
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = if (compact) 148.dp else 164.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 28.dp, end = 10.dp, top = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(13.dp),
        verticalArrangement = Arrangement.spacedBy(13.dp)
    ) {
        items(apps, key = { it.packageName }) { app ->
            DeckAppCard(
                app = app,
                pinned = app.packageName in pinnedPackages,
                compact = compact,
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
    compact: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    var centerDownAt by remember { mutableStateOf(0L) }
    var longPressHandled by remember { mutableStateOf(false) }
    val cardHeight = if (compact) 120.dp else 145.dp

    Box(
        modifier = Modifier.fillMaxWidth().height(cardHeight)
            .scale(if (focused) 1.035f else 1f)
            .onFocusChanged { focused = it.isFocused }
            .clip(RoundedCornerShape(17.dp))
            .background(
                if (focused) Brush.linearGradient(listOf(Color(0xFF294766), Color(0xFF1B2A3D)))
                else Brush.linearGradient(listOf(DeckSurfaceAlt, DeckSurface))
            )
            .then(if (focused) Modifier.border(2.dp, DeckAccent, RoundedCornerShape(17.dp)) else Modifier.border(1.dp, DeckLine, RoundedCornerShape(17.dp)))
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
                            if (!longPressHandled && heldFor >= 550L) onLongClick()
                            else if (!longPressHandled) onClick()
                            centerDownAt = 0L
                            longPressHandled = false
                            true
                        }
                        else -> false
                    }
                }
            }
            .padding(horizontal = 12.dp, vertical = 11.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Image(bitmap = app.icon, contentDescription = null, modifier = Modifier.size(if (compact) 43.dp else 51.dp))
            Spacer(Modifier.height(9.dp))
            Text(
                app.label, color = DeckText, fontSize = if (compact) 12.sp else 13.sp,
                fontWeight = if (focused) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
        if (pinned) {
            Box(Modifier.align(Alignment.TopEnd).clip(CircleShape).background(Color(0xFF243D58)).padding(horizontal = 7.dp, vertical = 3.dp)) {
                Text("★", color = DeckAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
        if (focused) {
            Text("OK · ОТКРЫТЬ", color = DeckAccent, fontSize = 8.sp, fontWeight = FontWeight.Bold, letterSpacing = .8.sp, modifier = Modifier.align(Alignment.BottomCenter))
        }
    }
}

@Composable
private fun SettingsOverview(appCount: Int, pinnedCount: Int, loading: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.fillMaxWidth()) {
        Text("ShadowDeck становится вашим пространством. Здесь появятся настройки оформления, фона и поведения.", color = DeckMuted, fontSize = 14.sp, lineHeight = 21.sp, modifier = Modifier.padding(bottom = 8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            SettingTile(title = "Приложения", value = if (loading) "…" else appCount.toString(), detail = "Доступно для запуска", modifier = Modifier.weight(1f))
            SettingTile(title = "Избранное", value = pinnedCount.toString(), detail = "Закреплённые приложения", modifier = Modifier.weight(1f))
            SettingTile(title = "Интерфейс", value = "01", detail = "Визуальная система", modifier = Modifier.weight(1f))
        }
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Brush.horizontalGradient(listOf(Color(0xFF1A2B40), Color(0xFF151D2B)))).border(1.dp, DeckLine, RoundedCornerShape(20.dp)).padding(22.dp)) {
            Column {
                Text("СЛЕДУЮЩИЙ ЭТАП", color = DeckAccent, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                Text("Темы и персонализация", color = DeckText, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 7.dp))
                Text("Сначала закрепляем визуальную основу и работу пульта. Затем подключим смену тем, фоновые изображения и дополнительные виджеты отдельными модулями.", color = DeckMuted, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 7.dp))
            }
        }
    }
}

@Composable
private fun SettingTile(title: String, value: String, detail: String, modifier: Modifier = Modifier) {
    Column(modifier.clip(RoundedCornerShape(18.dp)).background(DeckSurface).border(1.dp, DeckLine, RoundedCornerShape(18.dp)).padding(18.dp)) {
        Text(title, color = DeckMuted, fontSize = 12.sp)
        Text(value, color = DeckText, fontSize = 29.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
        Text(detail, color = DeckMuted.copy(alpha = .75f), fontSize = 10.sp, modifier = Modifier.padding(top = 3.dp))
    }
}

@Composable
private fun LoadingState() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(color = DeckAccent, strokeWidth = 3.dp, modifier = Modifier.size(34.dp))
            Text("Подготавливаем пространство", color = DeckMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 14.dp))
        }
    }
}

@Composable
private fun EmptyState(title: String, message: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(30.dp)) {
            Box(Modifier.size(58.dp).clip(CircleShape).background(Color(0xFF1B2B40)), contentAlignment = Alignment.Center) {
                Text("✦", color = DeckAccent, fontSize = 28.sp)
            }
            Text(title, color = DeckText, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 17.dp))
            Text(message, color = DeckMuted, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 7.dp))
        }
    }
}
