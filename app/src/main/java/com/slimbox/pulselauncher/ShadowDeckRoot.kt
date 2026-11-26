package com.slimbox.pulselauncher

import android.os.SystemClock
import android.content.Intent
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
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

private data class AppItem(
    val packageName: String,
    val label: String,
    val icon: ImageBitmap?,
    val banner: ImageBitmap?,
    val accentColor: Color?,
    val source: InstalledApp
)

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
    var selectedFont by remember { mutableStateOf(prefs.getString("shadowdeck_font", "AUTO") ?: "AUTO") }
    val chosenFont = when (selectedFont) {
        "SERIF" -> FontFamily.Serif
        "MONO" -> FontFamily.Monospace
        else -> FontFamily.SansSerif
    }
    val skin = remember(selectedShell, selectedFont) {
        val base = skinFor(selectedShell)
        if (selectedFont == "AUTO") base else base.copy(heading = chosenFont, body = chosenFont)
    }
    var selectedTileSize by remember {
        mutableStateOf(
            runCatching { TileSize.valueOf(prefs.getString("s_tile_size", TileSize.M.name) ?: TileSize.M.name) }
                .getOrDefault(TileSize.M)
        )
    }
    var showSettings by remember { mutableStateOf(false) }
    var showCityPicker by remember { mutableStateOf(false) }
    var showWeather by remember { mutableStateOf(prefs.getBoolean("shadowdeck_show_weather", true)) }
    var showSystemStats by remember { mutableStateOf(prefs.getBoolean("shadowdeck_show_system_stats", true)) }
    var showDimOverlay by remember { mutableStateOf(prefs.getBoolean("shadowdeck_dim_overlay", true)) }
    var showAppLabels by remember { mutableStateOf(prefs.getBoolean("shadowdeck_show_app_labels", true)) }
    var showFavoriteBanners by remember { mutableStateOf(prefs.getBoolean("shadowdeck_favorite_banners", true)) }
    var appSortMode by remember { mutableStateOf(prefs.getString("shadowdeck_app_sort", "DEFAULT") ?: "DEFAULT") }
    var weatherPosition by remember { mutableStateOf(prefs.getString("shadowdeck_weather_position", "RIGHT") ?: "RIGHT") }
    var showPinnedOnly by remember { mutableStateOf(prefs.getBoolean("shadowdeck_pinned_only", false)) }
    var showSystemApps by remember { mutableStateOf(prefs.getBoolean("shadowdeck_show_system_apps", true)) }
    var fahrenheit by remember { mutableStateOf(prefs.getBoolean("shadowdeck_fahrenheit", false)) }
    var animateWeather by remember { mutableStateOf(prefs.getBoolean("shadowdeck_weather_animation", true)) }
    var clock24Hour by remember { mutableStateOf(prefs.getBoolean("shadowdeck_clock_24h", true)) }
    var focusEffects by remember { mutableStateOf(prefs.getBoolean("shadowdeck_focus_effects", true)) }
    var showThermals by remember { mutableStateOf(prefs.getBoolean("shadowdeck_status_thermals", true)) }
    var showTraffic by remember { mutableStateOf(prefs.getBoolean("shadowdeck_status_traffic", true)) }
    var showVpnStatus by remember { mutableStateOf(prefs.getBoolean("shadowdeck_status_vpn", true)) }
    var showWeatherDialog by remember { mutableStateOf(false) }
    var weatherRefreshTick by remember { mutableStateOf(0) }
    var city by remember { mutableStateOf(loadCity(prefs)) }
    var weather by remember { mutableStateOf(loadWeatherCache(prefs, city)) }
    var wallpaperUri by remember { mutableStateOf(prefs.getString("shadowdeck_wallpaper_uri", "") ?: "") }
    var videoUri by remember { mutableStateOf(prefs.getString("shadowdeck_video_uri", "") ?: "") }
    var wallpaperFolderUri by remember { mutableStateOf(prefs.getString("shadowdeck_wallpaper_folder_uri", "") ?: "") }
    var slideshowInterval by remember { mutableStateOf(prefs.getInt("shadowdeck_slideshow_interval", 5)) }
    var slideshowShuffle by remember { mutableStateOf(prefs.getBoolean("shadowdeck_slideshow_shuffle", false)) }
    var smoothWallpaperTransitions by remember { mutableStateOf(prefs.getBoolean("shadowdeck_smooth_wallpaper_transitions", true)) }
    var folderItems by remember { mutableStateOf<List<String>>(emptyList()) }
    var slideshowIndex by remember { mutableStateOf(0) }
    var displayedWallpaperUri by remember { mutableStateOf(prefs.getString("shadowdeck_wallpaper_uri", "") ?: "") }
    var displayedVideoUri by remember { mutableStateOf(prefs.getString("shadowdeck_video_uri", "") ?: "") }
    var mediaVisible by remember { mutableStateOf(true) }
    val mediaAlpha by animateFloatAsState(targetValue = if (mediaVisible || !smoothWallpaperTransitions) 1f else 0f, animationSpec = tween(220), label = "wallpaperFade")
    var showMediaPicker by remember { mutableStateOf(false) }
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { treeUri ->
        if (treeUri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            wallpaperFolderUri = treeUri.toString()
            slideshowIndex = 0
            prefs.edit().putString("shadowdeck_wallpaper_folder_uri", wallpaperFolderUri).apply()
        }
    }
    var mediaPickerKind by remember { mutableStateOf(ShadowDeckMediaKind.IMAGE) }
    var apps by remember { mutableStateOf<List<InstalledApp>>(emptyList()) }
    var pinnedPackages by remember { mutableStateOf(loadPinned(prefs)) }
    var hiddenPackages by remember { mutableStateOf(prefs.getStringSet("shadowdeck_hidden_apps", emptySet())?.toSet() ?: emptySet()) }
    var launchCounts by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var loading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf(false) }
    var appsRefreshTick by remember { mutableStateOf(0) }
    var contextMenuApp by remember { mutableStateOf<InstalledApp?>(null) }
    var contextMenuFromHome by remember { mutableStateOf(false) }
    var contextMenuIndex by remember { mutableStateOf(-1) }

    LaunchedEffect(Unit) { initialFocus.requestFocus() }
    LaunchedEffect(homeTick, appsRefreshTick) {
        loading = true
        loadError = false
        try {
            apps = scanDeviceApps(context, DeckAccent)
            pinnedPackages = loadPinned(prefs)
            hiddenPackages = prefs.getStringSet("shadowdeck_hidden_apps", emptySet())?.toSet() ?: emptySet()
            launchCounts = apps.associate { it.packageName to prefs.getInt("shadowdeck_launch_count_" + it.packageName, 0) }
        } catch (_: Exception) {
            loadError = true
        } finally {
            loading = false
        }
    }

    val orderedApps = remember(apps, appSortMode) { when (appSortMode) {
        "AZ" -> apps.sortedBy { it.label.lowercase(java.util.Locale.ROOT) }
        "ZA" -> apps.sortedByDescending { it.label.lowercase(java.util.Locale.ROOT) }
        else -> apps
    } }
    val pinnedApps = remember(orderedApps, pinnedPackages) {
        pinnedPackages.mapNotNull { pkg -> orderedApps.firstOrNull { it.packageName == pkg } }
    }
    val visibleApps = remember(orderedApps, pinnedPackages, showPinnedOnly, showSystemApps) {
        val filtered = if (showSystemApps) orderedApps else orderedApps.filterNot { it.isSystemApp }
        if (showPinnedOnly) filtered.filter { it.packageName in pinnedPackages } else filtered
    }
    val favoritesListState = rememberLazyListState()
    // The first real app is always item 0. Keeping decorative spacers out of the
    // lazy list prevents focus-driven bring-into-view from changing the start inset.
    LaunchedEffect(destination, pinnedPackages) {
        if (destination == ShadowDeckDestination.HOME) {
            favoritesListState.scrollToItem(0, 0)
        }
    }

    LaunchedEffect(wallpaperFolderUri) {
        val discovered = if (wallpaperFolderUri.isBlank()) emptyList() else runCatching {
            DocumentFile.fromTreeUri(context, Uri.parse(wallpaperFolderUri))
                ?.listFiles()
                ?.filter { file -> file.isFile && (file.type?.startsWith("image/") == true || file.type?.startsWith("video/") == true) }
                ?.sortedBy { it.name?.lowercase(java.util.Locale.ROOT) ?: "" }
                ?.map { it.uri.toString() } ?: emptyList()
        }.getOrDefault(emptyList())
        folderItems = discovered
        slideshowIndex = 0
        discovered.firstOrNull()?.let { first ->
            val mime = context.contentResolver.getType(Uri.parse(first)).orEmpty()
            if (mime.startsWith("video/")) {
                videoUri = first
                wallpaperUri = ""
                prefs.edit().putString("shadowdeck_video_uri", first).remove("shadowdeck_wallpaper_uri").apply()
            } else if (mime.startsWith("image/")) {
                wallpaperUri = first
                videoUri = ""
                prefs.edit().putString("shadowdeck_wallpaper_uri", first).remove("shadowdeck_video_uri").apply()
            }
        }
    }
    LaunchedEffect(videoUri, wallpaperUri) {
        if (smoothWallpaperTransitions) { mediaVisible = false; delay(230) }
        displayedVideoUri = videoUri
        displayedWallpaperUri = wallpaperUri
        mediaVisible = true
    }
    LaunchedEffect(folderItems, slideshowInterval, slideshowShuffle) {
        if (folderItems.isNotEmpty()) {
            while (true) {
                delay(slideshowInterval.coerceIn(1, 60) * 60_000L)
                val nextIndex = if (slideshowShuffle && folderItems.size > 1) (0 until folderItems.size).filter { it != slideshowIndex }.random() else (slideshowIndex + 1) % folderItems.size
                slideshowIndex = nextIndex
                val nextUri = Uri.parse(folderItems[nextIndex])
                val mime = context.contentResolver.getType(nextUri).orEmpty()
                if (mime.startsWith("video/")) {
                    videoUri = nextUri.toString(); wallpaperUri = ""
                    prefs.edit().putString("shadowdeck_video_uri", videoUri).remove("shadowdeck_wallpaper_uri").apply()
                } else if (mime.startsWith("image/")) {
                    wallpaperUri = nextUri.toString(); videoUri = ""
                    prefs.edit().putString("shadowdeck_wallpaper_uri", wallpaperUri).remove("shadowdeck_video_uri").apply()
                }
            }
        }
    }
    LaunchedEffect(slideshowInterval) { prefs.edit().putInt("shadowdeck_slideshow_interval", slideshowInterval).apply() }
    LaunchedEffect(slideshowShuffle) { prefs.edit().putBoolean("shadowdeck_slideshow_shuffle", slideshowShuffle).apply() }
    LaunchedEffect(smoothWallpaperTransitions) { prefs.edit().putBoolean("shadowdeck_smooth_wallpaper_transitions", smoothWallpaperTransitions).apply() }
    LaunchedEffect(selectedShell) {
        prefs.edit().putString("s_shell", selectedShell.name).apply()
    }
    LaunchedEffect(selectedFont) { prefs.edit().putString("shadowdeck_font", selectedFont).apply() }
    LaunchedEffect(selectedTileSize) {
        prefs.edit().putString("s_tile_size", selectedTileSize.name).apply()
    }
    LaunchedEffect(showWeather) { prefs.edit().putBoolean("shadowdeck_show_weather", showWeather).apply() }
    LaunchedEffect(showSystemStats) { prefs.edit().putBoolean("shadowdeck_show_system_stats", showSystemStats).apply() }
    LaunchedEffect(showDimOverlay) { prefs.edit().putBoolean("shadowdeck_dim_overlay", showDimOverlay).apply() }
    LaunchedEffect(showAppLabels) { prefs.edit().putBoolean("shadowdeck_show_app_labels", showAppLabels).apply() }
    LaunchedEffect(showFavoriteBanners) { prefs.edit().putBoolean("shadowdeck_favorite_banners", showFavoriteBanners).apply() }
    LaunchedEffect(appSortMode) { prefs.edit().putString("shadowdeck_app_sort", appSortMode).apply() }
    LaunchedEffect(weatherPosition) { prefs.edit().putString("shadowdeck_weather_position", weatherPosition).apply() }
    LaunchedEffect(showPinnedOnly) { prefs.edit().putBoolean("shadowdeck_pinned_only", showPinnedOnly).apply() }
    LaunchedEffect(fahrenheit) { prefs.edit().putBoolean("shadowdeck_fahrenheit", fahrenheit).apply() }
    LaunchedEffect(animateWeather) { prefs.edit().putBoolean("shadowdeck_weather_animation", animateWeather).apply() }
    LaunchedEffect(clock24Hour) { prefs.edit().putBoolean("shadowdeck_clock_24h", clock24Hour).apply() }
    LaunchedEffect(focusEffects) { prefs.edit().putBoolean("shadowdeck_focus_effects", focusEffects).apply() }
    LaunchedEffect(showThermals) { prefs.edit().putBoolean("shadowdeck_status_thermals", showThermals).apply() }
    LaunchedEffect(showTraffic) { prefs.edit().putBoolean("shadowdeck_status_traffic", showTraffic).apply() }
    LaunchedEffect(showVpnStatus) { prefs.edit().putBoolean("shadowdeck_status_vpn", showVpnStatus).apply() }
    LaunchedEffect(city, weatherRefreshTick) {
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
    BackHandler(enabled = true) {
        when {
            contextMenuApp != null -> contextMenuApp = null
            showMediaPicker -> showMediaPicker = false
            showCityPicker -> showCityPicker = false
            showWeatherDialog -> showWeatherDialog = false
            showSettings -> showSettings = false
            destination != ShadowDeckDestination.HOME -> destination = ShadowDeckDestination.HOME
            else -> Unit // A launcher must remain at Home instead of finishing and being recreated.
        }
    }

    CompositionLocalProvider(
        LocalSkin provides skin,
        LocalTextStyle provides TextStyle(fontFamily = skin.body)
    ) {
    Box(
        modifier = Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(skin.bgTop ?: skin.bg, skin.bgBottom ?: skin.bg)))
    ) {
        if (displayedVideoUri.isNotBlank()) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    VideoView(ctx).also { view ->
                        view.tag = displayedVideoUri
                        view.setVideoURI(Uri.parse(displayedVideoUri))
                        view.setOnPreparedListener { player -> player.isLooping = true; player.setVolume(0f, 0f); player.start() }
                        view.setOnErrorListener { _, _, _ -> true }
                    }
                },
                update = { view ->
                    if (view.tag != displayedVideoUri) { view.tag = displayedVideoUri; view.setVideoURI(Uri.parse(displayedVideoUri)) }
                }
            )
        } else if (displayedWallpaperUri.isNotBlank()) {
            AsyncImage(model = displayedWallpaperUri, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize())
        }
        // Fade a single overlay instead of the VideoView itself: Android's SurfaceView
        // does not reliably composite alpha on every supported TV firmware.
        if (smoothWallpaperTransitions) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 1f - mediaAlpha)))
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
            listOf(
                skin.bg.copy(alpha = if (showDimOverlay) { if (wallpaperUri.isNotBlank() || videoUri.isNotBlank()) .52f else .12f } else 0f),
                skin.bg.copy(alpha = if (showDimOverlay) .88f else 0f)
            )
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
                if (showWeather && weatherPosition == "LEFT") {
                    Spacer(Modifier.width(14.dp))
                    ShadowDeckWeatherHeader(weather, city.name, skin, fahrenheit, animateWeather, clock24Hour) { showWeatherDialog = true }
                }
                Spacer(Modifier.weight(1f))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    ShadowDeckDestination.entries.forEachIndexed { index, item ->
                        TopNavItem(
                            item = item,
                            selected = destination == item,
                            skin = skin,
                            focusEffects = focusEffects,
                            modifier = if (index == 0) Modifier.focusRequester(initialFocus) else Modifier,
                            onClick = { if (item == ShadowDeckDestination.SETTINGS) showSettings = true else destination = item }
                        )
                    }
                }
                if (showWeather && weatherPosition == "RIGHT") {
                    Spacer(Modifier.width(12.dp))
                    ShadowDeckWeatherHeader(weather, city.name, skin, fahrenheit, animateWeather, clock24Hour) { showWeatherDialog = true }
                }
             }

            Spacer(Modifier.height(12.dp))
            Column(modifier = Modifier.fillMaxWidth().weight(1f)) {
            when (destination) {
                ShadowDeckDestination.HOME -> {
                    Column(modifier = Modifier.fillMaxWidth().weight(1f)) {
                        Spacer(Modifier.fillMaxWidth().weight(1f))
                        when {
                            loading -> Box(Modifier.fillMaxWidth().height(112.dp), contentAlignment = Alignment.Center) { LoadingState() }
                            loadError -> EmptyState("Не удалось загрузить приложения", "Попробуйте вернуться на главный экран.")
                            pinnedApps.isEmpty() -> EmptyState("Здесь пока пусто", "Откройте «Приложения» и удерживайте OK на нужной карточке.")
                            else -> AppCarousel(
                                apps = pinnedApps,
                                listState = favoritesListState,
                                skin = skin,
                                tileSize = selectedTileSize,
                                showLabels = showAppLabels,
                                showBanners = showFavoriteBanners,
                                focusEffects = focusEffects,
                                onAppClick = { app ->
                                    val nextCount = (launchCounts[app.packageName] ?: 0) + 1
                                    prefs.edit().putInt("shadowdeck_launch_count_" + app.packageName, nextCount).apply()
                                    launchCounts = launchCounts + (app.packageName to nextCount)
                                    launchPackage(context, app.packageName)
                                },
                                onAppLongClick = { app ->
                                    contextMenuApp = app
                                    contextMenuFromHome = true
                                    contextMenuIndex = pinnedPackages.indexOf(app.packageName)
                                }
                            )
                        }
                    }
                }
                ShadowDeckDestination.APPS -> {
                    when {
                        loading -> LoadingState()
                        loadError -> EmptyState("Не удалось получить список приложений", "Проверьте доступ к каталогу приложений.")
                        else -> AppLibraryScreen(
                            apps = apps,
                            pinnedPackages = pinnedPackages.toSet(),
                            hiddenPackages = hiddenPackages,
                            launchCounts = launchCounts,
                            skin = skin,
                            focusEffects = focusEffects,
                            onLaunch = { app ->
                                val nextCount = (launchCounts[app.packageName] ?: 0) + 1
                                prefs.edit().putInt("shadowdeck_launch_count_" + app.packageName, nextCount).apply()
                                launchCounts = launchCounts + (app.packageName to nextCount)
                                launchPackage(context, app.packageName)
                            },
                            onOpenMenu = { app ->
                                contextMenuApp = app
                                contextMenuFromHome = false
                                contextMenuIndex = -1
                            }
                        )
                    }
                }
                ShadowDeckDestination.SETTINGS -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Text("Настройки", color = skin.text, fontSize = 32.sp, fontFamily = skin.heading, fontWeight = skin.headingWeight)
                        Text("Ваш ShadowDeck", color = skin.dim, fontSize = 13.sp, modifier = Modifier.padding(top = 5.dp, bottom = 18.dp))
                        SettingsOverview(appCount = apps.size, pinnedCount = pinnedApps.size, loading = loading)
                    }
                }
            }
            }
            if (destination == ShadowDeckDestination.HOME && showSystemStats) {
                ShadowDeckSystemStatusBar(context, skin, Modifier.padding(top = 3.dp), showThermals, showTraffic, showVpnStatus)
            }
        }
        if (contextMenuApp != null) {
            val target = contextMenuApp!!
            if (contextMenuFromHome) {
                ShadowDeckAppActionDialog(app = target, fromHome = true, isPinned = target.packageName in pinnedPackages,
                    canMoveUp = contextMenuIndex > 0, canMoveDown = contextMenuIndex >= 0 && contextMenuIndex < pinnedPackages.lastIndex,
                    accent = skin.accent,
                    onToggleFavorite = { val updated = pinnedPackages.filterNot { it == target.packageName }; savePinned(prefs, updated); pinnedPackages = updated; contextMenuApp = null },
                    onMoveUp = { if (contextMenuIndex > 0) { val updated = pinnedPackages.toMutableList().also { java.util.Collections.swap(it, contextMenuIndex, contextMenuIndex - 1) }; savePinned(prefs, updated); pinnedPackages = updated }; contextMenuApp = null },
                    onMoveDown = { if (contextMenuIndex in 0 until pinnedPackages.lastIndex) { val updated = pinnedPackages.toMutableList().also { java.util.Collections.swap(it, contextMenuIndex, contextMenuIndex + 1) }; savePinned(prefs, updated); pinnedPackages = updated }; contextMenuApp = null },
                    onDetails = { contextMenuApp = null; openAppDetails(context, target.packageName) },
                    onUninstall = { contextMenuApp = null; uninstallApp(context, target.packageName) }, onDismiss = { contextMenuApp = null })
            } else {
                AppContextMenuDialog(
                    app = target,
                    isFavorite = target.packageName in pinnedPackages,
                    isHidden = target.packageName in hiddenPackages,
                    accent = skin.accent,
                    onToggleFavorite = {
                        val updated = if (target.packageName in pinnedPackages) pinnedPackages.filterNot { it == target.packageName } else pinnedPackages + target.packageName
                        savePinned(prefs, updated); pinnedPackages = updated; contextMenuApp = null
                    },
                    onToggleHidden = {
                        val updated = if (target.packageName in hiddenPackages) hiddenPackages - target.packageName else hiddenPackages + target.packageName
                        prefs.edit().putStringSet("shadowdeck_hidden_apps", updated).apply()
                        hiddenPackages = updated
                        contextMenuApp = null
                    },
                    onDetails = { contextMenuApp = null; openAppDetails(context, target.packageName) },
                    onUninstall = { contextMenuApp = null; uninstallApp(context, target.packageName) },
                    onDismiss = { contextMenuApp = null }
                )
            }
        }
        if (showSettings) {
            ShadowDeckSettingsDialog(
                skin = skin,
                selectedShell = selectedShell,
                selectedFont = selectedFont,
                selectedTileSize = selectedTileSize,
                showWeather = showWeather,
                showSystemStats = showSystemStats,
                showDimOverlay = showDimOverlay,
                showAppLabels = showAppLabels,
                showFavoriteBanners = showFavoriteBanners,
                weatherPosition = weatherPosition,
                appSortMode = appSortMode,
                showPinnedOnly = showPinnedOnly,
                showSystemApps = showSystemApps,
                fahrenheit = fahrenheit,
                animateWeather = animateWeather,
                clock24Hour = clock24Hour,
                focusEffects = focusEffects,
                showThermals = showThermals,
                showTraffic = showTraffic,
                showVpnStatus = showVpnStatus,
                onAppSortMode = { appSortMode = it },
                onRefreshApps = { appsRefreshTick++ },
                onTogglePinnedOnly = { showPinnedOnly = it },
                onToggleSystemApps = { showSystemApps = it; prefs.edit().putBoolean("shadowdeck_show_system_apps", it).apply() },
                onToggleFahrenheit = { fahrenheit = it },
                onToggleWeatherAnimation = { animateWeather = it },
                onToggleClock24Hour = { clock24Hour = it },
                onToggleFocusEffects = { focusEffects = it },
                onToggleThermals = { showThermals = it },
                onToggleTraffic = { showTraffic = it },
                onToggleVpnStatus = { showVpnStatus = it },
                wallpaperLabel = when {
                    wallpaperFolderUri.isNotBlank() -> "Слайд-шоу · ${folderItems.size} файлов"
                    videoUri.isNotBlank() -> "Видеофон выбран"
                    wallpaperUri.isNotBlank() -> "Обои выбраны"
                    else -> "Используется фон темы"
                },
                folderLabel = if (wallpaperFolderUri.isBlank()) "Папка не выбрана" else "Папка подключена · ${folderItems.size} файлов",
                slideshowInterval = slideshowInterval,
                slideshowShuffle = slideshowShuffle,
                smoothWallpaperTransitions = smoothWallpaperTransitions,
                onSlideshowShuffle = { slideshowShuffle = it },
                onSmoothWallpaperTransitions = { smoothWallpaperTransitions = it },
                onSelectShell = { selectedShell = it },
                onSelectFont = { selectedFont = it },
                onSelectTileSize = { selectedTileSize = it },
                onToggleWeather = { showWeather = it },
                onToggleSystemStats = { showSystemStats = it },
                onToggleDimOverlay = { showDimOverlay = it },
                onToggleAppLabels = { showAppLabels = it },
                onToggleFavoriteBanners = { showFavoriteBanners = it },
                onWeatherPosition = { weatherPosition = it },
                onSetDefaultLauncher = { context.startActivity(Intent(android.provider.Settings.ACTION_HOME_SETTINGS)) },
                onOpenWeatherSettings = { showCityPicker = true; showSettings = false },
                onPickImage = { mediaPickerKind = ShadowDeckMediaKind.IMAGE; showMediaPicker = true },
                onPickVideo = { mediaPickerKind = ShadowDeckMediaKind.VIDEO; showMediaPicker = true },
                onPickFolder = { folderPicker.launch(null) },
                onSlideshowInterval = { slideshowInterval = it.coerceIn(1, 60) },
                onClearWallpaper = {
                    wallpaperUri = ""
                    videoUri = ""
                    displayedWallpaperUri = ""
                    displayedVideoUri = ""
                    wallpaperFolderUri = ""
                    folderItems = emptyList()
                    prefs.edit().remove("shadowdeck_wallpaper_uri").remove("shadowdeck_video_uri")
                        .remove("shadowdeck_wallpaper_folder_uri").apply()
                },
                onDismiss = { showSettings = false }
            )
        }
        if (showWeatherDialog && weather != null) {
            WeatherDialog(
                weather = weather!!,
                accent = skin.accent,
                fahrenheit = fahrenheit,
                animated = animateWeather,
                speed = 1f,
                onChangeCity = { showWeatherDialog = false; showCityPicker = true },
                onRefresh = {
                    weatherRefreshTick++
                },
                onDismiss = { showWeatherDialog = false }
            )
        }
        if (showCityPicker) {
            CityPickerDialog(
                accent = skin.accent,
                onPick = { city = it; showCityPicker = false },
                onDismiss = { showCityPicker = false }
            )
        }
        if (showMediaPicker) {
            ShadowDeckMediaPicker(
                initialKind = mediaPickerKind,
                accent = skin.accent,
                onSelect = { uri, kind ->
                    wallpaperFolderUri = ""
                    folderItems = emptyList()
                    prefs.edit().remove("shadowdeck_wallpaper_folder_uri").apply()
                    if (kind == ShadowDeckMediaKind.IMAGE) {
                        wallpaperUri = uri.toString()
                        videoUri = ""
                        prefs.edit().putString("shadowdeck_wallpaper_uri", wallpaperUri).remove("shadowdeck_video_uri").apply()
                    } else {
                        videoUri = uri.toString()
                        wallpaperUri = ""
                        prefs.edit().putString("shadowdeck_video_uri", videoUri).remove("shadowdeck_wallpaper_uri").apply()
                    }
                    showMediaPicker = false
                },
                onDismiss = { showMediaPicker = false }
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
    focusEffects: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = modifier.clip(RoundedCornerShape(22.dp))
            .background(
                when {
                    focused -> skin.accent.copy(alpha = .20f)
                    selected -> skin.accent.copy(alpha = .12f)
                    else -> skin.surface.copy(alpha = .22f)
                }
            )
            .graphicsLayer {
                val scale = if (focused && focusEffects) 1.06f else 1f
                scaleX = scale
                scaleY = scale
            }
            .border(
                width = if (focused) 3.dp else if (selected) 2.dp else 1.dp,
                color = when { focused -> skin.accent; selected -> skin.accent.copy(alpha = .88f); else -> skin.line.copy(alpha = .95f) },
                shape = RoundedCornerShape(22.dp)
            )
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
private fun AppCarousel(
    apps: List<InstalledApp>,
    listState: androidx.compose.foundation.lazy.LazyListState,
    skin: Skin,
    tileSize: TileSize,
    showLabels: Boolean,
    showBanners: Boolean,
    focusEffects: Boolean,
    onAppClick: (InstalledApp) -> Unit,
    onAppLongClick: (InstalledApp) -> Unit
) {
    val scope = rememberCoroutineScope()
    var focusedIndex by remember(apps) { mutableStateOf(-1) }
    val items = remember(apps) {
        apps.map { app ->
            AppItem(app.packageName, app.label, app.icon, app.banner, app.dominantColor, app)
        }
    }
    LazyRow(
        state = listState,
        modifier = Modifier.fillMaxWidth().height(158.dp).focusGroup()
            .onKeyEvent { event ->
                // Keep D-pad focus inside the favorites row at its right edge.
                // Without this guard Android may move focus to the weather widget.
                event.key == Key.DirectionRight &&
                    event.type == KeyEventType.KeyDown &&
                    focusedIndex == items.lastIndex
            },
        contentPadding = PaddingValues(start = 30.dp, end = 44.dp, top = 22.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        itemsIndexed(items, key = { _, item -> item.packageName }) { index, item ->
            AppTileCard(
                item = item,
                skin = skin,
                tileSize = tileSize,
                showLabel = showLabels,
                showBanner = showBanners,
                focusEffects = focusEffects,
                onFocused = {
                    focusedIndex = index
                    scope.launch {
                        val viewport = listState.layoutInfo.viewportSize.width
                        val itemWidth = listState.layoutInfo.visibleItemsInfo
                            .firstOrNull { it.key == item.packageName }?.size ?: 0
                        if (viewport > 0 && itemWidth > 0) {
                            listState.animateScrollToItem(index, -((viewport - itemWidth) / 2))
                        }
                    }
                },
                onClick = { onAppClick(item.source) },
                onLongClick = { onAppLongClick(item.source) }
            )
        }
    }
}

@Composable
private fun AppTileCard(
    item: AppItem,
    skin: Skin,
    tileSize: TileSize,
    showLabel: Boolean,
    showBanner: Boolean,
    focusEffects: Boolean,
    onFocused: () -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    var focused by remember(item.packageName) { mutableStateOf(false) }
    var centerDownAt by remember(item.packageName) { mutableStateOf(0L) }
    var pressCancelled by remember(item.packageName) { mutableStateOf(false) }
    val focusScale by animateFloatAsState(
        targetValue = if (focused && focusEffects) 1.12f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 320f),
        label = "favoriteTileScale"
    )
    val dimensions = when (tileSize) {
        TileSize.S -> 154.dp to 80.dp
        TileSize.M -> 174.dp to 88.dp
        TileSize.L -> 188.dp to 94.dp
    }
    val shape = RoundedCornerShape(18.dp)
    val tileBrush = when (skin.shell) {
        Shell.DECO -> Brush.linearGradient(listOf(Color(0xD9362A1B), Color(0xD91C1711), Color(0xE6100D09)))
        Shell.CINEMA -> Brush.verticalGradient(listOf(Color(0xD9451321), Color(0xD9241019), Color(0xE6160A10)))
        Shell.REELO_CINEMA -> Brush.linearGradient(listOf(Color(0xD9302832), Color(0xD91B1920), Color(0xE6111014)))
        Shell.OCEAN -> Brush.linearGradient(listOf(Color(0xD914546A), Color(0xD90D3547), Color(0xE6071F2B)))
        Shell.PLAYSTATION -> Brush.linearGradient(listOf(Color(0xD9203F88), Color(0xD9182B5A), Color(0xE6101B38)))
        Shell.TVOS -> Brush.verticalGradient(listOf(Color(0xE63C465F), Color(0xE6202A40), Color(0xE6151B2A)))
        Shell.GRAPHITE -> Brush.linearGradient(listOf(Color(0xE6252D38), Color(0xE6191F29), Color(0xE611151C)))
    }
    Box(
        modifier = Modifier.width(dimensions.first).height(dimensions.second)
            .zIndex(if (focused) 2f else 0f)
            .onFocusChanged { state ->
                focused = state.isFocused
                if (state.isFocused) onFocused()
                else if (centerDownAt != 0L) {
                    centerDownAt = 0L
                    pressCancelled = true
                }
            }
            .graphicsLayer { scaleX = focusScale; scaleY = focusScale }
            .shadow(
                elevation = if (focused && focusEffects) 25.dp else 2.dp,
                shape = shape,
                ambientColor = (item.accentColor ?: skin.accent).copy(alpha = if (focused) .72f else .12f),
                spotColor = (item.accentColor ?: skin.accent).copy(alpha = if (focused) .58f else .08f)
            )
            .clip(shape)
            .background(tileBrush)
            .then(
                if (focused) Modifier.border(2.dp, (item.accentColor ?: skin.accent), shape)
                else Modifier.border(1.dp, Color.White.copy(alpha = .16f), shape)
            )
            .focusable()
            .onKeyEvent { event ->
                when {
                    event.key == Key.Menu && event.type == KeyEventType.KeyDown -> {
                        onLongClick()
                        true
                    }
                    event.key != Key.DirectionCenter && event.key != Key.Enter && event.key != Key.NumPadEnter -> false
                    event.type == KeyEventType.KeyDown -> {
                        if (centerDownAt == 0L) {
                            pressCancelled = false
                            centerDownAt = SystemClock.elapsedRealtime()
                        }
                        true
                    }
                    event.type == KeyEventType.KeyUp -> {
                        val heldFor = if (centerDownAt == 0L) 0L else SystemClock.elapsedRealtime() - centerDownAt
                        val cancelled = pressCancelled
                        centerDownAt = 0L
                        pressCancelled = false
                        if (!cancelled) {
                            if (heldFor >= 550L) onLongClick() else onClick()
                        }
                        true
                    }
                    else -> false
                }
            }
    ) {
        if (showBanner && item.banner != null) {
            Image(
                bitmap = item.banner,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(Modifier.fillMaxSize().background(
                Brush.verticalGradient(listOf(Color(0x22000000), Color(0xD9080B10)))
            ))
        } else {
            Box(Modifier.fillMaxSize().background(tileBrush))
        }
        Box(
            Modifier.fillMaxWidth().height(1.dp).align(Alignment.TopCenter)
                .background(Color.White.copy(alpha = if (focused) .34f else .12f))
        )
        if (showLabel) {
            Text(
                text = item.label,
                color = if (focused) Color.White else Color.White.copy(alpha = .84f),
                fontSize = if (tileSize == TileSize.L) 12.sp else 11.sp,
                fontWeight = if (focused) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth()
                    .padding(horizontal = 11.dp, vertical = 9.dp)
            )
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
                    focused -> DeckAccent.copy(alpha = .09f)
                    selected -> DeckAccent.copy(alpha = .055f)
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
private fun AppGrid(apps: List<InstalledApp>, pinnedPackages: Set<String>, showLabels: Boolean, focusEffects: Boolean, skin: Skin, tileSize: TileSize,
    onLaunch: (InstalledApp) -> Unit, onOpenMenu: (InstalledApp) -> Unit, compact: Boolean = false) {
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("ПРИЛОЖЕНИЯ · ${apps.size}", color = skin.faint, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Spacer(Modifier.weight(1f))
            Text("OK — открыть · удержать — действия", color = skin.dim, fontSize = 10.sp)
        }
        LazyVerticalGrid(columns = GridCells.Adaptive(minSize = when (tileSize) { TileSize.S -> 216.dp; TileSize.M -> 236.dp; TileSize.L -> 256.dp }), modifier = Modifier.fillMaxWidth().weight(1f).focusGroup(),
            contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 10.dp, bottom = 64.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            gridItems(apps, key = { it.packageName }) { app ->
                DeckAppCard(app, app.packageName in pinnedPackages, showLabels, focusEffects, skin, tileSize, compact,
                    onClick = { onLaunch(app) }, onLongClick = { onOpenMenu(app) })
            }
        }
    }
}

@Composable
private fun DeckAppCard(
    app: InstalledApp,
    pinned: Boolean,
    showLabel: Boolean,
    focusEffects: Boolean,
    skin: Skin,
    tileSize: TileSize,
    compact: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    var centerDownAt by remember { mutableStateOf(0L) }
    var longPressHandled by remember { mutableStateOf(false) }
    var pressCancelled by remember { mutableStateOf(false) }
    val cardHeight = when {
        compact -> 68.dp
        tileSize == TileSize.S -> 72.dp
        tileSize == TileSize.L -> 86.dp
        else -> 78.dp
    }
    val cardShape = when (skin.shell) {
        Shell.DECO -> CutCornerShape(11.dp)
        Shell.CINEMA -> RoundedCornerShape(8.dp)
        Shell.REELO_CINEMA -> RoundedCornerShape(12.dp)
        Shell.OCEAN -> RoundedCornerShape(22.dp)
        Shell.PLAYSTATION -> RoundedCornerShape(16.dp)
        Shell.TVOS -> RoundedCornerShape(20.dp)
        Shell.GRAPHITE -> RoundedCornerShape(13.dp)
    }
    val cardBrush = when (skin.shell) {
        Shell.DECO -> Brush.linearGradient(listOf(Color(0xFF302317), Color(0xFF1C1711), Color(0xFF100D09)))
        Shell.CINEMA -> Brush.verticalGradient(listOf(Color(0xFF451321), Color(0xFF241019), Color(0xFF160A10)))
        Shell.REELO_CINEMA -> Brush.linearGradient(listOf(Color(0xFF302832), Color(0xFF1B1920), Color(0xFF111014)))
        Shell.OCEAN -> Brush.linearGradient(listOf(Color(0xFF14546A), Color(0xFF0D3547), Color(0xFF071F2B)))
        Shell.PLAYSTATION -> Brush.linearGradient(listOf(Color(0xFF203F88), Color(0xFF182B5A), Color(0xFF101B38)))
        Shell.TVOS -> Brush.verticalGradient(listOf(Color(0xFF3C465F).copy(alpha = .96f), Color(0xFF202A40), Color(0xFF151B2A)))
        Shell.GRAPHITE -> Brush.linearGradient(listOf(Color(0xFF252D38), Color(0xFF191F29), Color(0xFF11151C)))
    }
    LaunchedEffect(centerDownAt) {
        if (centerDownAt != 0L) {
            delay(550L)
            if (centerDownAt != 0L && !longPressHandled) {
                longPressHandled = true
                onLongClick()
                centerDownAt = 0L
            }
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth().height(cardHeight)
            .onFocusChanged {
                focused = it.isFocused
                if (!it.isFocused && centerDownAt != 0L) {
                    centerDownAt = 0L
                    pressCancelled = true
                }
            }
            .graphicsLayer {
                val scale = if (focused && focusEffects) when (skin.shell) {
                    Shell.TVOS -> 1.045f
                    Shell.PLAYSTATION -> 1.035f
                    Shell.OCEAN -> 1.025f
                    else -> 1.02f
                } else 1f
                scaleX = scale
                scaleY = scale
            }
            .shadow(if (focused) (skin.shadowDp + if (skin.shell == Shell.TVOS) 12 else 7).dp else 0.dp,
                cardShape, ambientColor = skin.accent, spotColor = skin.accent)
            .clip(cardShape)
            .background(cardBrush)
            .then(
                if (focused) Modifier.border(
                    when (skin.shell) {
                        Shell.DECO -> 3.dp
                        Shell.CINEMA -> 2.dp
                        Shell.PLAYSTATION -> 2.5.dp
                        else -> 2.dp
                    },
                    skin.accent,
                    cardShape
                ) else Modifier.border(1.dp, skin.line.copy(alpha = .9f), cardShape)
            )
            .focusable()
            .onKeyEvent { event ->
                if (event.key != Key.DirectionCenter && event.key != Key.Enter && event.key != Key.NumPadEnter) {
                    false
                } else when (event.type) {
                    KeyEventType.KeyDown -> {
                        if (centerDownAt == 0L) {
                            longPressHandled = false
                            pressCancelled = false
                            centerDownAt = SystemClock.elapsedRealtime()
                        }
                        true
                    }
                    KeyEventType.KeyUp -> {
                        if (!longPressHandled && !pressCancelled) onClick()
                        centerDownAt = 0L
                        longPressHandled = false
                        pressCancelled = false
                        true
                    }
                    else -> false
                }
            }
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Theme identity is expressed through geometry, material and ornament,
        // while the app icon remains large and immediately recognizable.
        when (skin.shell) {
            Shell.DECO -> Box(Modifier.fillMaxHeight().width(3.dp).background(skin.accent))
            Shell.CINEMA -> Box(Modifier.fillMaxHeight().width(if (focused) 4.dp else 2.dp)
                .background(Brush.verticalGradient(listOf(Color(0xFFFFD078), skin.accent, Color(0xFF8D3B46)))))
            Shell.REELO_CINEMA -> Box(Modifier.fillMaxHeight().width(3.dp).background(skin.accent.copy(alpha = .9f)))
            Shell.OCEAN -> Box(Modifier.fillMaxHeight().width(3.dp).background(Brush.verticalGradient(listOf(Color(0xFF70E7E0), skin.accent, Color(0xFF0B3448)))))
            Shell.PLAYSTATION -> Box(Modifier.fillMaxHeight().width(3.dp).background(Brush.verticalGradient(listOf(Color(0xFF68B7FF), skin.accent, Color(0xFF263EAA)))))
            Shell.TVOS -> Box(Modifier.fillMaxHeight().width(2.dp).background(Color.White.copy(alpha = if (focused) .75f else .25f)))
            Shell.GRAPHITE -> Box(Modifier.fillMaxHeight().width(2.dp).background(skin.accent.copy(alpha = if (focused) 1f else .55f)))
        }
        Spacer(Modifier.width(10.dp))
        Box(
            Modifier.size(if (compact) 48.dp else 52.dp)
                .clip(when (skin.shell) {
                    Shell.DECO -> CutCornerShape(7.dp)
                    Shell.CINEMA -> RoundedCornerShape(7.dp)
                    Shell.OCEAN -> CircleShape
                    Shell.TVOS -> RoundedCornerShape(13.dp)
                    Shell.PLAYSTATION -> RoundedCornerShape(11.dp)
                    Shell.REELO_CINEMA -> RoundedCornerShape(9.dp)
                    Shell.GRAPHITE -> RoundedCornerShape(8.dp)
                })
                .background(skin.accent.copy(alpha = when (skin.shell) {
                    Shell.DECO -> .22f
                    Shell.CINEMA -> .16f
                    Shell.OCEAN -> .13f
                    Shell.TVOS -> .20f
                    else -> .12f
                })),
            contentAlignment = Alignment.Center
        ) {
            Image(bitmap = app.icon, contentDescription = null, modifier = Modifier.size(if (compact) 40.dp else 44.dp))
        }
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
            if (showLabel) Text(
                app.label,
                color = skin.text,
                fontSize = when {
                    compact -> 12.sp
                    tileSize == TileSize.L -> 15.sp
                    else -> 13.sp
                },
                fontWeight = if (focused) FontWeight.Bold else if (skin.shell == Shell.CINEMA || skin.shell == Shell.DECO) FontWeight.SemiBold else FontWeight.Medium,
                fontFamily = if (skin.shell == Shell.DECO || skin.shell == Shell.CINEMA) skin.heading else skin.body,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            // Keep library tiles close to native Android TV app rows:
            // app name only; focus is communicated by the themed card treatment.
        }
        if (pinned) {
            Text("★", color = skin.accent, fontSize = 13.sp, modifier = Modifier.padding(start = 6.dp))
        }
    }
}

@Composable
private fun ShadowDeckAppActionDialog(app: InstalledApp, fromHome: Boolean, isPinned: Boolean, canMoveUp: Boolean, canMoveDown: Boolean, accent: Color,
    onToggleFavorite: () -> Unit, onMoveUp: () -> Unit, onMoveDown: () -> Unit, onDetails: () -> Unit, onUninstall: () -> Unit, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.width(420.dp).clip(RoundedCornerShape(20.dp)).background(Color(0xFF151A22))
            .border(1.dp, Color.White.copy(alpha = .12f), RoundedCornerShape(20.dp)).padding(20.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(bitmap = app.icon, contentDescription = null, modifier = Modifier.size(48.dp).clip(RoundedCornerShape(11.dp)))
                Column(Modifier.weight(1f).padding(start = 13.dp)) {
                    Text(app.label, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(app.packageName, color = Color(0xFF929AA7), fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.height(3.dp))
            if (fromHome) {
                AppActionRow("Переместить влево", "←", accent, canMoveUp, onMoveUp)
                AppActionRow("Переместить вправо", "→", accent, canMoveDown, onMoveDown)
                AppActionRow("Убрать из избранного", "−", accent, true, onToggleFavorite)
            } else AppActionRow(if (isPinned) "Убрать из избранного" else "Добавить в избранное", if (isPinned) "−" else "＋", accent, true, onToggleFavorite)
            AppActionRow("О приложении", "ⓘ", accent, true, onDetails)
            if (!app.isSystemApp) AppActionRow("Удалить приложение", "×", Color(0xFFFF7777), true, onUninstall)
            AppActionRow("Отмена", "↩", accent, true, onDismiss)
        }
    }
}
@Composable
private fun AppActionRow(label: String, symbol: String, accent: Color, enabled: Boolean, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().height(44.dp).onFocusChanged { focused = it.isFocused }.clip(RoundedCornerShape(11.dp))
        .background(if (focused) accent.copy(alpha = .13f) else Color.White.copy(alpha = .035f))
        .border(if (focused) 1.5.dp else 1.dp, if (focused) accent else Color.White.copy(alpha = .07f), RoundedCornerShape(11.dp))
        .clickable(enabled = enabled, onClick = onClick).focusable(enabled = enabled).padding(horizontal = 13.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(symbol, color = if (enabled) accent else Color.Gray, fontSize = 17.sp, modifier = Modifier.width(30.dp))
        Text(label, color = if (enabled) Color.White else Color.Gray, fontSize = 12.sp, fontWeight = FontWeight.Medium)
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
