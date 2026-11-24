package com.slimbox.pulselauncher

import android.os.SystemClock
import android.content.Intent
import android.net.Uri
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

private enum class ShadowDeckDestination(val title: String, val symbol: String) {
    HOME("Главная", "⌂"),
    APPS("Приложения", "▦"),
    SETTINGS("Настройки", "⚙")
}

private val DeckBackground = Color(0xFF090B0F)
private val DeckSurface = Color(0xFF171A20)
private val DeckSurfaceAlt = Color(0xFF20252D)
private val DeckText = Color(0xFFF3F0E8)
private val DeckMuted = Color(0xFF9A9DA5)
private val DeckAccent = Color(0xFFD6BD83)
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
    var selectedShell by remember {
        mutableStateOf(
            runCatching { Shell.valueOf(prefs.getString("s_shell", Shell.GRAPHITE.name) ?: Shell.GRAPHITE.name) }
                .getOrDefault(Shell.GRAPHITE)
        )
    }
    val skin = remember(selectedShell) { skinFor(selectedShell) }
    var selectedTileSize by remember {
        mutableStateOf(
            runCatching { TileSize.valueOf(prefs.getString("s_tile_size", TileSize.M.name) ?: TileSize.M.name) }
                .getOrDefault(TileSize.M)
        )
    }
    var showSettings by remember { mutableStateOf(false) }
    var showCityPicker by remember { mutableStateOf(false) }
    var city by remember { mutableStateOf(loadCity(prefs)) }
    var weather by remember { mutableStateOf(loadWeatherCache(prefs, city)) }
    var wallpaperUri by remember { mutableStateOf(prefs.getString("shadowdeck_wallpaper_uri", "") ?: "") }
    var videoUri by remember { mutableStateOf(prefs.getString("shadowdeck_video_uri", "") ?: "") }
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) { }
            wallpaperUri = uri.toString()
            videoUri = ""
            prefs.edit().putString("shadowdeck_wallpaper_uri", wallpaperUri).remove("shadowdeck_video_uri").apply()
        }
    }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) { }
            videoUri = uri.toString()
            wallpaperUri = ""
            prefs.edit().putString("shadowdeck_video_uri", videoUri).remove("shadowdeck_wallpaper_uri").apply()
        }
    }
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

    LaunchedEffect(selectedShell) {
        prefs.edit().putString("s_shell", selectedShell.name).apply()
    }
    LaunchedEffect(selectedTileSize) {
        prefs.edit().putString("s_tile_size", selectedTileSize.name).apply()
    }
    LaunchedEffect(city) {
        saveCity(prefs, city)
        while (true) {
            try {
                val fresh = WeatherRepo.fetch(city)
                weather = fresh
                prefs.edit().putString("w_cache", fresh.toJson()).apply()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) { }
            delay(30 * 60 * 1000L)
        }
    }
    BackHandler(enabled = showCityPicker || showSettings) {
        if (showCityPicker) showCityPicker = false else showSettings = false
    }

    CompositionLocalProvider(
        LocalSkin provides skin,
        LocalTextStyle provides TextStyle(fontFamily = skin.body)
    ) {
    Box(
        modifier = Modifier.fillMaxSize().background(skin.bg)
    ) {
        if (videoUri.isNotBlank()) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    VideoView(ctx).also { view ->
                        view.tag = videoUri
                        view.setVideoURI(Uri.parse(videoUri))
                        view.setOnPreparedListener { player ->
                            player.isLooping = true
                            player.setVolume(0f, 0f)
                            player.start()
                        }
                        view.setOnErrorListener { _, _, _ -> true }
                    }
                },
                update = { view ->
                    if (view.tag != videoUri) {
                        view.tag = videoUri
                        view.setVideoURI(Uri.parse(videoUri))
                    }
                }
            )
        } else if (wallpaperUri.isNotBlank()) {
            AsyncImage(model = wallpaperUri, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
            listOf(skin.bg.copy(alpha = if (wallpaperUri.isNotBlank() || videoUri.isNotBlank()) .52f else .12f), skin.bg.copy(alpha = .88f))
        )))
        // Soft ambient light gives the wallpaper-like depth without loading remote artwork.
        Box(
            Modifier.fillMaxSize().background(
                Brush.radialGradient(
                    colors = listOf(skin.accent.copy(alpha = .13f), skin.accent.copy(alpha = .045f), Color.Transparent),
                    radius = 1050f
                )
            )
        )
        Column(
            modifier = Modifier.fillMaxSize().padding(start = 30.dp, end = 30.dp, top = 16.dp, bottom = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().height(62.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(if (selectedShell == Shell.REELO_CINEMA) "REELO" else "SHADOWDECK", color = skin.text, fontSize = 17.sp, fontFamily = skin.heading, fontWeight = FontWeight.Bold, letterSpacing = if (selectedShell == Shell.REELO_CINEMA) 2.sp else 3.sp)
                Spacer(Modifier.weight(1f))
                ShadowDeckWeatherHeader(weather, city.name, skin) { showCityPicker = true }
                Spacer(Modifier.width(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    ShadowDeckDestination.entries.forEachIndexed { index, item ->
                        TopNavItem(
                            item = item,
                            selected = destination == item,
                            skin = skin,
                            modifier = if (index == 0) Modifier.focusRequester(initialFocus) else Modifier,
                            onClick = { if (item == ShadowDeckDestination.SETTINGS) showSettings = true else destination = item }
                        )
                    }
                }
                Spacer(Modifier.width(18.dp))
                StatusPill(label = if (loading) "ЗАГРУЗКА" else "${apps.size} ПРИЛОЖЕНИЙ", dot = if (loading) skin.dim else Color(0xFF75C9AA))
            }

            Spacer(Modifier.height(12.dp))
            Column(modifier = Modifier.fillMaxWidth().weight(1f)) {
            when (destination) {
                ShadowDeckDestination.HOME -> {
                    Column(modifier = Modifier.fillMaxWidth().weight(1f)) {
                        Box(
                            modifier = Modifier.fillMaxWidth().weight(1f),
                            contentAlignment = when (skin.shell) {
                                Shell.DECO -> Alignment.Center
                                Shell.OCEAN -> Alignment.Center
                                Shell.PLAYSTATION -> Alignment.BottomStart
                                Shell.CINEMA, Shell.REELO_CINEMA -> Alignment.BottomStart
                                Shell.TVOS -> Alignment.CenterStart
                                else -> Alignment.CenterStart
                            }
                        ) {
                            when (skin.shell) {
                                Shell.DECO -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("✦   ✦   ✦", color = skin.accent, fontSize = 18.sp, letterSpacing = 8.sp)
                                    Text("ВАШЕ ПРОСТРАНСТВО", color = skin.accent, fontSize = 11.sp, letterSpacing = 4.sp, modifier = Modifier.padding(top = 16.dp))
                                    Text("Избранное", color = skin.text, fontSize = 42.sp, fontFamily = skin.heading, fontWeight = FontWeight.Normal, modifier = Modifier.padding(top = 8.dp))
                                    Box(Modifier.padding(top = 16.dp).width(180.dp).height(1.dp).background(skin.accent.copy(alpha = .7f)))
                                }
                                Shell.OCEAN -> Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(116.dp).clip(CircleShape).background(skin.accent.copy(alpha = .10f)).border(1.dp, skin.accent.copy(alpha = .35f), CircleShape), contentAlignment = Alignment.Center) {
                                        Text("◉", color = skin.accent, fontSize = 54.sp)
                                    }
                                    Column(Modifier.padding(start = 24.dp)) {
                                        Text("ПОД ВОЛНОЙ", color = skin.accent, fontSize = 10.sp, letterSpacing = 4.sp)
                                        Text("Твоё пространство", color = skin.text, fontSize = 36.sp, fontWeight = FontWeight.Light, modifier = Modifier.padding(top = 7.dp))
                                        Text("Всё любимое — на расстоянии одного нажатия", color = skin.dim, fontSize = 13.sp, modifier = Modifier.padding(top = 7.dp))
                                    }
                                }
                                Shell.PLAYSTATION -> Column(horizontalAlignment = Alignment.Start) {
                                    Box(Modifier.width(74.dp).height(4.dp).background(skin.accent))
                                    Text("PLAY · DISCOVER · PLAY AGAIN", color = skin.accent, fontSize = 10.sp, letterSpacing = 3.sp, modifier = Modifier.padding(top = 18.dp))
                                    Text("Твоя игровая\nстанция", color = skin.text, fontSize = 42.sp, fontWeight = FontWeight.Light, lineHeight = 46.sp, modifier = Modifier.padding(top = 8.dp))
                                    Text("Быстрый доступ к любимым приложениям", color = skin.dim, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp))
                                }
                                Shell.CINEMA, Shell.REELO_CINEMA -> Column(horizontalAlignment = Alignment.Start) {
                                    Text(if (skin.shell == Shell.REELO_CINEMA) "REELO  /  HOME" else "THE PRIVATE SCREENING", color = skin.accent, fontSize = 10.sp, letterSpacing = 3.sp)
                                    Text(if (skin.shell == Shell.REELO_CINEMA) "Продолжить просмотр" else "Вечер начинается здесь", color = skin.text, fontSize = 38.sp, fontFamily = skin.heading, fontWeight = skin.headingWeight, modifier = Modifier.padding(top = 10.dp))
                                    Text("Ваши приложения и развлечения — в одном месте", color = skin.dim, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                                }
                                Shell.TVOS -> Column(horizontalAlignment = Alignment.Start) {
                                    Text("СЕЙЧАС НА ЭКРАНЕ", color = skin.accent, fontSize = 10.sp, letterSpacing = 3.sp)
                                    Text("Смотреть.\nВыбирать.\nНаслаждаться.", color = skin.text, fontSize = 39.sp, fontWeight = FontWeight.Medium, lineHeight = 43.sp, modifier = Modifier.padding(top = 10.dp))
                                }
                                else -> Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column {
                                        Text("SHADOWDECK  /  HOME", color = skin.accent, fontSize = 10.sp, letterSpacing = 3.sp)
                                        Text("Всё под рукой.", color = skin.text, fontSize = 42.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 10.dp))
                                        Text("Твоё пространство для большого экрана", color = skin.dim, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                                    }
                                    Spacer(Modifier.weight(1f))
                                    Text("SD", color = skin.accent.copy(alpha = .13f), fontSize = 108.sp, fontWeight = FontWeight.Black)
                                }
                            }
                        }
                        Text(
                            if (skin.shell == Shell.REELO_CINEMA) "ПРОДОЛЖИТЬ" else "ИЗБРАННОЕ",
                            color = skin.accent, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                            letterSpacing = if (skin.shell == Shell.DECO) 3.sp else 2.sp,
                            modifier = Modifier.padding(start = 8.dp, bottom = 8.dp)
                        )
                        when {
                            loading -> Box(Modifier.fillMaxWidth().height(112.dp), contentAlignment = Alignment.Center) { LoadingState() }
                            loadError -> EmptyState("Не удалось загрузить приложения", "Попробуйте вернуться на главный экран.")
                            pinnedApps.isEmpty() -> EmptyState("Здесь пока пусто", "Откройте «Приложения» и удерживайте OK на нужной карточке.")
                            else -> LazyRow(
                                modifier = Modifier.fillMaxWidth().height(142.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                contentPadding = PaddingValues(start = 10.dp, end = 30.dp, top = 5.dp, bottom = 7.dp)
                            ) {
                                items(pinnedApps, key = { it.packageName }) { app ->
                                    DockAppCard(app = app, skin = skin, tileSize = selectedTileSize) {
                                        launchPackage(context, app.packageName)
                                    }
                                }
                            }
                        }
                    }
                }
                ShadowDeckDestination.APPS -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Text("Библиотека", color = skin.text, fontSize = 32.sp, fontFamily = skin.heading, fontWeight = skin.headingWeight)
                        Text("Все установленные приложения", color = skin.dim, fontSize = 13.sp, modifier = Modifier.padding(top = 5.dp, bottom = 16.dp))
                        when {
                            loading -> LoadingState()
                            loadError -> EmptyState("Не удалось получить список приложений", "Проверьте доступ к каталогу приложений.")
                            apps.isEmpty() -> EmptyState("Приложения не найдены", "На устройстве пока нет доступных приложений для запуска.")
                            else -> AppGrid(
                                apps = apps,
                                pinnedPackages = pinnedPackages.toSet(),
                                skin = skin,
                                tileSize = selectedTileSize,
                                onLaunch = { launchPackage(context, it.packageName) },
                                onTogglePin = { app ->
                                    val updated = if (app.packageName in pinnedPackages) pinnedPackages.filterNot { it == app.packageName } else pinnedPackages + app.packageName
                                    savePinned(prefs, updated)
                                    pinnedPackages = updated
                                }
                            )
                        }
                    }
                }
                ShadowDeckDestination.SETTINGS -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Text("Настройки", color = DeckText, fontSize = 32.sp, fontWeight = FontWeight.SemiBold)
                        Text("Ваш ShadowDeck", color = DeckMuted, fontSize = 13.sp, modifier = Modifier.padding(top = 5.dp, bottom = 18.dp))
                        SettingsOverview(appCount = apps.size, pinnedCount = pinnedApps.size, loading = loading)
                    }
                }
            }
            }
            if (destination == ShadowDeckDestination.HOME) {
                ShadowDeckSystemStatusBar(context, skin, Modifier.padding(top = 8.dp))
            }
        }
        if (showSettings) {
            ShadowDeckSettingsDialog(
                skin = skin,
                selectedShell = selectedShell,
                selectedTileSize = selectedTileSize,
                wallpaperLabel = when {
                    videoUri.isNotBlank() -> "Видеофон выбран"
                    wallpaperUri.isNotBlank() -> "Обои выбраны"
                    else -> "Используется фон темы"
                },
                onSelectShell = { selectedShell = it },
                onSelectTileSize = { selectedTileSize = it },
                onPickImage = { imagePicker.launch(arrayOf("image/*")) },
                onPickVideo = { videoPicker.launch(arrayOf("video/*")) },
                onClearWallpaper = {
                    wallpaperUri = ""
                    videoUri = ""
                    prefs.edit().remove("shadowdeck_wallpaper_uri").remove("shadowdeck_video_uri").apply()
                },
                onDismiss = { showSettings = false }
            )
        }
        if (showCityPicker) {
            CityPickerDialog(
                accent = skin.accent,
                onPick = { city = it; showCityPicker = false },
                onDismiss = { showCityPicker = false }
            )
        }
    }
    }
}

