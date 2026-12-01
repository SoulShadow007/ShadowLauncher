package com.slimbox.pulselauncher

import kotlinx.coroutines.delay

import androidx.compose.ui.input.key.type

import androidx.compose.ui.input.key.onPreviewKeyEvent

import androidx.compose.ui.input.key.key

import androidx.compose.ui.input.key.KeyEventType

import androidx.compose.ui.input.key.Key

import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height

import androidx.compose.foundation.layout.aspectRatio

import androidx.compose.foundation.layout.BoxWithConstraints

import androidx.compose.animation.core.tween

import androidx.compose.animation.togetherWith

import androidx.compose.animation.slideOutVertically

import androidx.compose.animation.slideInVertically

import androidx.compose.animation.fadeOut

import androidx.compose.animation.fadeIn

import androidx.compose.animation.AnimatedContent

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex

private data class LibraryAppItem(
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

private enum class LibraryTileSize(val title: String, val columns: Int, val rows: Int) {
    SMALL("Маленькие", 6, 4),
    MEDIUM("Средние", 5, 3),
    LARGE("Большие", 4, 2)
}

private enum class LibrarySort(val title: String) {
    AZ("А–Я"), ZA("Я–А"), INSTALLED("Сначала новые"), FREQUENT("Часто запускаемые"), SOURCE("Системный");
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
    showPinnedOnly: Boolean = false,
    showSystemApps: Boolean = true,
    appSortMode: String = "DEFAULT",
    onLaunch: (InstalledApp) -> Unit,
    onOpenMenu: (InstalledApp, FocusRequester, Boolean) -> Unit
) {
    var filter by remember { mutableStateOf(LibraryFilter.ALL) }
    var sort by remember(appSortMode) {
        mutableStateOf(
            when (appSortMode) {
                "AZ" -> LibrarySort.AZ
                "ZA" -> LibrarySort.ZA
                else -> LibrarySort.SOURCE
            }
        )
    }
    var searchOpen by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var libraryPage by remember { mutableIntStateOf(0) }
    var libraryPageCount by remember { mutableIntStateOf(1) }
    val context = LocalContext.current
    val libraryPrefs = remember { context.getSharedPreferences("gedyhome_slimbox_ru", android.content.Context.MODE_PRIVATE) }
    var tileSize by remember {
        mutableStateOf(
            runCatching {
                LibraryTileSize.valueOf(libraryPrefs.getString("shadowdeck_library_tile_size", LibraryTileSize.MEDIUM.name) ?: LibraryTileSize.MEDIUM.name)
            }.getOrDefault(LibraryTileSize.MEDIUM)
        )
    }

    BackHandler(enabled = searchOpen) {
        searchOpen = false
        query = ""
    }

    val libraryItems = remember(apps, pinnedPackages, hiddenPackages, launchCounts) {
        apps.map { app ->
            LibraryAppItem(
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
    val visibleItems = remember(libraryItems, filter, sort, query, showPinnedOnly, showSystemApps) {
        val normalizedQuery = query.trim().lowercase(java.util.Locale.ROOT)
        val filtered = libraryItems.filter { item ->
            val matchesFilter = when (filter) {
                LibraryFilter.ALL -> !item.isHidden
                LibraryFilter.FAVORITES -> item.isFavorite && !item.isHidden
                LibraryFilter.USER -> !item.isSystemApp && !item.isHidden
                LibraryFilter.SYSTEM -> showSystemApps && item.isSystemApp && !item.isHidden
                LibraryFilter.HIDDEN -> item.isHidden
            }
            val matchesGlobalPreferences =
                (!showPinnedOnly || item.isFavorite) && (showSystemApps || !item.isSystemApp)
            matchesFilter && matchesGlobalPreferences &&
                (normalizedQuery.isBlank() || item.label.lowercase(java.util.Locale.ROOT).contains(normalizedQuery))
        }
        when (sort) {
            LibrarySort.AZ -> filtered.sortedBy { it.label.lowercase(java.util.Locale.ROOT) }
            LibrarySort.ZA -> filtered.sortedByDescending { it.label.lowercase(java.util.Locale.ROOT) }
            LibrarySort.INSTALLED -> filtered.sortedByDescending { it.firstInstallTime }
            LibrarySort.FREQUENT -> filtered.sortedWith(
                compareByDescending<LibraryAppItem> { it.launchCount }
                    .thenBy { it.label.lowercase(java.util.Locale.ROOT) }
            )
            LibrarySort.SOURCE -> filtered
        }
    }

    Column(Modifier.fillMaxSize()) {
        LibraryTopBar(
            filter = filter, onFilter = { filter = it }, sort = sort, onSort = { sort = sort.next() },
            searchOpen = searchOpen, query = query, onQuery = { query = it },
            onToggleSearch = {
                searchOpen = !searchOpen
                if (!searchOpen) query = ""
            },
            count = visibleItems.size, totalCount = apps.size,
            currentPage = libraryPage, totalPages = libraryPageCount, tileSize = tileSize,
            onTileSize = { selected -> tileSize = selected; libraryPrefs.edit().putString("shadowdeck_library_tile_size", selected.name).apply() }, skin = skin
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
            PagedLibraryGrid(
                modifier = Modifier.fillMaxWidth().weight(1f),
                items = visibleItems,
                tileSize = tileSize,
                skin = skin,
                focusEffects = focusEffects,
                onLaunch = onLaunch,
                onOpenMenu = onOpenMenu,
                onPageInfo = { page, total -> libraryPage = page + 1; libraryPageCount = total }
            )
        }
    }
}

@Composable
private fun LibraryTopBar(
    filter: LibraryFilter, onFilter: (LibraryFilter) -> Unit,
    sort: LibrarySort, onSort: () -> Unit,
    searchOpen: Boolean, query: String, onQuery: (String) -> Unit,
    onToggleSearch: () -> Unit, count: Int, totalCount: Int,
    currentPage: Int, totalPages: Int, tileSize: LibraryTileSize,
    onTileSize: (LibraryTileSize) -> Unit, skin: Skin
) {
    val searchFocusRequester = remember { FocusRequester() }
    LaunchedEffect(searchOpen) {
        if (searchOpen) {
            runCatching { searchFocusRequester.requestFocus() }
        }
    }

    Column(
        Modifier.fillMaxWidth().padding(start = 2.dp, end = 2.dp, bottom = 5.dp)
            .background(Color.Black.copy(alpha = .18f), RoundedCornerShape(16.dp))
            .border(1.dp, skin.line.copy(alpha = .48f), RoundedCornerShape(16.dp))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            LibraryFilter.entries.forEach { option ->
                LibraryChip(option.title, filter == option, skin.accent, skin.text) { onFilter(option) }
            }
            LibraryTileSizeSelector(tileSize, skin) { onTileSize(it) }
            Spacer(Modifier.weight(1f))
            LibraryChip("Сортировка · ${sort.title}", false, skin.accent, skin.text, onSort)
            LibraryChip(if (searchOpen) "Закрыть поиск" else "⌕ Поиск", searchOpen, skin.accent, skin.text, onToggleSearch)
            val pageText = if (totalPages > 1) "Стр. $currentPage / $totalPages · " else ""
            Text("$pageText$count из $totalCount", color = skin.dim, fontSize = 10.sp, fontWeight = FontWeight.Medium)
        }
        if (searchOpen) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicTextField(
                    value = query,
                    onValueChange = onQuery,
                    singleLine = true,
                    cursorBrush = SolidColor(skin.accent),
                    textStyle = androidx.compose.ui.text.TextStyle(color = skin.text, fontSize = 13.sp),
                    keyboardOptions = KeyboardOptions.Default,
                    modifier = Modifier.weight(1f).focusRequester(searchFocusRequester).padding(vertical = 3.dp),
                    decorationBox = { inner ->
                        Box {
                            if (query.isEmpty()) Text("Название приложения…", color = skin.faint, fontSize = 13.sp)
                            inner()
                        }
                    }
                )
                if (query.isNotEmpty()) {
                    var clearFocused by remember { mutableStateOf(false) }
                    Box(
                        Modifier.padding(horizontal = 6.dp)
                            .clip(CircleShape)
                            .background(if (clearFocused) skin.accent.copy(alpha = .24f) else Color.White.copy(alpha = .06f))
                            .border(
                                if (clearFocused) 1.5.dp else 1.dp,
                                if (clearFocused) skin.accent else Color.White.copy(alpha = .12f),
                                CircleShape
                            )
                            .onFocusChanged { clearFocused = it.isFocused }
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { onQuery("") }
                            )
                            .padding(horizontal = 9.dp, vertical = 2.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("×", color = if (clearFocused) Color.White else skin.dim, fontSize = 16.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryTileSizeSelector(
    selectedSize: LibraryTileSize,
    skin: Skin,
    onSelect: (LibraryTileSize) -> Unit
) {
    val shape = RoundedCornerShape(10.dp)
    Row(
        Modifier.clip(shape)
            .background(Color.White.copy(alpha = .035f))
            .border(1.dp, skin.line.copy(alpha = .65f), shape)
            .padding(2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        LibraryTileSize.entries.forEach { option ->
            var focused by remember { mutableStateOf(false) }
            val active = selectedSize == option
            Box(
                Modifier.clip(RoundedCornerShape(7.dp))
                    .background(
                        when {
                            focused -> skin.accent.copy(alpha = .28f)
                            active -> skin.accent.copy(alpha = .20f)
                            else -> Color.Transparent
                        }
                    )
                    .border(
                        if (focused) 1.dp else 1.dp,
                        if (focused || active) skin.accent.copy(alpha = if (focused) .95f else .62f)
                        else Color.Transparent,
                        RoundedCornerShape(7.dp)
                    )
                    .onFocusChanged { focused = it.isFocused }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { onSelect(option) }
                    )
                    .padding(horizontal = 9.dp, vertical = 5.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    when (option) {
                        LibraryTileSize.SMALL -> "S"
                        LibraryTileSize.MEDIUM -> "M"
                        LibraryTileSize.LARGE -> "L"
                    },
                    color = if (active || focused) skin.text else skin.dim,
                    fontSize = 10.sp,
                    fontWeight = if (active || focused) FontWeight.Bold else FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun LibraryChip(text: String, selected: Boolean, accent: Color, textColor: Color, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(30.dp)
    Box(
        Modifier.clip(shape)
            .background(
                when {
                    focused -> accent.copy(alpha = .24f)
                    selected -> accent.copy(alpha = .16f)
                    else -> Color.White.copy(alpha = .045f)
                }
            )
            .border(
                if (focused || selected) 1.5.dp else 1.dp,
                if (focused || selected) accent.copy(alpha = .9f) else Color.White.copy(alpha = .10f),
                shape
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(
            text,
            color = if (focused || selected) textColor else textColor.copy(alpha = .78f),
            fontSize = 10.sp,
            fontWeight = if (focused || selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun PagedLibraryGrid(
    modifier: Modifier = Modifier,
    items: List<LibraryAppItem>,
    tileSize: LibraryTileSize,
    skin: Skin,
    focusEffects: Boolean,
    onLaunch: (InstalledApp) -> Unit,
    onOpenMenu: (InstalledApp, FocusRequester, Boolean) -> Unit,
    onPageInfo: (Int, Int) -> Unit
) {
    var currentPage by remember { mutableIntStateOf(0) }
    var pageDirection by remember { mutableIntStateOf(1) }
    var pendingFocusSlot by remember { mutableIntStateOf(-1) }

    Column(modifier) {
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            val horizontalPadding = 16.dp
            val verticalPadding = 14.dp
            val horizontalSpacing = 16.dp
            val verticalSpacing = 16.dp
            val indicatorReserve = 22.dp
            val usableWidth = (maxWidth - horizontalPadding * 2 - indicatorReserve).coerceAtLeast(1.dp)
            // Fixed layouts per user choice: S 6x4, M 5x3, L 4x2.
            val columns = tileSize.columns
            val rows = tileSize.rows
            val cardWidth = (
                usableWidth - horizontalSpacing * (columns - 1)
            ) / columns
            val cardHeight = cardWidth * (9f / 16f)
            val labelHeight = 24.dp
            val slotHeight = cardHeight + labelHeight
            val pageCapacity = columns * rows
            val pages = remember(items, pageCapacity) { items.chunked(pageCapacity) }

            LaunchedEffect(items, pageCapacity, tileSize) {
                currentPage = 0
                pendingFocusSlot = -1
            }
            LaunchedEffect(pages.size) {
                if (pages.isNotEmpty() && currentPage > pages.lastIndex) {
                    currentPage = pages.lastIndex
                }
            }

            val safePage = currentPage.coerceIn(0, (pages.size - 1).coerceAtLeast(0))
            LaunchedEffect(safePage, pages.size) {
                onPageInfo(safePage, pages.size.coerceAtLeast(1))
            }

            if (pages.isNotEmpty()) {
                Row(
                    Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AnimatedContent(
                        targetState = safePage,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        transitionSpec = {
                            val direction = pageDirection
                            (slideInVertically(tween(220)) { height -> direction * (height / 3) } + fadeIn(tween(180)))
                                .togetherWith(
                                    slideOutVertically(tween(180)) { height -> -direction * (height / 3) } + fadeOut(tween(140))
                                )
                        },
                        label = "libraryGridPage"
                    ) { pageIndex ->
                        val pageItems = pages.getOrNull(pageIndex).orEmpty()
                        val slotRequesters = remember(pageIndex, pageCapacity) {
                            List(pageCapacity) { FocusRequester() }
                        }

                        if (pageIndex == safePage) {
                            LaunchedEffect(pageIndex, pendingFocusSlot, pageItems.size) {
                                if (pendingFocusSlot >= 0 && pageItems.isNotEmpty()) {
                                    val target = pendingFocusSlot.coerceIn(0, pageItems.lastIndex)
                                    delay(260L)
                                    runCatching { slotRequesters[target].requestFocus() }
                                    pendingFocusSlot = -1
                                }
                            }
                        }

                        val rowChunks = pageItems.chunked(columns)
                        Column(
                            Modifier.fillMaxSize().focusGroup().padding(
                                start = horizontalPadding,
                                end = horizontalPadding,
                                top = verticalPadding,
                                bottom = verticalPadding
                            ),
                            verticalArrangement = Arrangement.spacedBy(verticalSpacing, Alignment.CenterVertically)
                        ) {
                            rowChunks.forEachIndexed { rowIndex, rowItems ->
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(horizontalSpacing, Alignment.CenterHorizontally),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    rowItems.forEachIndexed { columnIndex, item ->
                                        val localIndex = rowIndex * columns + columnIndex
                                        val requester = slotRequesters[localIndex]
                                        val isLastRow = rowIndex == rowChunks.lastIndex

                                        AppGridTile16x9(
                                            item = item,
                                            skin = skin,
                                            cardWidth = cardWidth,
                                            cardHeight = cardHeight,
                                            focusEffects = focusEffects,
                                            focusRequester = requester,
                                            onMoveUp = {
                                                if (rowIndex > 0) {
                                                    val targetIndex = (rowIndex - 1) * columns + columnIndex
                                                    runCatching { slotRequesters[targetIndex].requestFocus() }
                                                    true
                                                } else if (pageIndex > 0) {
                                                    pageDirection = -1
                                                    currentPage = pageIndex - 1
                                                    pendingFocusSlot = (
                                                        (rows - 1) * columns + columnIndex
                                                    ).coerceAtMost(pages[pageIndex - 1].lastIndex)
                                                    true
                                                } else {
                                                    // Let normal focus search move from the first row to the top controls.
                                                    false
                                                }
                                            },
                                            onMoveDown = {
                                                if (!isLastRow) {
                                                    val nextRowCount = rowChunks[rowIndex + 1].size
                                                    val targetIndex = (rowIndex + 1) * columns + columnIndex.coerceAtMost(nextRowCount - 1)
                                                    runCatching { slotRequesters[targetIndex].requestFocus() }
                                                    true
                                                } else if (pageIndex < pages.lastIndex) {
                                                    pageDirection = 1
                                                    currentPage = pageIndex + 1
                                                    pendingFocusSlot = columnIndex
                                                    true
                                                } else {
                                                    // Keep focus on the last row; there is no page below.
                                                    true
                                                }
                                            },
                                            onClick = { onLaunch(item.source) },
                                            onLongClick = { focus, fromKeyHold ->
                                                onOpenMenu(item.source, focus, fromKeyHold)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (pages.size > 1) {
                        Column(
                            Modifier.width(indicatorReserve).fillMaxHeight().padding(end = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterVertically),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            pages.indices.forEach { index ->
                                val active = index == safePage
                                Box(
                                    Modifier.width(5.dp)
                                        .height(if (active) 22.dp else 6.dp)
                                        .clip(CircleShape)
                                        .background(if (active) skin.accent else Color.White.copy(alpha = .24f))
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppGridTile16x9(
    item: LibraryAppItem,
    skin: Skin,
    cardWidth: androidx.compose.ui.unit.Dp,
    cardHeight: androidx.compose.ui.unit.Dp,
    focusEffects: Boolean,
    focusRequester: FocusRequester,
    onMoveUp: () -> Boolean,
    onMoveDown: () -> Boolean,
    onClick: () -> Unit,
    onLongClick: (FocusRequester, Boolean) -> Unit
) {
    var focused by remember(item.packageName) { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (focused && focusEffects) 1.07f else 1f,
        animationSpec = spring(dampingRatio = .72f, stiffness = 330f),
        label = "libraryTileScale"
    )
    val accent = item.accentColor ?: skin.accent
    val context = LocalContext.current
    var banner by remember(item.packageName) { mutableStateOf(item.banner) }
    LaunchedEffect(item.packageName) {
        if (banner == null) banner = loadAppBanner(context, item.source)
    }
    // Theme-specific silhouettes and vivid fallback surfaces, retaining the existing 16:9 grid cells.
    val shape = when (skin.shell) {
        Shell.DECO -> CutCornerShape(topStart = 12.dp, bottomEnd = 12.dp)
        Shell.CINEMA -> RoundedCornerShape(8.dp)
        Shell.REELO_CINEMA -> RoundedCornerShape(14.dp)
        Shell.OCEAN -> RoundedCornerShape(22.dp)
        Shell.PLAYSTATION -> CutCornerShape(8.dp)
        Shell.TVOS -> RoundedCornerShape(24.dp)
        Shell.GRAPHITE -> RoundedCornerShape(16.dp)
    }
    val tileBackground = when (skin.shell) {
        Shell.DECO -> Brush.linearGradient(listOf(Color(0xFF59452C), Color(0xFF352719), Color(0xFF21180F)))
        Shell.CINEMA -> Brush.verticalGradient(listOf(Color(0xFF7A2638), Color(0xFF481827), Color(0xFF28101A)))
        Shell.REELO_CINEMA -> Brush.linearGradient(listOf(Color(0xFF55515C), Color(0xFF35313D), Color(0xFF211F29)))
        Shell.OCEAN -> Brush.linearGradient(listOf(Color(0xFF187B98), Color(0xFF10536E), Color(0xFF0A344A)))
        Shell.PLAYSTATION -> Brush.linearGradient(listOf(Color(0xFF315CC4), Color(0xFF233F91), Color(0xFF17295F)))
        Shell.TVOS -> Brush.verticalGradient(listOf(Color(0xFF596985), Color(0xFF34445F), Color(0xFF202D45)))
        Shell.GRAPHITE -> Brush.linearGradient(listOf(Color(0xFF465361), Color(0xFF303B48), Color(0xFF1F2935)))
    }

    Column(
        Modifier.width(cardWidth)
            .zIndex(if (focused) 2f else 0f)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .focusRequester(focusRequester)
            .onFocusChanged { focused = it.isFocused }
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown) {
                    when (event.key) {
                        Key.DirectionUp -> onMoveUp()
                        Key.DirectionDown -> onMoveDown()
                        else -> false
                    }
                } else false
            }
            .tvLongClickable(
                onClick = onClick,
                onLongClick = { fromKeyHold -> onLongClick(focusRequester, fromKeyHold) }
            )
            .focusable(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier.fillMaxWidth()
                .height(cardHeight)
                .shadow(
                    elevation = if (focused && focusEffects) 20.dp else 3.dp,
                    shape = shape,
                    ambientColor = accent.copy(alpha = if (focused) .68f else .12f),
                    spotColor = accent.copy(alpha = if (focused) .58f else .10f)
                )
                .clip(shape)
                .background(tileBackground)
                .border(
                    width = if (focused) 2.dp else 1.dp,
                    color = if (focused) accent else Color.White.copy(alpha = .14f),
                    shape = shape
                )
        ) {
            if (banner != null) {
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
                            colors = listOf(
                                accent.copy(alpha = if (focused) .34f else .16f),
                                Color.Transparent
                            ),
                            radius = 230f
                        )
                    )
                )
                item.icon?.let { icon ->
                    Image(
                        bitmap = icon,
                        contentDescription = item.label,
                        modifier = Modifier.align(Alignment.Center)
                            .padding(bottom = 16.dp)
                            .size((cardHeight * .48f).coerceIn(36.dp, 58.dp))
                            .clip(RoundedCornerShape(10.dp))
                    )
                }
            }

            Box(
                Modifier.fillMaxWidth().height(1.dp).align(Alignment.TopCenter)
                    .background(Color.White.copy(alpha = if (focused) .34f else .12f))
            )
            if (item.isFavorite) {
                Box(
                    Modifier.align(Alignment.TopEnd).padding(7.dp).size(19.dp).clip(CircleShape)
                        .background(Color(0xDD11151C))
                        .border(1.dp, accent.copy(alpha = .85f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text("★", color = accent, fontSize = 11.sp)
                }
            }
            Box(Modifier.fillMaxSize().padding(2.dp).clip(shape).border(1.dp, Color.White.copy(alpha = if (focused) .24f else .09f), shape))
            Box(Modifier.align(Alignment.TopEnd).padding(top = 1.dp, end = 12.dp).width(46.dp).height(2.dp).clip(RoundedCornerShape(50)).background(accent.copy(alpha = if (focused) .95f else .42f)))
            Text(
                text = item.label,
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.BottomStart)
                    .padding(start = 8.dp, bottom = 7.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = .46f))
                    .padding(horizontal = 7.dp, vertical = 4.dp)
                    .then(if (focused) Modifier.basicMarquee(iterations = Int.MAX_VALUE) else Modifier)
            )
        }
    }
}

@Composable
private fun LibraryEmptyState(title: String, message: String, accent: Color) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp)) {
            Box(
                Modifier.size(62.dp).clip(CircleShape).background(accent.copy(alpha = .12f))
                    .border(1.dp, accent.copy(alpha = .35f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text("⌕", color = accent, fontSize = 31.sp)
            }
            Text(title, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 16.dp))
            Text(message, color = Color(0xFF9A9DA5), fontSize = 12.sp, modifier = Modifier.padding(top = 7.dp))
        }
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
            val pkg = "preview.app.$index"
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
        onOpenMenu = { _, _, _ -> }
    )
}