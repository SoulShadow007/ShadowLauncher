package com.slimbox.pulselauncher

import android.os.SystemClock
import android.view.KeyEvent as AndroidKeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.focusGroup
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
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.basicMarquee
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay

private data class AppItem(
    val packageName: String,
    val label: String,
    val icon: ImageBitmap?,
    val banner: ImageBitmap?,
    val isSystemApp: Boolean,
    val isFavorite: Boolean,
    val isHidden: Boolean,
    val accentColor: Color?,
    val firstInstallTime: Long,
    val launchCount: Int,
    val source: InstalledApp
)

private enum class LibraryFilter(val title: String) {
    ALL("Все"), FAVORITES("Избранное"), USER("Приложения"), SYSTEM("Системные"), HIDDEN("Скрытые")
}

private enum class LibrarySort(val title: String) {
    AZ("А–Я"), INSTALLED("Сначала новые"), FREQUENT("Часто запускаемые");
    fun next(): LibrarySort = entries[(ordinal + 1) % entries.size]
}

@Composable
fun AppLibraryScreen(
    apps: List<InstalledApp>,
    pinnedPackages: Set<String>,
    hiddenPackages: Set<String>,
    launchCounts: Map<String, Int>,
    skin: Skin,
    focusEffects: Boolean,
    onLaunch: (InstalledApp) -> Unit,
    onOpenMenu: (InstalledApp) -> Unit
) {
    var filter by remember { mutableStateOf(LibraryFilter.ALL) }
    var sort by remember { mutableStateOf(LibrarySort.AZ) }
    var searchOpen by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }

    BackHandler(enabled = searchOpen) {
        searchOpen = false
        query = ""
    }

    val libraryItems = remember(apps, pinnedPackages, hiddenPackages, launchCounts) {
        apps.map { app ->
            AppItem(
                packageName = app.packageName,
                label = app.label,
                icon = app.icon,
                banner = app.banner,
                isSystemApp = app.isSystemApp,
                isFavorite = app.packageName in pinnedPackages,
                isHidden = app.packageName in hiddenPackages,
                accentColor = app.dominantColor,
                firstInstallTime = app.firstInstallTime,
                launchCount = launchCounts[app.packageName] ?: 0,
                source = app
            )
        }
    }
    val visibleItems = remember(libraryItems, filter, sort, query) {
        val normalizedQuery = query.trim().lowercase(java.util.Locale.ROOT)
        val filtered = libraryItems.filter { item ->
            val matchesFilter = when (filter) {
                LibraryFilter.ALL -> !item.isHidden
                LibraryFilter.FAVORITES -> item.isFavorite && !item.isHidden
                LibraryFilter.USER -> !item.isSystemApp && !item.isHidden
                LibraryFilter.SYSTEM -> item.isSystemApp && !item.isHidden
                LibraryFilter.HIDDEN -> item.isHidden
            }
            matchesFilter && (normalizedQuery.isBlank() || item.label.lowercase(java.util.Locale.ROOT).contains(normalizedQuery))
        }
        when (sort) {
            LibrarySort.AZ -> filtered.sortedBy { it.label.lowercase(java.util.Locale.ROOT) }
            LibrarySort.INSTALLED -> filtered.sortedByDescending { it.firstInstallTime }
            LibrarySort.FREQUENT -> filtered.sortedWith(compareByDescending<AppItem> { it.launchCount }.thenBy { it.label.lowercase(java.util.Locale.ROOT) })
        }
    }

    Column(Modifier.fillMaxSize()) {
        LibraryTopBar(
            filter = filter, onFilter = { filter = it }, sort = sort, onSort = { sort = sort.next() },
            searchOpen = searchOpen, query = query, onQuery = { query = it },
            onToggleSearch = { searchOpen = !searchOpen; if (searchOpen) query = "" },
            count = visibleItems.size, totalCount = apps.size, skin = skin
        )
        if (visibleItems.isEmpty()) {
            LibraryEmptyState(
                title = if (query.isNotBlank()) "Ничего не найдено" else when (filter) {
                    LibraryFilter.FAVORITES -> "Избранное пока пусто"
                    LibraryFilter.HIDDEN -> "Скрытых приложений нет"
                    else -> "Приложения не найдены"
                },
                message = if (query.isNotBlank()) "Попробуйте изменить поисковый запрос." else "Установленные приложения появятся здесь автоматически.",
                accent = skin.accent
            )
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 174.dp),
                modifier = Modifier.fillMaxWidth().weight(1f).focusGroup(),
                contentPadding = PaddingValues(start = 22.dp, end = 22.dp, top = 18.dp, bottom = 58.dp),
                horizontalArrangement = Arrangement.spacedBy(18.dp),
                verticalArrangement = Arrangement.spacedBy(22.dp)
            ) {
                items(visibleItems, key = { it.packageName }) { item ->
                    AppGridTile(item, skin, focusEffects, onClick = { onLaunch(item.source) }, onLongClick = { onOpenMenu(item.source) })
                }
            }
        }
    }
}