@Composable
private fun TopNavItem(
    item: ShadowDeckDestination,
    selected: Boolean,
    skin: Skin,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = modifier.clip(RoundedCornerShape(22.dp))
            .background(
                when {
                    focused -> skin.surface.copy(alpha = .92f)
                    selected -> skin.accent.copy(alpha = .18f)
                    else -> Color.Transparent
                }
            )
            .then(if (focused) Modifier.border(1.5.dp, skin.accent, RoundedCornerShape(22.dp)) else Modifier)
            .clickable(onClick = onClick)
            .focusable()
            .onFocusChanged { focused = it.isFocused }
            .padding(horizontal = 18.dp, vertical = 11.dp)
    ) {
        Text(
            item.title,
            color = if (focused || selected) skin.text else skin.dim,
            fontSize = 12.sp,
            fontWeight = if (focused || selected) FontWeight.SemiBold else FontWeight.Medium
        )
    }
}

@Composable
private fun DockAppCard(app: InstalledApp, skin: Skin, tileSize: TileSize, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val dimensions = when (skin.tileKind) {
        TileKind.POSTER -> when (tileSize) {
            TileSize.S -> 72.dp to 104.dp
            TileSize.M -> 82.dp to 116.dp
            TileSize.L -> 92.dp to 126.dp
        }
        TileKind.SQUARE -> when (tileSize) {
            TileSize.S -> 82.dp to 82.dp
            TileSize.M -> 94.dp to 94.dp
            TileSize.L -> 106.dp to 106.dp
        }
        TileKind.CIRCLE -> when (tileSize) {
            TileSize.S -> 82.dp to 82.dp
            TileSize.M -> 94.dp to 94.dp
            TileSize.L -> 106.dp to 106.dp
        }
        else -> when (tileSize) {
            TileSize.S -> 116.dp to 76.dp
            TileSize.M -> 138.dp to 88.dp
            TileSize.L -> 156.dp to 98.dp
        }
    }
    val shape = if (skin.tileKind == TileKind.CIRCLE) CircleShape else skin.shape()
    Box(
        modifier = Modifier.width(dimensions.first).height(dimensions.second)
            .onFocusChanged { focused = it.isFocused }
            .clip(shape)
            .background(skin.surface)
            .then(if (focused) Modifier.border(2.dp, skin.accent, shape) else Modifier.border(1.dp, skin.line, shape))
            .clickable(onClick = onClick)
            .focusable()
    ) {
        val artwork = app.banner ?: app.icon
        Image(
            bitmap = artwork,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
            alpha = if (app.banner == null) 0.42f else 0.90f
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = if (app.banner == null) .28f else .04f),
                    .45f to Color.Black.copy(alpha = .18f),
                    1f to Color.Black.copy(alpha = .90f)
                )
            )
        )
        Column(
            Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(
                horizontal = if (skin.tileKind == TileKind.POSTER) 7.dp else 9.dp,
                vertical = if (skin.tileKind == TileKind.POSTER) 8.dp else 7.dp
            ),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (skin.tileKind != TileKind.POSTER) {
                Image(
                    bitmap = app.icon, contentDescription = null,
                    modifier = Modifier.size(if (tileSize == TileSize.S) 22.dp else 26.dp).clip(RoundedCornerShape(6.dp))
                )
            }
            Text(
                app.label, color = Color.White,
                fontSize = if (tileSize == TileSize.L) 11.sp else 10.sp,
                fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
        if (focused) {
            Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(6.dp).clip(CircleShape).background(skin.accent))
        }
    }
}

