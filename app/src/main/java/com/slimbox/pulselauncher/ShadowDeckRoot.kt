package com.slimbox.pulselauncher

import android.content.Intent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.animation.togetherWith
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.AnimatedContent
import android.net.Uri
import android.os.SystemClock
import android.app.role.RoleManager
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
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
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.repeatOnLifecycle
import coil.compose.AsyncImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private enum class ShadowDeckDestination(val title: String, val symbol: String) {
    HOME("Главная", "⌂"),
    APPS("Приложения", "▦"),
    SETTINGS("Настройки", "⚙")
}

private val DeckText = Color(0xFFF3F0E8)
private val DeckMuted = Color(0xFF9A9DA5)
private val DeckAccent = Color(0xFFD6BD83)

private data class HomeCarouselItem(
    val packageName: String,
    val label: String,
    val icon: ImageBitmap?,
    val banner: ImageBitmap?,
    val accentColor: Color?,
    val source: InstalledApp
)

@Composable
private fun ThemeBackdrop(skin: Skin) {
    val faint = Color.White.copy(alpha = .075f)
    val glow = skin.accent.copy(alpha = .15f)
    Box(Modifier.fillMaxSize()) {
        when (skin.shell) {
            Shell.DECO -> {
                Box(Modifier.align(Alignment.TopEnd).offset(x = 72.dp, y = (-84).dp).size(390.dp)
                    .graphicsLayer { rotationZ = 18f }.clip(CutCornerShape(54.dp))
                    .background(Brush.linearGradient(listOf(Color(0x665B452B), Color(0x00251B12))))
                    .border(1.dp, Color(0x44D6BD83), CutCornerShape(54.dp)))
                Box(Modifier.align(Alignment.BottomStart).offset(x = (-110).dp, y = 110.dp).size(360.dp)
                    .graphicsLayer { rotationZ = 45f }.clip(CutCornerShape(42.dp))
                    .background(Color(0x223D3020)).border(1.dp, Color(0x33D6BD83), CutCornerShape(42.dp)))
                repeat(5) { i -> Box(Modifier.align(Alignment.CenterEnd).offset(x = (i * 22).dp).width(1.dp).height(620.dp).background(Color(0x18D6BD83))) }
            }
            Shell.CINEMA -> {
                Box(Modifier.align(Alignment.TopCenter).offset(y = (-220).dp).size(620.dp)
                    .background(Brush.radialGradient(listOf(Color(0x667D263B), Color.Transparent))))
                Box(Modifier.align(Alignment.BottomCenter).offset(y = 250.dp).size(720.dp, 280.dp)
                    .background(Brush.radialGradient(listOf(Color(0x553F1725), Color.Transparent))))
                repeat(7) { i -> Box(Modifier.align(Alignment.TopCenter).offset(x = ((i - 3) * 34).dp, y = 0.dp).width(1.dp).height(180.dp).background(Color.White.copy(alpha = .025f))) }
            }
            Shell.REELO_CINEMA -> {
                Box(Modifier.align(Alignment.CenterEnd).offset(x = 170.dp).size(520.dp)
                    .background(Brush.radialGradient(listOf(Color(0x665B536C), Color.Transparent))))
                Box(Modifier.align(Alignment.BottomStart).offset(x = (-100).dp, y = 160.dp).size(460.dp)
                    .background(Brush.radialGradient(listOf(Color(0x553B263D), Color.Transparent))))
                Box(Modifier.align(Alignment.Center).fillMaxWidth().height(1.dp).background(Brush.horizontalGradient(listOf(Color.Transparent, Color(0x22D8C6E8), Color.Transparent))))
            }
            Shell.OCEAN -> {
                Box(Modifier.align(Alignment.TopEnd).offset(x = 120.dp, y = (-100).dp).size(470.dp)
                    .clip(CircleShape).background(Brush.radialGradient(listOf(Color(0x6641B6C7), Color(0x003080A0)))))
                Box(Modifier.align(Alignment.BottomStart).offset(x = (-130).dp, y = 130.dp).size(520.dp)
                    .clip(CircleShape).background(Brush.radialGradient(listOf(Color(0x55306C9A), Color.Transparent))))
                Box(Modifier.align(Alignment.CenterEnd).offset(x = 80.dp).size(250.dp).border(1.dp, Color(0x224FC6D5), CircleShape))
                Box(Modifier.align(Alignment.CenterEnd).offset(x = 120.dp).size(330.dp).border(1.dp, Color(0x1839AFC3), CircleShape))
            }
            Shell.PLAYSTATION -> {
                Box(Modifier.align(Alignment.TopEnd).offset(x = 80.dp, y = (-100).dp).size(420.dp)
                    .graphicsLayer { rotationZ = 35f }.clip(CutCornerShape(70.dp))
                    .background(Brush.linearGradient(listOf(Color(0x553A70E8), Color.Transparent))))
                repeat(6) { i -> Box(Modifier.align(Alignment.BottomEnd).offset(x = (i * 24).dp, y = (i * 18).dp).width(2.dp).height(300.dp).graphicsLayer { rotationZ = 42f }.background(Color(0x223F7BFF))) }
                Box(Modifier.align(Alignment.CenterStart).offset(x = (-170).dp).size(360.dp).border(1.dp, Color(0x223F7BFF), CircleShape))
            }
            Shell.TVOS -> {
                Box(Modifier.align(Alignment.TopEnd).offset(x = 95.dp, y = (-95).dp).size(420.dp)
                    .clip(RoundedCornerShape(90.dp)).background(Brush.linearGradient(listOf(Color(0x555C7698), Color.Transparent))))
                Box(Modifier.align(Alignment.BottomStart).offset(x = (-100).dp, y = 140.dp).size(400.dp)
                    .clip(RoundedCornerShape(88.dp)).background(Brush.linearGradient(listOf(Color(0x334D6688), Color.Transparent))))
                Box(Modifier.align(Alignment.CenterEnd).offset(x = 70.dp, y = 10.dp).size(210.dp, 130.dp)
                    .clip(RoundedCornerShape(28.dp)).background(Color(0x0FFFFFFF)).border(1.dp, faint, RoundedCornerShape(28.dp)))
            }
            Shell.GRAPHITE -> {
                Box(Modifier.align(Alignment.TopEnd).offset(x = 100.dp, y = (-130).dp).size(470.dp)
                    .clip(CircleShape).background(Brush.radialGradient(listOf(Color(0x554D6175), Color.Transparent))))
                Box(Modifier.align(Alignment.BottomStart).offset(x = (-150).dp, y = 160.dp).size(500.dp)
                    .clip(CircleShape).background(Brush.radialGradient(listOf(Color(0x333C4A5A), Color.Transparent))))
                repeat(8) { i -> Box(Modifier.align(Alignment.Center).offset(x = (i * 30 - 110).dp).width(1.dp).height(700.dp).graphicsLayer { rotationZ = 28f }.background(Color.White.copy(alpha = .025f))) }
            }
        }
        Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(glow, Color.Transparent), radius = 1000f)))
    }
}