@Composable
private fun LibraryTopBar(
    filter: LibraryFilter, onFilter: (LibraryFilter) -> Unit,
    sort: LibrarySort, onSort: () -> Unit,
    searchOpen: Boolean, query: String, onQuery: (String) -> Unit,
    onToggleSearch: () -> Unit, count: Int, totalCount: Int, skin: Skin
) {
    Column(
        Modifier.fillMaxWidth().padding(start = 2.dp, end = 2.dp, bottom = 8.dp)
            .background(Color.Black.copy(alpha = .18f), RoundedCornerShape(18.dp))
            .border(1.dp, skin.line.copy(alpha = .55f), RoundedCornerShape(18.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LibraryFilter.entries.forEach { option ->
                LibraryChip(option.title, filter == option, skin.accent, skin.text) { onFilter(option) }
            }
            Spacer(Modifier.weight(1f))
            LibraryChip("Сортировка · ${sort.title}", false, skin.accent, skin.text, onSort)
            LibraryChip(if (searchOpen) "Закрыть поиск" else "⌕ Поиск", searchOpen, skin.accent, skin.text, onToggleSearch)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (searchOpen) {
                BasicTextField(
                    value = query, onValueChange = onQuery, singleLine = true,
                    textStyle = androidx.compose.ui.text.TextStyle(color = skin.text, fontSize = 14.sp),
                    keyboardOptions = KeyboardOptions.Default,
                    modifier = Modifier.weight(1f).padding(vertical = 5.dp),
                    decorationBox = { inner ->
                        Box {
                            if (query.isEmpty()) Text("Название приложения…", color = skin.faint, fontSize = 14.sp)
                            inner()
                        }
                    }
                )
                Text("×", color = skin.dim, fontSize = 20.sp, modifier = Modifier.clickable { onQuery("") }.padding(horizontal = 8.dp))
            } else {
                Text("БИБЛИОТЕКА ПРИЛОЖЕНИЙ", color = skin.faint, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                Spacer(Modifier.weight(1f))
            }
            Text("$count из $totalCount", color = skin.dim, fontSize = 11.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun LibraryChip(text: String, selected: Boolean, accent: Color, textColor: Color, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(30.dp)
    Box(
        Modifier.clip(shape)
            .background(when {
                focused -> accent.copy(alpha = .24f)
                selected -> accent.copy(alpha = .16f)
                else -> Color.White.copy(alpha = .045f)
            })
            .border(if (focused || selected) 1.5.dp else 1.dp,
                if (focused || selected) accent.copy(alpha = .9f) else Color.White.copy(alpha = .10f), shape)
            .clickable(onClick = onClick).focusable().onFocusChanged { focused = it.isFocused }
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(text, color = if (focused || selected) textColor else textColor.copy(alpha = .78f),
            fontSize = 10.sp, fontWeight = if (focused || selected) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1)
    }
}

@Composable
private fun AppGridTile(item: AppItem, skin: Skin, focusEffects: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    var focused by remember(item.packageName) { mutableStateOf(false) }
    var centerDownAt by remember(item.packageName) { mutableStateOf(0L) }
    var longPressHandled by remember(item.packageName) { mutableStateOf(false) }
    var pressCancelled by remember(item.packageName) { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (focused && focusEffects) 1.09f else 1f,
        animationSpec = spring(dampingRatio = .72f, stiffness = 330f), label = "libraryTileScale"
    )
    val accent = item.accentColor ?: skin.accent
    val shape = when (skin.shell) {
        Shell.DECO -> CutCornerShape(13.dp)
        Shell.CINEMA -> RoundedCornerShape(9.dp)
        Shell.REELO_CINEMA -> RoundedCornerShape(16.dp)
        Shell.OCEAN -> CircleShape
        Shell.PLAYSTATION -> RoundedCornerShape(18.dp)
        Shell.TVOS -> RoundedCornerShape(21.dp)
        Shell.GRAPHITE -> RoundedCornerShape(14.dp)
    }
    val tileBackground = when (skin.shell) {
        Shell.DECO -> Brush.linearGradient(listOf(Color(0xFF332719), Color(0xFF1C1711), Color(0xFF100D09)))
        Shell.CINEMA -> Brush.verticalGradient(listOf(Color(0xFF451321), Color(0xFF241019), Color(0xFF160A10)))
        Shell.REELO_CINEMA -> Brush.linearGradient(listOf(Color(0xFF302832), Color(0xFF1B1920), Color(0xFF111014)))
        Shell.OCEAN -> Brush.linearGradient(listOf(Color(0xFF14546A), Color(0xFF0D3547), Color(0xFF071F2B)))
        Shell.PLAYSTATION -> Brush.linearGradient(listOf(Color(0xFF203F88), Color(0xFF182B5A), Color(0xFF101B38)))
        Shell.TVOS -> Brush.verticalGradient(listOf(Color(0xFF3C465F), Color(0xFF202A40), Color(0xFF151B2A)))
        Shell.GRAPHITE -> Brush.linearGradient(listOf(Color(0xFF252D38), Color(0xFF191F29), Color(0xFF11151C)))
    }

    LaunchedEffect(centerDownAt) {
        if (centerDownAt != 0L) {
            delay(560L)
            if (centerDownAt != 0L && !longPressHandled) {
                longPressHandled = true
                onLongClick()
                centerDownAt = 0L
            }
        }
    }

    Column(
        Modifier.fillMaxWidth().zIndex(if (focused) 2f else 0f)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .onFocusChanged {
                focused = it.isFocused
                if (!it.isFocused && centerDownAt != 0L) { centerDownAt = 0L; pressCancelled = true }
            }
            .focusable()
            .onPreviewKeyEvent { event ->
                val keyCode = event.nativeKeyEvent.keyCode
                if (keyCode == AndroidKeyEvent.KEYCODE_MENU && event.type == KeyEventType.KeyDown) {
                    onLongClick()
                    true
                } else if (event.key != Key.DirectionCenter && event.key != Key.Enter && event.key != Key.NumPadEnter) false
                else when (event.type) {
                    KeyEventType.KeyDown -> {
                        if (centerDownAt == 0L) { longPressHandled = false; pressCancelled = false; centerDownAt = SystemClock.elapsedRealtime() }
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
            .clickable(onClick = onClick)
            .padding(horizontal = 5.dp, vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier.size(94.dp).shadow(
                if (focused) 18.dp else 4.dp, shape,
                ambientColor = accent.copy(alpha = if (focused) .55f else .12f),
                spotColor = accent.copy(alpha = if (focused) .62f else .10f)
            ).clip(shape)
                .background(if (focused) Brush.linearGradient(listOf(accent.copy(alpha = .38f), Color(0xFF202630), Color(0xFF11161E))) else tileBackground)
                .border(if (focused) 2.dp else 1.dp, if (focused) accent.copy(alpha = .98f) else Color.White.copy(alpha = .13f), shape),
            contentAlignment = Alignment.Center
        ) {
            item.icon?.let { icon -> Image(bitmap = icon, contentDescription = item.label, modifier = Modifier.size(62.dp)) }
            if (item.isFavorite) {
                Box(
                    Modifier.align(Alignment.TopEnd).padding(6.dp).size(19.dp).clip(CircleShape)
                        .background(Color(0xDD11151C)).border(1.dp, accent.copy(alpha = .8f), CircleShape),
                    contentAlignment = Alignment.Center
                ) { Text("★", color = accent, fontSize = 11.sp) }
            }
        }
        Text(
            text = item.label, color = if (focused) Color.White else skin.text.copy(alpha = .88f),
            fontSize = 11.sp, fontWeight = if (focused) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().padding(top = 9.dp, start = 2.dp, end = 2.dp)
                .then(if (focused) Modifier.basicMarquee(iterations = Int.MAX_VALUE) else Modifier),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
    }
}

@Composable
private fun LibraryEmptyState(title: String, message: String, accent: Color) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp)) {
            Box(Modifier.size(62.dp).clip(CircleShape).background(accent.copy(alpha = .12f))
                .border(1.dp, accent.copy(alpha = .35f), CircleShape), contentAlignment = Alignment.Center) {
                Text("⌕", color = accent, fontSize = 31.sp)
            }
            Text(title, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 16.dp))
            Text(message, color = Color(0xFF9A9DA5), fontSize = 12.sp, modifier = Modifier.padding(top = 7.dp))
        }
    }
}

@Composable
fun AppContextMenuDialog(
    app: InstalledApp, isFavorite: Boolean, isHidden: Boolean, accent: Color,
    onToggleFavorite: () -> Unit, onToggleHidden: () -> Unit,
    onDetails: () -> Unit, onUninstall: () -> Unit, onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.width(410.dp).clip(RoundedCornerShape(22.dp)).background(Color(0xF21A1F28))
                .border(1.dp, Color.White.copy(alpha = .15f), RoundedCornerShape(22.dp)).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(bitmap = app.icon, contentDescription = null, modifier = Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)))
                Column(Modifier.weight(1f).padding(start = 13.dp)) {
                    Text(app.label, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(app.packageName, color = Color(0xFF929AA7), fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.height(2.dp))
            ContextMenuAction(if (isFavorite) "Убрать из избранного" else "Добавить на главный экран", if (isFavorite) "−" else "＋", accent, onToggleFavorite)
            ContextMenuAction(if (isHidden) "Показать в библиотеке" else "Скрыть из библиотеки", if (isHidden) "◉" else "⊘", accent, onToggleHidden)
            ContextMenuAction("Информация о приложении", "ⓘ", accent, onDetails)
            if (!app.isSystemApp) ContextMenuAction("Удалить приложение", "×", Color(0xFFFF7777), onUninstall)
            ContextMenuAction("Закрыть", "↩", accent, onDismiss)
        }
    }
}

@Composable
private fun ContextMenuAction(label: String, symbol: String, accent: Color, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(11.dp)
    Row(
        Modifier.fillMaxWidth().height(44.dp).clip(shape)
            .background(if (focused) accent.copy(alpha = .16f) else Color.White.copy(alpha = .045f))
            .border(if (focused) 1.5.dp else 1.dp, if (focused) accent else Color.White.copy(alpha = .08f), shape)
            .clickable(onClick = onClick).focusable().onFocusChanged { focused = it.isFocused }
            .padding(horizontal = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(symbol, color = accent, fontSize = 17.sp, modifier = Modifier.width(30.dp))
        Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}


@Preview(showBackground = true, widthDp = 1280, heightDp = 720)
@Composable
private fun AppLibraryScreenPreview() {
    val icon = remember { ImageBitmap(96, 96) }
    val demoApps = remember {
        listOf(
            "YouTube", "Kodi", "Настройки", "Play Маркет", "Браузер", "Файлы",
            "Галерея", "Музыка", "Погода", "Камера", "Проводник", "Калькулятор"
        ).mapIndexed { index, label ->
            val pkg = "preview.app." + index
            InstalledApp(
                label = label,
                packageName = pkg,
                icon = icon,
                banner = null,
                dominantColor = Color(0xFFD6BD83),
                isSystemApp = index % 3 == 0,
                bannerBg = Color(0xFF252D38),
                firstInstallTime = 1_700_000_000_000L + index * 1000L
            )
        }
    }
    AppLibraryScreen(
        apps = demoApps,
        pinnedPackages = setOf("preview.app.0", "preview.app.3"),
        hiddenPackages = emptySet(),
        launchCounts = mapOf("preview.app.0" to 12, "preview.app.1" to 4),
        skin = skinFor(Shell.GRAPHITE),
        focusEffects = true,
        onLaunch = {},
        onOpenMenu = {}
    )
}

@Preview(showBackground = true, widthDp = 520, heightDp = 560)
@Composable
private fun AppContextMenuDialogPreview() {
    val app = remember {
        InstalledApp(
            label = "YouTube",
            packageName = "com.google.android.youtube.tv",
            icon = ImageBitmap(96, 96),
            banner = null,
            dominantColor = Color(0xFFD6BD83),
            isSystemApp = false,
            bannerBg = Color(0xFF252D38)
        )
    }
    AppContextMenuDialog(
        app = app,
        isFavorite = true,
        isHidden = false,
        accent = Color(0xFFD6BD83),
        onToggleFavorite = {},
        onToggleHidden = {},
        onDetails = {},
        onUninstall = {},
        onDismiss = {}
    )
}