@Composable
private fun StatusPill(label: String, dot: Color) {
    Row(
        modifier = Modifier.clip(CircleShape).background(Color(0xFF20242A)).border(1.dp, DeckLine, CircleShape)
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
                    focused -> Color(0xFF30343A)
                    selected -> Color(0xFF20252C)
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
        modifier = Modifier.fillMaxWidth().height(190.dp)
            .onFocusChanged { focused = it.isFocused }
            .clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF34312B), Color(0xFF24262A), Color(0xFF15181D))))
            .then(if (focused) Modifier.border(2.dp, DeckAccent, RoundedCornerShape(24.dp)) else Modifier.border(1.dp, Color(0x30FFFFFF), RoundedCornerShape(24.dp)))
            .clickable(onClick = onClick).focusable()
    ) {
        if (app.banner != null) {
            Image(bitmap = app.banner, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alpha = .42f)
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Color(0xFF101216), Color(0xCC101216), Color.Transparent))))
        } else {
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Color(0xFF101216), app.dominantColor.copy(alpha = .28f), Color(0xFF171A1F)))))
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
    skin: Skin,
    tileSize: TileSize,
    onLaunch: (InstalledApp) -> Unit,
    onTogglePin: (InstalledApp) -> Unit,
    compact: Boolean = false
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = if (compact) 142.dp else when (tileSize) { TileSize.S -> 132.dp; TileSize.M -> 154.dp; TileSize.L -> 178.dp }),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 28.dp, end = 10.dp, top = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(13.dp),
        verticalArrangement = Arrangement.spacedBy(13.dp)
    ) {
        items(apps, key = { it.packageName }) { app ->
            DeckAppCard(
                app = app,
                pinned = app.packageName in pinnedPackages,
                skin = skin,
                tileSize = tileSize,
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
    skin: Skin,
    tileSize: TileSize,
    compact: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    var centerDownAt by remember { mutableStateOf(0L) }
    var longPressHandled by remember { mutableStateOf(false) }
    val cardHeight = if (compact) 112.dp else when (tileSize) { TileSize.S -> 112.dp; TileSize.M -> 132.dp; TileSize.L -> 154.dp }

    Box(
        modifier = Modifier.fillMaxWidth().height(cardHeight)
            .scale(if (focused) 1.035f else 1f)
            .onFocusChanged { focused = it.isFocused }
            .clip(RoundedCornerShape(17.dp))
            .background(
                if (focused) Brush.linearGradient(listOf(skin.surface.copy(alpha = .98f), skin.accent.copy(alpha = .22f)))
                else Brush.linearGradient(listOf(skin.surface, skin.bg.copy(alpha = .92f)))
            )
            .then(if (focused) Modifier.border(2.dp, skin.accent, skin.shape()) else Modifier.border(1.dp, skin.line, skin.shape()))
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
            Image(bitmap = app.icon, contentDescription = null, modifier = Modifier.size(if (compact) 40.dp else when (tileSize) { TileSize.S -> 40.dp; TileSize.M -> 46.dp; TileSize.L -> 54.dp }))
            Spacer(Modifier.height(9.dp))
            Text(
                app.label, color = skin.text, fontSize = if (compact || tileSize == TileSize.S) 12.sp else if (tileSize == TileSize.L) 14.sp else 13.sp,
                fontWeight = if (focused) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
        if (pinned) {
            Box(Modifier.align(Alignment.TopEnd).clip(CircleShape).background(Color(0xFF3A352A)).padding(horizontal = 7.dp, vertical = 3.dp)) {
                Text("★", color = skin.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
        if (focused) {
            Text("OK · ОТКРЫТЬ", color = skin.accent, fontSize = 8.sp, fontWeight = FontWeight.Bold, letterSpacing = .8.sp, modifier = Modifier.align(Alignment.BottomCenter))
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
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Brush.horizontalGradient(listOf(Color(0xFF302D27), Color(0xFF1B1D21)))).border(1.dp, DeckLine, RoundedCornerShape(20.dp)).padding(22.dp)) {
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
            Box(Modifier.size(58.dp).clip(CircleShape).background(Color(0xFF292A2B)), contentAlignment = Alignment.Center) {
                Text("✦", color = DeckAccent, fontSize = 28.sp)
            }
            Text(title, color = DeckText, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 17.dp))
            Text(message, color = DeckMuted, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 7.dp))
        }
    }
}