@Composable
fun ShadowDeckRoot(homeTick: Int) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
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
    var showQuickPanel by remember { mutableStateOf(false) }
    var showTileEditor by remember { mutableStateOf(false) }
    var tileCorner by remember { mutableStateOf(runCatching { TileCorner.valueOf(prefs.getString("shadowdeck_tile_corner", TileCorner.AUTO.name) ?: TileCorner.AUTO.name) }.getOrDefault(TileCorner.AUTO)) }
    var tileFocusScale by remember { mutableStateOf(runCatching { FocusScale.valueOf(prefs.getString("shadowdeck_tile_focus_scale", FocusScale.LIGHT.name) ?: FocusScale.LIGHT.name) }.getOrDefault(FocusScale.LIGHT)) }
    var tileAnimationSpeed by remember { mutableStateOf(runCatching { AnimSpeed.valueOf(prefs.getString("shadowdeck_tile_animation_speed", AnimSpeed.NORMAL.name) ?: AnimSpeed.NORMAL.name) }.getOrDefault(AnimSpeed.NORMAL)) }
    var tileFinish by remember { mutableStateOf(runCatching { DeckTileFinish.valueOf(prefs.getString("shadowdeck_tile_finish", DeckTileFinish.THEME.name) ?: DeckTileFinish.THEME.name) }.getOrDefault(DeckTileFinish.THEME)) }
    var smartCardsEnabled by remember { mutableStateOf(prefs.getBoolean("shadowdeck_smart_cards", true)) }
    var recentPackages by remember { mutableStateOf(prefs.getString("shadowdeck_recent_apps", "").orEmpty().split("|").filter { it.isNotBlank() }) }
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
    var weatherRefreshing by remember { mutableStateOf(false) }
    var weatherRefreshError by remember { mutableStateOf("") }
    var weatherUpdatedAt by remember { mutableStateOf(prefs.getLong("w_cache_saved_at", 0L)) }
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
    var displayedWallpaperUri by remember { mutableStateOf(wallpaperUri) }
    var displayedVideoUri by remember { mutableStateOf(videoUri) }
    var mediaVisible by remember { mutableStateOf(true) }
    val mediaAlpha by animateFloatAsState(
        targetValue = if (mediaVisible || !smoothWallpaperTransitions) 1f else 0f,
        animationSpec = tween(220),
        label = "wallpaperFade"
    )
    var videoViewRef by remember { mutableStateOf<VideoView?>(null) }

    var showMediaPicker by remember { mutableStateOf(false) }
    var mediaPickerKind by remember { mutableStateOf(ShadowDeckMediaKind.IMAGE) }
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
    var tvListingsGranted by remember { mutableStateOf(hasTvListingsPermission(context)) }
    val tvListingsPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        tvListingsGranted = granted
        prefs.edit().putBoolean("shadowdeck_tv_listings_granted", granted).apply()
    }

    LaunchedEffect(Unit) {
        val permission = "android.permission.READ_TV_LISTINGS"
        val alreadyGranted = context.checkSelfPermission(permission) == android.content.pm.PackageManager.PERMISSION_GRANTED
        val providerDeclaresPermission = runCatching {
            context.packageManager.getPermissionInfo(permission, 0)
        }.isSuccess
        if (android.os.Build.VERSION.SDK_INT >= 26 &&
            !alreadyGranted &&
            providerDeclaresPermission &&
            !prefs.getBoolean("shadowdeck_tv_permission_prompted", false)
        ) {
            prefs.edit().putBoolean("shadowdeck_tv_permission_prompted", true).apply()
            delay(700L)
            tvListingsPermissionLauncher.launch(permission)
        }
    }

    var apps by remember { mutableStateOf<List<InstalledApp>>(emptyList()) }
    var pinnedPackages by remember { mutableStateOf(loadPinned(prefs)) }
    var hiddenPackages by remember { mutableStateOf(prefs.getStringSet("shadowdeck_hidden_apps", emptySet())?.toSet() ?: emptySet()) }
    var launchCounts by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var loading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf(false) }
    var appsRefreshTick by remember { mutableStateOf(0) }
    var hasCompletedAppsScan by remember { mutableStateOf(false) }
    var handledAppsRefreshTick by remember { mutableIntStateOf(-1) }
    var lastAppsRefreshAt by remember { mutableStateOf(0L) }

    var contextMenuApp by remember { mutableStateOf<InstalledApp?>(null) }
    var contextMenuFromHome by remember { mutableStateOf(false) }
    var contextMenuSuppressOpeningKeyUp by remember { mutableStateOf(false) }
    var favoriteReorderMode by remember { mutableStateOf(false) }
    var contextMenuFocusRequester by remember { mutableStateOf<FocusRequester?>(null) }
    var focusedHomeApp by remember { mutableStateOf<InstalledApp?>(null) }
    var previewChannels by remember { mutableStateOf<Map<String, List<AppPreviewChannel>>>(emptyMap()) }
    var selectedPreviewChannelIds by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
    var hiddenPreviewChannelIds by remember { mutableStateOf<Map<String, Set<Long>>>(emptyMap()) }
    var previewChannelOrder by remember { mutableStateOf<Map<String, List<Long>>>(emptyMap()) }
    var channelManagerApp by remember { mutableStateOf<InstalledApp?>(null) }
    var previewShelfCollapsed by remember { mutableStateOf(prefs.getBoolean("shadowdeck_preview_shelf_collapsed", false)) }
    var previewPageSize by remember { mutableIntStateOf(prefs.getInt("shadowdeck_preview_page_size", 5).coerceIn(3, 6)) }

    // Stop the wallpaper completely when ShadowDeck is no longer visible.
    // ON_STOP releases VideoView's MediaPlayer/decoder; ON_RESUME prepares it again.
    DisposableEffect(lifecycleOwner, videoViewRef, displayedVideoUri) {
        val observer = LifecycleEventObserver { _, event ->
            val view = videoViewRef ?: return@LifecycleEventObserver
            when (event) {
                Lifecycle.Event.ON_RESUME -> runCatching {
                    if (displayedVideoUri.isNotBlank()) {
                        if (view.tag != displayedVideoUri) {
                            view.tag = displayedVideoUri
                            view.setVideoURI(Uri.parse(displayedVideoUri))
                        } else if (!view.isPlaying) {
                            view.start()
                        }
                    }
                }
                Lifecycle.Event.ON_PAUSE -> runCatching {
                    if (view.isPlaying) view.pause()
                }
                Lifecycle.Event.ON_STOP -> runCatching {
                    view.stopPlayback()
                    // A null tag marks the player as released; it must be prepared again.
                    view.tag = null
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    fun recordAppLaunch(packageName: String) {
        recentPackages = (listOf(packageName) + recentPackages.filterNot { it == packageName }).take(8)
        prefs.edit().putString("shadowdeck_recent_apps", recentPackages.joinToString("|")).apply()
    }

    LaunchedEffect(Unit) { runCatching { initialFocus.requestFocus() } }

    // A physical HOME press must always return to the launcher's actual home destination,
    // not merely refresh the installed-app catalog while leaving the Apps tab selected.
    LaunchedEffect(homeTick) {
        if (homeTick > 0) {
            destination = ShadowDeckDestination.HOME
            showSettings = false
            showQuickPanel = false
            showTileEditor = false
            showMediaPicker = false
            showCityPicker = false
            showWeatherDialog = false
            contextMenuApp = null
            channelManagerApp = null
            favoriteReorderMode = false
            contextMenuFocusRequester = null
            withFrameNanos { }
            runCatching { initialFocus.requestFocus() }
        }
    }

    // When settings close, explicitly return DPAD focus to the launcher's Home tab.
    // This also avoids relying on focus restoration through an embedded Android View.
    LaunchedEffect(showSettings) {
        if (!showSettings) {
            delay(140L)
            if (!showCityPicker && !showWeatherDialog && !showTileEditor && !showQuickPanel) {
                runCatching { initialFocus.requestFocus() }
            }
        }
    }

    LaunchedEffect(contextMenuApp, channelManagerApp) {
        // Opening the channel manager replaces the context menu. Keep the original
        // tile requester until the manager closes, then restore focus exactly once.
        if (contextMenuApp == null && channelManagerApp == null) {
            val requester = contextMenuFocusRequester
            if (requester != null) {
                withFrameNanos { }
                val restored = runCatching { requester.requestFocus() }.isSuccess
                if (!restored) runCatching { initialFocus.requestFocus() }
                contextMenuFocusRequester = null
            }
        }
    }

    LaunchedEffect(homeTick, appsRefreshTick) {
        val now = SystemClock.elapsedRealtime()
        val explicitRefresh = appsRefreshTick != handledAppsRefreshTick
        val initialScan = !hasCompletedAppsScan
        // HOME intents can arrive repeatedly while navigating the launcher. Refresh at
        // most once per minute unless the user explicitly requests an app rescan.
        val periodicRefreshDue = lastAppsRefreshAt == 0L || now - lastAppsRefreshAt >= 60_000L
        if (!initialScan && !explicitRefresh && !periodicRefreshDue) return@LaunchedEffect

        handledAppsRefreshTick = appsRefreshTick
        val showInitialLoading = apps.isEmpty()
        if (showInitialLoading) loading = true
        if (showInitialLoading) loadError = false
        try {
            val refreshedApps = scanDeviceApps(context, DeckAccent)
            apps = refreshedApps
            pinnedPackages = loadPinned(prefs)
            hiddenPackages = prefs.getStringSet("shadowdeck_hidden_apps", emptySet())?.toSet() ?: emptySet()
            launchCounts = refreshedApps.associate { it.packageName to prefs.getInt("shadowdeck_launch_count_${it.packageName}", 0) }
            hasCompletedAppsScan = true
            lastAppsRefreshAt = SystemClock.elapsedRealtime()
            loadError = false
        } catch (_: Exception) {
            if (apps.isEmpty()) loadError = true
        } finally {
            loading = false
        }
    }

    val orderedApps = remember(apps, appSortMode) {
        when (appSortMode) {
            "AZ" -> apps.sortedBy { it.label.lowercase(java.util.Locale.ROOT) }
            "ZA" -> apps.sortedByDescending { it.label.lowercase(java.util.Locale.ROOT) }
            else -> apps
        }
    }
    val pinnedApps = remember(orderedApps, pinnedPackages) {
        pinnedPackages.mapNotNull { pkg -> orderedApps.firstOrNull { it.packageName == pkg } }
    }
    val favoritesListState = rememberLazyListState()

    val previewTargetApp = focusedHomeApp?.takeIf { selected ->
        pinnedApps.any { it.packageName == selected.packageName }
    } ?: pinnedApps.firstOrNull()

    // Discover channels only for the focused favorite. Visibility and ordering are
    // isolated per package, so changing one app never affects another app's shelf.
    LaunchedEffect(previewTargetApp?.packageName, tvListingsGranted) {
        val target = previewTargetApp ?: return@LaunchedEffect
        val packageName = target.packageName
        if (!tvListingsGranted || android.os.Build.VERSION.SDK_INT < 26) {
            previewChannels = previewChannels + (packageName to emptyList())
            selectedPreviewChannelIds = selectedPreviewChannelIds - packageName
            return@LaunchedEffect
        }
        val channels = runCatching { loadAppPreviewChannels(context, packageName) }.getOrDefault(emptyList())
        val savedOrder = loadPreviewChannelOrder(prefs, packageName)
        val ordered = orderPreviewChannels(channels, savedOrder)
        val hidden = loadHiddenPreviewChannelIds(prefs, packageName)
        previewChannels = previewChannels + (packageName to ordered)
        previewChannelOrder = previewChannelOrder + (packageName to ordered.map { it.id })
        hiddenPreviewChannelIds = hiddenPreviewChannelIds + (packageName to hidden)
        val visible = ordered.filterNot { it.id in hidden }
        val savedId = prefs.getLong("shadowdeck_preview_channel_$packageName", -1L)
        val selectedId = visible.firstOrNull { it.id == savedId }?.id ?: visible.firstOrNull()?.id
        if (selectedId != null) {
            selectedPreviewChannelIds = selectedPreviewChannelIds + (packageName to selectedId)
            if (savedId != selectedId) {
                prefs.edit().putLong("shadowdeck_preview_channel_$packageName", selectedId).apply()
            }
        } else {
            selectedPreviewChannelIds = selectedPreviewChannelIds - packageName
        }
    }

    LaunchedEffect(pinnedApps) {
        if (focusedHomeApp == null || pinnedApps.none { it.packageName == focusedHomeApp?.packageName }) {
            focusedHomeApp = pinnedApps.firstOrNull()
        }
    }

    LaunchedEffect(destination) {
        if (destination == ShadowDeckDestination.HOME) {
            favoritesListState.scrollToItem(0, 0)
        }
    }

    // Scan wallpaper folder on IO dispatcher so UI never stutters.
    LaunchedEffect(wallpaperFolderUri) {
        val discovered = if (wallpaperFolderUri.isBlank()) {
            emptyList()
        } else {
            withContext(Dispatchers.IO) {
                runCatching {
                    DocumentFile.fromTreeUri(context, Uri.parse(wallpaperFolderUri))
                        ?.listFiles()
                        ?.filter { file ->
                            file.isFile && (file.type?.startsWith("image/") == true || file.type?.startsWith("video/") == true)
                        }
                        ?.sortedBy { it.name?.lowercase(java.util.Locale.ROOT) ?: "" }
                        ?.map { it.uri.toString() } ?: emptyList()
                }.getOrDefault(emptyList())
            }
        }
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
        if (smoothWallpaperTransitions) {
            mediaVisible = false
            delay(230)
        }
        displayedVideoUri = videoUri
        displayedWallpaperUri = wallpaperUri
        mediaVisible = true
    }

    LaunchedEffect(folderItems, slideshowInterval, slideshowShuffle, lifecycleOwner) {
        if (folderItems.isNotEmpty()) {
            // Do not decode/swap slideshow media while another app is in foreground.
            lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    delay(slideshowInterval.coerceIn(1, 60) * 60_000L)
                    val nextIndex = if (slideshowShuffle && folderItems.size > 1) {
                        (0 until folderItems.size).filter { it != slideshowIndex }.random()
                    } else {
                        (slideshowIndex + 1) % folderItems.size
                    }
                    slideshowIndex = nextIndex
                    val nextUri = Uri.parse(folderItems[nextIndex])
                    val mime = context.contentResolver.getType(nextUri).orEmpty()
                    if (mime.startsWith("video/")) {
                        videoUri = nextUri.toString()
                        wallpaperUri = ""
                        prefs.edit().putString("shadowdeck_video_uri", videoUri).remove("shadowdeck_wallpaper_uri").apply()
                    } else if (mime.startsWith("image/")) {
                        wallpaperUri = nextUri.toString()
                        videoUri = ""
                        prefs.edit().putString("shadowdeck_wallpaper_uri", wallpaperUri).remove("shadowdeck_video_uri").apply()
                    }
                }
            }
        }
    }

    LaunchedEffect(city, weatherRefreshTick, lifecycleOwner) {
        // Drop the previous city's forecast immediately; never show stale weather
        // while the newly selected city is being fetched.
        weather = loadWeatherCache(prefs, city)
        weatherUpdatedAt = if (weather != null) prefs.getLong("w_cache_saved_at", 0L) else 0L
        saveCity(prefs, city)
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                weatherRefreshing = true
                weatherRefreshError = ""
                try {
                    val fresh = WeatherRepo.fetch(city)
                    val savedAt = System.currentTimeMillis()
                    weather = fresh
                    weatherUpdatedAt = savedAt
                    prefs.edit().putString("w_cache", fresh.toJson()).putLong("w_cache_saved_at", savedAt).apply()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    weatherRefreshError = when {
                        e.message?.contains("Unable to resolve", true) == true -> "нет подключения к сети"
                        e.message?.startsWith("HTTP") == true -> "сервис погоды недоступен"
                        else -> "проверьте интернет-соединение"
                    }
                } finally { weatherRefreshing = false }
                delay(30 * 60 * 1000L)
            }
        }
    }

    BackHandler(enabled = contextMenuApp == null) {
        when {
            favoriteReorderMode -> favoriteReorderMode = false
            showQuickPanel -> showQuickPanel = false
            showTileEditor -> showTileEditor = false
            showMediaPicker -> showMediaPicker = false
            showCityPicker -> showCityPicker = false
            showWeatherDialog -> showWeatherDialog = false
            showSettings -> showSettings = false
            destination != ShadowDeckDestination.HOME -> destination = ShadowDeckDestination.HOME
            else -> Unit
        }
    }

    CompositionLocalProvider(
        LocalSkin provides skin,
        LocalTextStyle provides TextStyle(fontFamily = skin.body)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(skin.bgTop ?: skin.bg, skin.bgBottom ?: skin.bg)))
                .onPreviewKeyEvent { event ->
                    if ((event.key == Key.Menu) &&
                        event.type == KeyEventType.KeyDown && !showSettings && !showCityPicker &&
                        !showWeatherDialog && !showMediaPicker && contextMenuApp == null) {
                        showQuickPanel = true
                        true
                    } else false
                }
        ) {
            if (displayedVideoUri.isBlank() && displayedWallpaperUri.isBlank()) {
                // Keep the selected theme visible when a slideshow folder is empty,
                // inaccessible, or contains no supported media.
                ThemeBackdrop(skin)
            }
            if (displayedVideoUri.isNotBlank()) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        VideoView(ctx).also { view ->
                            videoViewRef = view
                            // VideoView is focusable by default on Android TV. Keep it strictly
                            // as a background surface so it cannot steal DPAD focus from Compose.
                            view.isFocusable = false
                            view.isFocusableInTouchMode = false
                            view.clearFocus()
                            view.tag = displayedVideoUri
                            view.setVideoURI(Uri.parse(displayedVideoUri))
                            view.isFocusable = false
                            view.isFocusableInTouchMode = false
                            view.setOnPreparedListener { player ->
                                player.isLooping = true
                                player.setVolume(0f, 0f)
                                // Preparation may finish after another app has covered the launcher.
                                // Never start playback unless this Activity is actually resumed.
                                if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                                    player.start()
                                }
                            }
                            view.setOnErrorListener { _, _, _ -> true }
                        }
                    },
                    update = { view ->
                        videoViewRef = view
                        if (view.tag != displayedVideoUri) {
                            view.tag = displayedVideoUri
                            view.setVideoURI(Uri.parse(displayedVideoUri))
                        }
                    },
                    onRelease = { view ->
                        runCatching { view.stopPlayback() }
                        if (videoViewRef == view) videoViewRef = null
                    }
                )
            } else if (displayedWallpaperUri.isNotBlank()) {
                AsyncImage(
                    model = displayedWallpaperUri,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            if (smoothWallpaperTransitions) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 1f - mediaAlpha)))
            }

            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        listOf(
                            skin.bg.copy(
                                alpha = if (showDimOverlay) {
                                    if (wallpaperUri.isNotBlank() || videoUri.isNotBlank()) .52f else .12f
                                } else 0f
                            ),
                            skin.bg.copy(alpha = if (showDimOverlay) .88f else 0f)
                        )
                    )
                )
            )

            Box(
                Modifier.fillMaxSize().background(
                    Brush.radialGradient(
                        colors = listOf(skin.accent.copy(alpha = .13f), skin.accent.copy(alpha = .045f), Color.Transparent),
                        radius = 1050f
                    )
                )
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 16.dp, bottom = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(62.dp).padding(horizontal = 30.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (selectedShell == Shell.REELO_CINEMA) "REELO" else "SHADOWDECK",
                        color = skin.text,
                        fontSize = 17.sp,
                        fontFamily = skin.heading,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = if (selectedShell == Shell.REELO_CINEMA) 2.sp else 3.sp
                    )
                    Spacer(Modifier.weight(1f))
                    if (showWeather && weatherPosition == "LEFT") {
                        Spacer(Modifier.width(14.dp))
                        ShadowDeckWeatherHeader(weather, city.name, skin, fahrenheit, animateWeather, clock24Hour) {
                            showWeatherDialog = true
                        }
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
                                onClick = {
                                    if (item == ShadowDeckDestination.SETTINGS) showSettings = true
                                    else destination = item
                                }
                            )
                        }
                    }
                    if (showWeather && weatherPosition == "RIGHT") {
                        Spacer(Modifier.width(12.dp))
                        ShadowDeckWeatherHeader(weather, city.name, skin, fahrenheit, animateWeather, clock24Hour) {
                            showWeatherDialog = true
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                Column(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    when (destination) {
                        ShadowDeckDestination.HOME -> {
                            Column(modifier = Modifier.fillMaxWidth().weight(1f)) {
                                Box(
                                    modifier = Modifier.fillMaxWidth().weight(1f),
                                    contentAlignment = Alignment.BottomStart
                                ) {
                                    val activePreviewApp = previewTargetApp
                                    val activePreviewChannel = activePreviewApp?.let { selected ->
                                        val hidden = hiddenPreviewChannelIds[selected.packageName].orEmpty()
                                        val channels = previewChannels[selected.packageName].orEmpty().filterNot { it.id in hidden }
                                        val selectedId = selectedPreviewChannelIds[selected.packageName]
                                        channels.firstOrNull { it.id == selectedId } ?: channels.firstOrNull()
                                    }
                                    AppPreviewShelf(
                                        app = activePreviewApp,
                                        channel = activePreviewChannel,
                                        permissionGranted = tvListingsGranted,
                                        channelsLoaded = activePreviewApp?.let { app ->
                                            val channels = previewChannels[app.packageName]
                                            channels != null && (channels.isEmpty() || channels.any { it.id !in hiddenPreviewChannelIds[app.packageName].orEmpty() })
                                        } == true,
                                        skin = skin,
                                        focusEffects = focusEffects,
                                        pageSize = previewPageSize,
                                        collapsed = previewShelfCollapsed,
                                        onToggleCollapsed = {
                                            previewShelfCollapsed = !previewShelfCollapsed
                                            prefs.edit().putBoolean("shadowdeck_preview_shelf_collapsed", previewShelfCollapsed).apply()
                                        },
                                        modifier = Modifier.padding(bottom = 10.dp)
                                    )
                                }
                                if (smartCardsEnabled) {
                                    ShadowDeckSmartCardsRow(
                                        apps = apps,
                                        recentPackages = recentPackages,
                                        skin = skin,
                                        onLaunch = { app ->
                                            recordAppLaunch(app.packageName)
                                            val nextCount = (launchCounts[app.packageName] ?: 0) + 1
                                            prefs.edit().putInt("shadowdeck_launch_count_${app.packageName}", nextCount).apply()
                                            launchCounts = launchCounts + (app.packageName to nextCount)
                                            launchPackage(context, app.packageName)
                                        }
                                    )
                                }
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
                                        tileCorner = tileCorner,
                                        tileFocusScale = tileFocusScale,
                                        tileAnimationSpeed = tileAnimationSpeed,
                                        tileFinish = tileFinish,
                                        reorderMode = favoriteReorderMode,
                                        onReorder = { fromIndex, delta ->
                                            val toIndex = fromIndex + delta
                                            if (fromIndex in pinnedPackages.indices && toIndex in pinnedPackages.indices) {
                                                val updated = pinnedPackages.toMutableList().also {
                                                    java.util.Collections.swap(it, fromIndex, toIndex)
                                                }
                                                savePinned(prefs, updated)
                                                pinnedPackages = updated
                                            }
                                        },
                                        onFocusedAppChanged = { focusedHomeApp = it },
                                        onAppClick = { app ->
                                            if (favoriteReorderMode) {
                                                favoriteReorderMode = false
                                            } else {
                                                val nextCount = (launchCounts[app.packageName] ?: 0) + 1
                                                prefs.edit().putInt("shadowdeck_launch_count_${app.packageName}", nextCount).apply()
                                                launchCounts = launchCounts + (app.packageName to nextCount)
                                                recordAppLaunch(app.packageName)
                                                launchPackage(context, app.packageName)
                                            }
                                        },
                                        onAppLongClick = { app, requester, fromKeyHold ->
                                            contextMenuSuppressOpeningKeyUp = fromKeyHold
                                            contextMenuFocusRequester = requester
                                            contextMenuApp = app
                                            contextMenuFromHome = true
                                        }
                                    )
                                }
                            }
                        }
                        ShadowDeckDestination.APPS -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 30.dp)
                            ) {
                                when {
                                    loading -> LoadingState()
                                    loadError -> EmptyState("Не удалось получить список приложений", "Проверьте доступ к каталогу приложений.")
                                    else -> AppLibraryScreen(
                                        apps = orderedApps,
                                        pinnedPackages = pinnedPackages.toSet(),
                                        hiddenPackages = hiddenPackages,
                                        launchCounts = launchCounts,
                                        skin = skin,
                                        focusEffects = focusEffects,
                                        showPinnedOnly = showPinnedOnly,
                                        showSystemApps = showSystemApps,
                                        appSortMode = appSortMode,
                                        onLaunch = { app ->
                                            val nextCount = (launchCounts[app.packageName] ?: 0) + 1
                                            prefs.edit().putInt("shadowdeck_launch_count_${app.packageName}", nextCount).apply()
                                            launchCounts = launchCounts + (app.packageName to nextCount)
                                            recordAppLaunch(app.packageName)
                                            launchPackage(context, app.packageName)
                                        },
                                        onOpenMenu = { app, requester, fromKeyHold ->
                                            contextMenuSuppressOpeningKeyUp = fromKeyHold
                                            contextMenuFocusRequester = requester
                                            contextMenuApp = app
                                            contextMenuFromHome = false
                                        }
                                    )
                                }
                            }
                        }
                        ShadowDeckDestination.SETTINGS -> Unit
                    }
                }

                if (destination == ShadowDeckDestination.HOME && showSystemStats) {
                    ShadowDeckSystemStatusBar(context, skin, Modifier.padding(start = 30.dp, end = 30.dp, top = 3.dp), showThermals, showTraffic, showVpnStatus)
                }
            }

            if (contextMenuApp != null) {
                val target = contextMenuApp!!
                val source = if (contextMenuFromHome) MenuSource.HOME_CAROUSEL else MenuSource.APP_LIBRARY
                val menuApp = AppItem(
                    packageName = target.packageName,
                    label = target.label,
                    icon = target.icon,
                    isSystemApp = target.isSystemApp,
                    isFavorite = target.packageName in pinnedPackages,
                    isHidden = target.packageName in hiddenPackages,
                    installedApp = target
                )
                val targetAllChannels = previewChannels[target.packageName].orEmpty()
                val targetHiddenChannels = hiddenPreviewChannelIds[target.packageName].orEmpty()
                val targetChannels = targetAllChannels.filterNot { it.id in targetHiddenChannels }
                val targetSelectedChannelId = selectedPreviewChannelIds[target.packageName]
                    ?: prefs.getLong("shadowdeck_preview_channel_${target.packageName}", -1L)
                val targetSelectedChannel = targetChannels.firstOrNull { it.id == targetSelectedChannelId }
                    ?: targetChannels.firstOrNull()
                AppContextMenuDialog(
                    app = menuApp,
                    source = source,
                    accent = skin.accent,
                    previewChannelName = targetSelectedChannel?.displayName ?: "Каналы не найдены",
                    onCyclePreviewChannel = if (source == MenuSource.HOME_CAROUSEL && targetChannels.isNotEmpty()) {
                        {
                            val currentIndex = targetChannels.indexOfFirst { it.id == targetSelectedChannel?.id }
                            val nextChannel = targetChannels[(currentIndex + 1).mod(targetChannels.size)]
                            selectedPreviewChannelIds = selectedPreviewChannelIds + (target.packageName to nextChannel.id)
                            prefs.edit().putLong("shadowdeck_preview_channel_${target.packageName}", nextChannel.id).apply()
                        }
                    } else null,
                    onManagePreviewChannels = if (source == MenuSource.HOME_CAROUSEL && targetAllChannels.isNotEmpty()) {
                        {
                            channelManagerApp = target
                            contextMenuApp = null
                        }
                    } else null,
                    onOpen = {
                        val nextCount = (launchCounts[target.packageName] ?: 0) + 1
                        prefs.edit().putInt("shadowdeck_launch_count_${target.packageName}", nextCount).apply()
                        launchCounts = launchCounts + (target.packageName to nextCount)
                        recordAppLaunch(target.packageName)
                        contextMenuApp = null
                        launchPackage(context, target.packageName)
                    },
                    onToggleFavorite = {
                        val updated = if (target.packageName in pinnedPackages) {
                            pinnedPackages.filterNot { it == target.packageName }
                        } else {
                            pinnedPackages + target.packageName
                        }
                        savePinned(prefs, updated)
                        pinnedPackages = updated
                        contextMenuApp = null
                    },
                    onMove = {
                        favoriteReorderMode = true
                        contextMenuApp = null
                    },
                    onAppInfo = {
                        contextMenuApp = null
                        openAppDetails(context, target.packageName)
                    },
                    onHide = {
                        val updated = if (target.packageName in hiddenPackages) hiddenPackages - target.packageName
                        else hiddenPackages + target.packageName
                        prefs.edit().putStringSet("shadowdeck_hidden_apps", updated).apply()
                        hiddenPackages = updated
                        contextMenuApp = null
                    },
                    onUninstall = {
                        contextMenuApp = null
                        uninstallApp(context, target.packageName)
                    },
                    onDismiss = {
                        contextMenuApp = null
                        contextMenuSuppressOpeningKeyUp = false
                    },
                    suppressOpeningKeyUp = contextMenuSuppressOpeningKeyUp
                )
            }

            if (channelManagerApp != null) {
                val managerApp = channelManagerApp!!
                val packageName = managerApp.packageName
                val managerChannels = orderPreviewChannels(
                    previewChannels[packageName].orEmpty(),
                    previewChannelOrder[packageName].orEmpty()
                )
                val managerHidden = hiddenPreviewChannelIds[packageName].orEmpty()
                ChannelManagerDialog(
                    appLabel = managerApp.label,
                    channels = managerChannels,
                    hiddenIds = managerHidden,
                    accent = skin.accent,
                    onToggleHidden = { channelId ->
                        val updated = if (channelId in managerHidden) managerHidden - channelId else managerHidden + channelId
                        hiddenPreviewChannelIds = hiddenPreviewChannelIds + (packageName to updated)
                        saveHiddenPreviewChannelIds(prefs, packageName, updated)
                        val visible = managerChannels.filterNot { it.id in updated }
                        val currentId = selectedPreviewChannelIds[packageName]
                        if (currentId == null || visible.none { it.id == currentId }) {
                            val nextId = visible.firstOrNull()?.id
                            if (nextId != null) {
                                selectedPreviewChannelIds = selectedPreviewChannelIds + (packageName to nextId)
                                prefs.edit().putLong("shadowdeck_preview_channel_$packageName", nextId).apply()
                            } else {
                                selectedPreviewChannelIds = selectedPreviewChannelIds - packageName
                            }
                        }
                    },
                    onMove = { channelId, delta ->
                        val current = managerChannels.map { it.id }.toMutableList()
                        val from = current.indexOf(channelId)
                        val to = from + delta
                        if (from in current.indices && to in current.indices) {
                            java.util.Collections.swap(current, from, to)
                            previewChannelOrder = previewChannelOrder + (packageName to current)
                            savePreviewChannelOrder(prefs, packageName, current)
                            previewChannels = previewChannels + (packageName to orderPreviewChannels(
                                managerChannels, current
                            ))
                        }
                    },
                    onHideAll = {
                        val allIds = managerChannels.map { it.id }.toSet()
                        hiddenPreviewChannelIds = hiddenPreviewChannelIds + (packageName to allIds)
                        saveHiddenPreviewChannelIds(prefs, packageName, allIds)
                        selectedPreviewChannelIds = selectedPreviewChannelIds - packageName
                    },
                    onShowAll = {
                        hiddenPreviewChannelIds = hiddenPreviewChannelIds + (packageName to emptySet())
                        saveHiddenPreviewChannelIds(prefs, packageName, emptySet())
                        managerChannels.firstOrNull()?.let { first ->
                            selectedPreviewChannelIds = selectedPreviewChannelIds + (packageName to first.id)
                            prefs.edit().putLong("shadowdeck_preview_channel_$packageName", first.id).apply()
                        }
                    },
                    onDismiss = { channelManagerApp = null }
                )
            }

            if (showQuickPanel) {
                ShadowDeckQuickPanel(
                    skin = skin,
                    onOpenHome = { destination = ShadowDeckDestination.HOME; showQuickPanel = false; runCatching { initialFocus.requestFocus() } },
                    onOpenApps = { destination = ShadowDeckDestination.APPS; showQuickPanel = false },
                    onOpenSettings = { showQuickPanel = false; showSettings = true },
                    onRefreshApps = { appsRefreshTick++; showQuickPanel = false },
                    onOpenTileEditor = { showQuickPanel = false; showTileEditor = true },
                    onOpenAndroidSettings = { showQuickPanel = false; runCatching { context.startActivity(Intent(android.provider.Settings.ACTION_SETTINGS)) } },
                    onDismiss = { showQuickPanel = false }
                )
            }

            if (showTileEditor) {
                ShadowDeckTileEditor(
                    skin = skin,
                    corner = tileCorner,
                    focusScale = tileFocusScale,
                    animationSpeed = tileAnimationSpeed,
                    finish = tileFinish,
                    onCorner = { tileCorner = it; prefs.edit().putString("shadowdeck_tile_corner", it.name).apply() },
                    onFocusScale = { tileFocusScale = it; prefs.edit().putString("shadowdeck_tile_focus_scale", it.name).apply() },
                    onAnimationSpeed = { tileAnimationSpeed = it; prefs.edit().putString("shadowdeck_tile_animation_speed", it.name).apply() },
                    onFinish = { tileFinish = it; prefs.edit().putString("shadowdeck_tile_finish", it.name).apply() },
                    onDismiss = { showTileEditor = false }
                )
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
                    smartCardsEnabled = smartCardsEnabled,
                    tvListingsGranted = tvListingsGranted,
                    onRequestTvListingsPermission = {
                        val permission = "android.permission.READ_TV_LISTINGS"
                        val providerDeclaresPermission = runCatching {
                            context.packageManager.getPermissionInfo(permission, 0)
                        }.isSuccess
                        if (android.os.Build.VERSION.SDK_INT >= 26 && !tvListingsGranted && providerDeclaresPermission) {
                            tvListingsPermissionLauncher.launch(permission)
                        }
                    },
                    previewPageSize = previewPageSize,
                    onPreviewPageSize = {
                        previewPageSize = it.coerceIn(3, 6)
                        prefs.edit().putInt("shadowdeck_preview_page_size", previewPageSize).apply()
                    },
                    onToggleSmartCards = { smartCardsEnabled = it; prefs.edit().putBoolean("shadowdeck_smart_cards", it).apply() },
                    onOpenTileEditor = { showSettings = false; showTileEditor = true },
                    onAppSortMode = { appSortMode = it; prefs.edit().putString("shadowdeck_app_sort", it).apply() },
                    onRefreshApps = { appsRefreshTick++ },
                    onTogglePinnedOnly = { showPinnedOnly = it; prefs.edit().putBoolean("shadowdeck_pinned_only", it).apply() },
                    onToggleSystemApps = { showSystemApps = it; prefs.edit().putBoolean("shadowdeck_show_system_apps", it).apply() },
                    onToggleFahrenheit = { fahrenheit = it; prefs.edit().putBoolean("shadowdeck_fahrenheit", it).apply() },
                    onToggleWeatherAnimation = { animateWeather = it; prefs.edit().putBoolean("shadowdeck_weather_animation", it).apply() },
                    onToggleClock24Hour = { clock24Hour = it; prefs.edit().putBoolean("shadowdeck_clock_24h", it).apply() },
                    onToggleFocusEffects = { focusEffects = it; prefs.edit().putBoolean("shadowdeck_focus_effects", it).apply() },
                    onToggleThermals = { showThermals = it; prefs.edit().putBoolean("shadowdeck_status_thermals", it).apply() },
                    onToggleTraffic = { showTraffic = it; prefs.edit().putBoolean("shadowdeck_status_traffic", it).apply() },
                    onToggleVpnStatus = { showVpnStatus = it; prefs.edit().putBoolean("shadowdeck_status_vpn", it).apply() },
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
                    onSlideshowShuffle = { slideshowShuffle = it; prefs.edit().putBoolean("shadowdeck_slideshow_shuffle", it).apply() },
                    onSmoothWallpaperTransitions = { smoothWallpaperTransitions = it; prefs.edit().putBoolean("shadowdeck_smooth_wallpaper_transitions", it).apply() },
                    onSelectShell = { selectedShell = it; prefs.edit().putString("s_shell", it.name).apply() },
                    onSelectFont = { selectedFont = it; prefs.edit().putString("shadowdeck_font", it).apply() },
                    onSelectTileSize = { selectedTileSize = it; prefs.edit().putString("s_tile_size", it.name).apply() },
                    onToggleWeather = { showWeather = it; prefs.edit().putBoolean("shadowdeck_show_weather", it).apply() },
                    onToggleSystemStats = { showSystemStats = it; prefs.edit().putBoolean("shadowdeck_show_system_stats", it).apply() },
                    onToggleDimOverlay = { showDimOverlay = it; prefs.edit().putBoolean("shadowdeck_dim_overlay", it).apply() },
                    onToggleAppLabels = { showAppLabels = it; prefs.edit().putBoolean("shadowdeck_show_app_labels", it).apply() },
                    onToggleFavoriteBanners = { showFavoriteBanners = it; prefs.edit().putBoolean("shadowdeck_favorite_banners", it).apply() },
                    onWeatherPosition = { weatherPosition = it; prefs.edit().putString("shadowdeck_weather_position", it).apply() },
                    onSetDefaultLauncher = {
                        // Android 10+: request the HOME role directly so the system
                        // presents the supported default-launcher chooser.
                        runCatching {
                            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                                val roleManager = context.getSystemService(RoleManager::class.java)
                                if (roleManager != null &&
                                    roleManager.isRoleAvailable(RoleManager.ROLE_HOME) &&
                                    !roleManager.isRoleHeld(RoleManager.ROLE_HOME)
                                ) {
                                    context.startActivity(roleManager.createRequestRoleIntent(RoleManager.ROLE_HOME))
                                } else {
                                    context.startActivity(Intent(android.provider.Settings.ACTION_HOME_SETTINGS))
                                }
                            } else {
                                context.startActivity(Intent(android.provider.Settings.ACTION_HOME_SETTINGS))
                            }
                        }.onFailure {
                            runCatching { context.startActivity(Intent(android.provider.Settings.ACTION_HOME_SETTINGS)) }
                        }
                    },
                    onOpenAndroidSettings = { context.startActivity(Intent(android.provider.Settings.ACTION_SETTINGS)) },
                    onOpenWeatherSettings = { showCityPicker = true; showSettings = false },
                    onPickImage = { mediaPickerKind = ShadowDeckMediaKind.IMAGE; showMediaPicker = true },
                    onPickVideo = { mediaPickerKind = ShadowDeckMediaKind.VIDEO; showMediaPicker = true },
                    onPickFolder = { folderPicker.launch(null) },
                    onSlideshowInterval = {
                        val clamped = it.coerceIn(1, 60)
                        slideshowInterval = clamped
                        prefs.edit().putInt("shadowdeck_slideshow_interval", clamped).apply()
                    },
                    onClearWallpaper = {
                        wallpaperUri = ""
                        videoUri = ""
                        displayedWallpaperUri = ""
                        displayedVideoUri = ""
                        wallpaperFolderUri = ""
                        folderItems = emptyList()
                        prefs.edit()
                            .remove("shadowdeck_wallpaper_uri")
                            .remove("shadowdeck_video_uri")
                            .remove("shadowdeck_wallpaper_folder_uri")
                            .apply()
                    },
                    onDismiss = { showSettings = false }
                )
            }

            if (showWeatherDialog) {
                val currentWeather = weather
                if (currentWeather != null) {
                    WeatherDialog(
                        weather = currentWeather,
                        accent = skin.accent,
                        fahrenheit = fahrenheit,
                        animated = animateWeather,
                        speed = 1f,
                        onChangeCity = { showWeatherDialog = false; showCityPicker = true },
                        onRefresh = { weatherRefreshError = ""; weatherRefreshing = true; weatherRefreshTick++ },
                        onDismiss = { showWeatherDialog = false },
                        refreshing = weatherRefreshing,
                        refreshError = weatherRefreshError,
                        lastUpdatedAt = weatherUpdatedAt
                    )
                } else {
                    WeatherUnavailableDialog(
                        cityName = city.name,
                        refreshing = weatherRefreshing,
                        refreshError = weatherRefreshError,
                        onRefresh = { weatherRefreshError = ""; weatherRefreshing = true; weatherRefreshTick++ },
                        onChangeCity = { showWeatherDialog = false; showCityPicker = true },
                        onDismiss = { showWeatherDialog = false }
                    )
                }
            }

            if (showCityPicker) {
                CityPickerDialog(
                    accent = skin.accent,
                    onPick = { city = it; weather = null; showCityPicker = false },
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
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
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
                color = when {
                    focused -> skin.accent
                    selected -> skin.accent.copy(alpha = .88f)
                    else -> skin.line.copy(alpha = .95f)
                },
                shape = RoundedCornerShape(22.dp)
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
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
    @Suppress("UNUSED_PARAMETER") listState: androidx.compose.foundation.lazy.LazyListState,
    skin: Skin,
    tileSize: TileSize,
    showLabels: Boolean,
    showBanners: Boolean,
    focusEffects: Boolean,
    tileCorner: TileCorner,
    tileFocusScale: FocusScale,
    tileAnimationSpeed: AnimSpeed,
    tileFinish: DeckTileFinish,
    reorderMode: Boolean,
    onReorder: (Int, Int) -> Unit,
    onFocusedAppChanged: (InstalledApp) -> Unit,
    onAppClick: (InstalledApp) -> Unit,
    onAppLongClick: (InstalledApp, FocusRequester, Boolean) -> Unit
) {
    val pageSize = when (tileSize) {
        TileSize.S -> 6
        TileSize.M -> 5
        TileSize.L -> 4
    }
    val items = remember(apps) {
        apps.map { app ->
            HomeCarouselItem(app.packageName, app.label, app.icon, app.banner, app.dominantColor, app)
        }
    }
    val pages = remember(items, pageSize) {
        if (items.isEmpty()) emptyList() else items.chunked(pageSize)
    }

    var currentPage by remember { mutableIntStateOf(0) }
    var slideDirection by remember { mutableIntStateOf(1) }
    var pendingFocusSlot by remember { mutableIntStateOf(-1) }

    LaunchedEffect(pages.size) {
        if (pages.isNotEmpty() && currentPage > pages.lastIndex) {
            currentPage = pages.lastIndex
        }
    }

    if (pages.isEmpty()) return
    val safePage = currentPage.coerceIn(0, pages.lastIndex)

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (reorderMode) {
            Text(
                "ПЕРЕМЕЩЕНИЕ · ← / → · OK — ГОТОВО · BACK — ОТМЕНА",
                color = skin.accent,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
                modifier = Modifier.align(Alignment.Start).padding(start = 24.dp, bottom = 2.dp)
            )
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(when (tileSize) {
                    TileSize.S -> 128.dp
                    TileSize.M -> 140.dp
                    TileSize.L -> 154.dp
                })
        ) {
            val horizontalEdgePadding = 24.dp
            val itemSpacing = when (tileSize) {
                TileSize.S -> 14.dp
                TileSize.M -> 16.dp
                TileSize.L -> 18.dp
            }
            val totalSpacing = itemSpacing * (pageSize - 1)
            val cardWidth = ((maxWidth - horizontalEdgePadding * 2 - totalSpacing) / pageSize)
                .coerceAtLeast(80.dp)

            AnimatedContent(
                targetState = safePage,
                transitionSpec = {
                    val dir = if (slideDirection >= 0) 1 else -1
                    (slideInHorizontally(tween(220)) { width -> dir * (width / 3) } + fadeIn(tween(180)))
                        .togetherWith(
                            slideOutHorizontally(tween(180)) { width -> -dir * (width / 3) } + fadeOut(tween(140))
                        )
                },
                label = "carouselPageSlide"
            ) { pageIndex ->
                val pageItems = pages.getOrNull(pageIndex).orEmpty()
                val slotRequesters = remember(pageIndex, pageSize) {
                    List(pageSize) { FocusRequester() }
                }

                LaunchedEffect(pageIndex, pendingFocusSlot, pageItems.size) {
                    if (pendingFocusSlot >= 0 && pageItems.isNotEmpty()) {
                        val targetSlot = pendingFocusSlot.coerceIn(0, pageItems.lastIndex)
                        delay(40L)
                        runCatching { slotRequesters[targetSlot].requestFocus() }
                        pendingFocusSlot = -1
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = horizontalEdgePadding, vertical = 18.dp)
                        .focusGroup(),
                    horizontalArrangement = Arrangement.spacedBy(itemSpacing, Alignment.Start),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    pageItems.forEachIndexed { localIndex, item ->
                        val globalIndex = pageIndex * pageSize + localIndex
                        val requester = slotRequesters[localIndex]

                        AppTileCard(
                            item = item,
                            skin = skin,
                            tileSize = tileSize,
                            cardWidth = cardWidth,
                            showLabel = showLabels,
                            showBanner = showBanners,
                            focusEffects = focusEffects,
                            tileCorner = tileCorner,
                            tileFocusScale = tileFocusScale,
                            tileAnimationSpeed = tileAnimationSpeed,
                            tileFinish = tileFinish,
                            focusRequester = requester,
                            onMoveLeft = {
                                if (reorderMode) {
                                    if (globalIndex > 0) {
                                        onReorder(globalIndex, -1)
                                        if (localIndex == 0 && pageIndex > 0) {
                                            slideDirection = -1
                                            currentPage = pageIndex - 1
                                            pendingFocusSlot = pageSize - 1
                                        } else {
                                            pendingFocusSlot = localIndex - 1
                                        }
                                    }
                                    true
                                } else if (localIndex == 0) {
                                    if (pageIndex > 0) {
                                        slideDirection = -1
                                        currentPage = pageIndex - 1
                                        pendingFocusSlot = pageSize - 1
                                    }
                                    true
                                } else {
                                    false
                                }
                            },
                            onMoveRight = {
                                if (reorderMode) {
                                    if (globalIndex < items.lastIndex) {
                                        onReorder(globalIndex, 1)
                                        if (localIndex == pageItems.lastIndex && pageIndex < pages.lastIndex) {
                                            slideDirection = 1
                                            currentPage = pageIndex + 1
                                            pendingFocusSlot = 0
                                        } else {
                                            pendingFocusSlot = localIndex + 1
                                        }
                                    }
                                    true
                                } else if (localIndex == pageItems.lastIndex) {
                                    if (pageIndex < pages.lastIndex) {
                                        slideDirection = 1
                                        currentPage = pageIndex + 1
                                        pendingFocusSlot = 0
                                    }
                                    true
                                } else {
                                    false
                                }
                            },
                            onFocused = onFocusedAppChanged,
                            onClick = { onAppClick(item.source) },
                            onLongClick = { fromKeyHold ->
                                onAppLongClick(item.source, requester, fromKeyHold)
                            }
                        )
                    }
                }
            }
        }

        if (pages.size > 1) {
            Row(
                modifier = Modifier.padding(top = 2.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                pages.indices.forEach { idx ->
                    val active = idx == safePage
                    Box(
                        modifier = Modifier
                            .width(if (active) 20.dp else 6.dp)
                            .height(5.dp)
                            .clip(CircleShape)
                            .background(if (active) skin.accent else Color.White.copy(alpha = 0.24f))
                    )
                }
            }
        }
    }
}

@Composable
private fun AppTileCard(
    item: HomeCarouselItem,
    skin: Skin,
    tileSize: TileSize,
    cardWidth: Dp,
    showLabel: Boolean,
    showBanner: Boolean,
    focusEffects: Boolean,
    tileCorner: TileCorner,
    tileFocusScale: FocusScale,
    tileAnimationSpeed: AnimSpeed,
    tileFinish: DeckTileFinish,
    focusRequester: FocusRequester,
    onMoveLeft: () -> Boolean,
    onMoveRight: () -> Boolean,
    onFocused: (InstalledApp) -> Unit,
    onClick: () -> Unit,
    onLongClick: (Boolean) -> Unit
) {
    var focused by remember(item.packageName) { mutableStateOf(false) }
    val focusScale by animateFloatAsState(
        targetValue = if (focused && focusEffects) tileFocusScale.value else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 340f * tileAnimationSpeed.factor),
        label = "favoriteTileScale"
    )
    val cardHeight = when (tileSize) {
        TileSize.S -> 82.dp
        TileSize.M -> 92.dp
        TileSize.L -> 104.dp
    }
    // Each shell has its own tile silhouette; the carousel's 16:9 sizing is unchanged.
    val themeShape = when (skin.shell) {
        Shell.DECO -> CutCornerShape(topStart = 12.dp, bottomEnd = 12.dp)
        Shell.CINEMA -> RoundedCornerShape(8.dp)
        Shell.REELO_CINEMA -> RoundedCornerShape(14.dp)
        Shell.OCEAN -> RoundedCornerShape(22.dp)
        Shell.PLAYSTATION -> CutCornerShape(8.dp)
        Shell.TVOS -> RoundedCornerShape(24.dp)
        Shell.GRAPHITE -> RoundedCornerShape(16.dp)
    }
    val shape = when (tileCorner) {
        TileCorner.AUTO -> themeShape
        TileCorner.SHARP -> RoundedCornerShape(5.dp)
        TileCorner.SOFT -> RoundedCornerShape(14.dp)
        TileCorner.ROUND -> RoundedCornerShape(25.dp)
    }
    val accent = item.accentColor ?: skin.accent
    val context = LocalContext.current
    var banner by remember(item.packageName) { mutableStateOf(item.banner) }
    LaunchedEffect(item.packageName, showBanner) {
        if (showBanner && banner == null) banner = loadAppBanner(context, item.source)
    }
    val themeBrush = when (skin.shell) {
        Shell.DECO -> Brush.linearGradient(listOf(Color(0xFF59452C), Color(0xFF352719), Color(0xFF21180F)))
        Shell.CINEMA -> Brush.verticalGradient(listOf(Color(0xFF7A2638), Color(0xFF481827), Color(0xFF28101A)))
        Shell.REELO_CINEMA -> Brush.linearGradient(listOf(Color(0xFF55515C), Color(0xFF35313D), Color(0xFF211F29)))
        Shell.OCEAN -> Brush.linearGradient(listOf(Color(0xFF187B98), Color(0xFF10536E), Color(0xFF0A344A)))
        Shell.PLAYSTATION -> Brush.linearGradient(listOf(Color(0xFF315CC4), Color(0xFF233F91), Color(0xFF17295F)))
        Shell.TVOS -> Brush.verticalGradient(listOf(Color(0xFF596985), Color(0xFF34445F), Color(0xFF202D45)))
        Shell.GRAPHITE -> Brush.linearGradient(listOf(Color(0xFF465361), Color(0xFF303B48), Color(0xFF1F2935)))
    }
    val tileBrush = when (tileFinish) {
        DeckTileFinish.THEME -> themeBrush
        DeckTileFinish.GLASS -> Brush.linearGradient(listOf(skin.surface.copy(alpha = .82f), skin.surface.copy(alpha = .52f), skin.bg.copy(alpha = .78f)))
        DeckTileFinish.EDGE -> Brush.verticalGradient(listOf(skin.surface.copy(alpha = .94f), skin.bg.copy(alpha = .92f)))
        DeckTileFinish.NEON -> Brush.radialGradient(listOf(accent.copy(alpha = .42f), skin.surface, skin.bg))
    }

    Box(
        modifier = Modifier
            .width(cardWidth)
            .height(cardHeight)
            .zIndex(if (focused) 2f else 0f)
            .focusRequester(focusRequester)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocused(item.source)
            }
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown) {
                    when (event.key) {
                        Key.DirectionLeft -> onMoveLeft()
                        Key.DirectionRight -> onMoveRight()
                        else -> false
                    }
                } else {
                    false
                }
            }
            .graphicsLayer { scaleX = focusScale; scaleY = focusScale }
            .shadow(
                elevation = if (focused && focusEffects) 22.dp else 2.dp,
                shape = shape,
                ambientColor = accent.copy(alpha = if (focused) .72f else .12f),
                spotColor = accent.copy(alpha = if (focused) .58f else .08f)
            )
            .clip(shape)
            .background(tileBrush)
            .then(
                Modifier.border(
                    width = if (focused) 2.dp else if (tileFinish == DeckTileFinish.EDGE) 1.5.dp else 1.dp,
                    color = when (tileFinish) {
                        DeckTileFinish.EDGE -> accent.copy(alpha = if (focused) 1f else .68f)
                        DeckTileFinish.NEON -> accent.copy(alpha = if (focused) 1f else .42f)
                        else -> if (focused) accent else Color.White.copy(alpha = .16f)
                    },
                    shape = shape
                )
            )
            .tvLongClickable(onClick = onClick, onLongClick = onLongClick)
            .focusable()
    ) {
        if (showBanner && banner != null) {
            Image(
                bitmap = banner!!,
                contentDescription = item.label,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                Modifier.fillMaxSize().background(
                    Brush.radialGradient(
                        colors = listOf(accent.copy(alpha = if (focused) .30f else .16f), Color.Transparent),
                        radius = 220f
                    )
                )
            )
            item.icon?.let { icon ->
                Image(
                    bitmap = icon,
                    contentDescription = item.label,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(bottom = if (showLabel) 14.dp else 0.dp)
                        .size(when (tileSize) {
                            TileSize.S -> 38.dp
                            TileSize.M -> 44.dp
                            TileSize.L -> 50.dp
                        })
                        .clip(RoundedCornerShape(10.dp))
                )
            }
        }
        Box(
            Modifier.fillMaxWidth().height(1.dp).align(Alignment.TopCenter)
                .background(Color.White.copy(alpha = if (focused) .34f else .12f))
        )
        Box(Modifier.fillMaxSize().padding(2.dp).clip(shape).border(1.dp, Color.White.copy(alpha = if (focused) .24f else .09f), shape))
        Box(Modifier.align(Alignment.TopEnd).padding(top = 1.dp, end = 12.dp).width(46.dp).height(2.dp).clip(RoundedCornerShape(50)).background(accent.copy(alpha = if (focused) .95f else .42f)))
        if (showLabel) {
            Text(
                text = item.label,
                color = if (focused) Color.White else Color.White.copy(alpha = .84f),
                fontSize = if (tileSize == TileSize.L) 12.sp else 11.sp,
                fontWeight = if (focused) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 9.dp, bottom = 7.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = .46f))
                    .padding(horizontal = 7.dp, vertical = 4.dp)
            )
        }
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
            Box(
                Modifier.size(58.dp).clip(CircleShape).background(Color(0xFF292A2B)),
                contentAlignment = Alignment.Center
            ) {
                Text("✦", color = DeckAccent, fontSize = 28.sp)
            }
            Text(title, color = DeckText, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 17.dp))
            Text(message, color = DeckMuted, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 7.dp))
        }
    }
}
