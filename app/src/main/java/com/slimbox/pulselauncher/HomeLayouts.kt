@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.slimbox.pulselauncher

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage

private val PAD = 44.dp

/** Всё, что нужно главному экрану. */
class HomeCtx(
    val skin: Skin,
    val st: LauncherSettings,
    val accent: Color,
    val apps: List<InstalledApp>,
    val focused: InstalledApp?,
    val contentFocus: FocusRequester,
    val focusCoordinator: LauncherFocusCoordinator,
    val isLoading: Boolean,
    val recents: List<InstalledApp>,
    val previewItems: List<AppPreviewItem>,
    val selectedPreview: AppPreviewItem?,
    val isPreviewFocused: Boolean,
    val showPreviewShelf: Boolean,
    val onPreviewFocused: (AppPreviewItem?) -> Unit,
    val previewMode: PreviewMode,
    val previewLoading: Boolean,
    val previewMessage: String,
    val onPreviewClick: (AppPreviewItem) -> Unit,
    val onFocused: (InstalledApp, HomeFocusZone) -> Unit,
    val onLaunch: (InstalledApp) -> Unit,
    val reeloNativeInstalled: Boolean,
    val tvListingsGranted: Boolean,
    val onRequestTvListingsPermission: () -> Unit,
    val onOpenReelo: () -> Unit,
    val onMenu: (InstalledApp) -> Unit,
    val openApps: () -> Unit,
    val statusRow: @Composable () -> Unit,
    val timeStr: String,
    val dateStr: String,
    val greeting: String,
    val onOpenSettings: () -> Unit,
    val weatherSlot: @Composable () -> Unit
)

/** Главный экран. Всё прижато к низу: ряд плиток (или две строки у Xbox и Метро) и строка показателей. */
@Composable
fun ColumnScope.HomeContent(c: HomeCtx) {
    if (c.skin.shell == Shell.REELO_CINEMA) {
        ReeloCinemaHome(c)
        return
    }
    if (c.apps.isEmpty()) {
        EmptyHome(c)
        return
    }
    when (c.skin.home) {
        HomeLayout.ROW -> RowHome(c)
        HomeLayout.GRID2 -> GridHome(c)
    }
}

@Composable
private fun Tile(
    c: HomeCtx,
    app: InstalledApp,
    index: Int,
    focusRequester: FocusRequester? = null,
    upFocusRequester: FocusRequester? = null,
    downFocusRequester: FocusRequester? = null
) {
    // Входной requester привязывается к первой видимой карточке, а не к index 0:
    // после горизонтальной прокрутки первый элемент может быть удалён из Compose-дерева.
    // UP/DOWN между полками задаются явно, внутри полки LEFT/RIGHT остаются штатными.
    Box {
    AppTile(
        app = app,
        st = c.st,
        skin = c.skin,
        tileAccent = resolveAccent(c.st.accent, c.skin, app.dominantColor),
        focusRequester = focusRequester,
        upFocusRequester = upFocusRequester,
        downFocusRequester = downFocusRequester,
        autoBringIntoView = false,
        onFocused = { c.onFocused(app, HomeFocusZone.APP_TILE) },
        onClick = { c.onLaunch(app) },
        onLongClick = { c.onMenu(app) }
    )
    }
}

@Composable
private fun HeroPanel(c: HomeCtx, app: InstalledApp?, showHint: Boolean) {
    val skin = c.skin
    val shape = RoundedCornerShape(28.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = PAD)
            .height(224.dp)
            .clip(shape)
            .background(skin.surface)
            .border(1.dp, skin.line.copy(alpha = 0.9f), shape)
    ) {
        if (app != null) {
            Image(
                bitmap = app.icon,
                contentDescription = null,
                modifier = Modifier.align(Alignment.CenterEnd).size(210.dp),
                alpha = 0.075f
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 34.dp, vertical = 26.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (app != null) {
                Box(
                    modifier = Modifier
                        .size(132.dp)
                        .clip(RoundedCornerShape(28.dp))
                        .background(app.dominantColor.copy(alpha = 0.20f))
                        .border(1.dp, app.dominantColor.copy(alpha = 0.48f), RoundedCornerShape(28.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Image(bitmap = app.icon, contentDescription = app.label, modifier = Modifier.size(88.dp))
                }
                Spacer(Modifier.width(30.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    if (app?.isSystemApp == true) "СИСТЕМНОЕ ПРИЛОЖЕНИЕ" else "ПРОДОЛЖИТЬ",
                    color = c.accent,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.2.sp
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    skin.title(app?.label ?: "Выберите приложение"),
                    color = skin.text,
                    fontSize = 48.sp,
                    fontFamily = skin.heading,
                    fontWeight = skin.headingWeight,
                    letterSpacing = if (skin.upperHeading) (skin.tracking / 2).sp else 0.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (showHint && c.st.showHint) {
                    Spacer(Modifier.height(9.dp))
                    Text("Нажмите ОК, чтобы запустить приложение", color = skin.dim, fontSize = 16.sp)
                }
            }
            if (app != null) {
                Column(horizontalAlignment = Alignment.End) {
                    Text("ВЫБРАНО", color = skin.faint, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp)
                    Spacer(Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(c.accent)
                            .padding(horizontal = 20.dp, vertical = 11.dp)
                    ) {
                        Text("ЗАПУСТИТЬ  ›", color = onColorFor(c.accent), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeSectionHeader(c: HomeCtx) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = PAD),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "МОИ ПРИЛОЖЕНИЯ",
            color = c.skin.text,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 2.sp
        )
        Spacer(Modifier.width(12.dp))
        Text(
            c.apps.size.toString().padStart(2, '0'),
            color = c.accent,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.weight(1f))
        Text("ОК  ·  ВЫБРАТЬ     MENU  ·  НАСТРОЙКИ", color = c.skin.faint, fontSize = 11.sp, letterSpacing = 1.sp)
    }
}

@Composable
private fun ColumnScope.EmptyHome(c: HomeCtx) {
    val skin = c.skin
    Spacer(Modifier.weight(1f))
    Column(Modifier.padding(horizontal = PAD)) {
        Text(
            skin.title("Главная пуста"),
            color = skin.text,
            fontSize = 36.sp,
            fontFamily = skin.heading,
            fontWeight = skin.headingWeight
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "Откройте «Приложения», удерживайте ОК на нужном приложении и выберите «Добавить на главную».",
            color = skin.dim,
            fontSize = 15.sp
        )
        Spacer(Modifier.height(18.dp))
        Box(Modifier.width(360.dp)) {
            SkinButton("Открыть «Приложения»", c.accent, focusRequester = c.contentFocus) { c.openApps() }
        }
        Spacer(Modifier.height(24.dp))
    }
    c.statusRow()
}

@Composable
private fun LoadingBox(c: HomeCtx) {
    Box(Modifier.padding(horizontal = PAD, vertical = 24.dp)) { CircularProgressIndicator(color = c.accent) }
}

// ------------------------------------------------------------ компактный главный экран

@Composable
private fun ColumnScope.RowHome(c: HomeCtx) {
    val showRecentRow = c.st.showRecent && c.recents.isNotEmpty()
    val recentState = rememberLazyListState()
    val favoritesState = rememberLazyListState()
    val topSpacerWeight by animateFloatAsState(
        targetValue = if (showRecentRow) 0.55f else 0.38f,
        animationSpec = tween(260),
        label = "contentTopSpacer"
    )
    Spacer(Modifier.weight(topSpacerWeight))

    // В остальных оболочках оставляем компактную полку без растянутого баннера-постера.
    val previewEntryFocusRequester = PreviewShelf(c, if (showRecentRow) c.focusCoordinator.recentEntry else c.contentFocus)

    if (showRecentRow) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = PAD).padding(top = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("НЕДАВНО ЗАПУСКАЛИ", color = c.skin.faint, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
        }
        LazyRow(
            state = recentState,
            modifier = Modifier.fillMaxWidth()
                .focusRestorer { c.focusCoordinator.recentEntry },
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(start = PAD, end = PAD, top = 6.dp, bottom = 4.dp)
        ) {
            itemsIndexed(c.recents, key = { _, app -> "recent-" + app.packageName }) { index, app ->
                MiniTile(
                    app = app,
                    skin = c.skin,
                    tileAccent = resolveAccent(c.st.accent, c.skin, app.dominantColor),
                    focusRequester = if (index == recentState.firstVisibleItemIndex) c.focusCoordinator.recentEntry else null,
                    upFocusRequester = if (c.showPreviewShelf && c.previewItems.isNotEmpty()) previewEntryFocusRequester else c.focusCoordinator.homeNavEntry,
                    downFocusRequester = c.contentFocus,
                    onFocused = { c.onFocused(app, HomeFocusZone.RECENTS) },
                    onClick = { c.onLaunch(app) }
                )
            }
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = PAD),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("ИЗБРАННОЕ", color = c.skin.text, fontSize = 14.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
        Spacer(Modifier.width(10.dp))
        Text(c.apps.size.toString().padStart(2, '0'), color = c.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.weight(1f))
        if (c.st.showHint) {
            Text("OK  ·  ОТКРЫТЬ     MENU  ·  ДЕЙСТВИЯ", color = c.skin.faint, fontSize = 10.sp, letterSpacing = 0.8.sp)
        }
    }
    if (c.isLoading) {
        LoadingBox(c)
    } else {
        LazyRow(
            state = favoritesState,
            modifier = Modifier.fillMaxWidth()
                .focusRestorer { c.contentFocus },
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            contentPadding = PaddingValues(start = PAD + 28.dp, end = PAD + 28.dp, top = 12.dp, bottom = 10.dp)
        ) {
            itemsIndexed(c.apps, key = { _, app -> app.packageName }) { index, app ->
                Tile(
                    c, app, index,
                    focusRequester = if (index == favoritesState.firstVisibleItemIndex) c.contentFocus else null,
                    upFocusRequester = when {
                        showRecentRow -> c.focusCoordinator.recentEntry
                        c.showPreviewShelf && c.previewItems.isNotEmpty() -> previewEntryFocusRequester
                        else -> c.focusCoordinator.homeNavEntry
                    },
                    downFocusRequester = FocusRequester.Cancel
                )
            }
        }
    }
    Spacer(Modifier.height(4.dp))
    c.statusRow()
}

/** Затемнённый фон выбранной карточки — без воспроизведения видео и без тяжёлых эффектов. */
@Composable
private fun PreviewHero(c: HomeCtx) {
    if (!c.showPreviewShelf) return
    val item = c.selectedPreview ?: return
    val poster = item.posterUri?.takeIf { it.isNotBlank() } ?: return
    Box(
        modifier = Modifier.fillMaxWidth().padding(horizontal = PAD).height(172.dp)
            .clip(RoundedCornerShape(22.dp)).background(Color(0xFF080A0F))
    ) {
        AsyncImage(
            model = poster, contentDescription = null, contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxWidth().height(172.dp)
        )
        // Затемняем только верх и низ, сохраняя изображение целиком и не обрезая кадр.
        Box(
            Modifier.fillMaxWidth().height(172.dp).background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to Color.Black.copy(alpha = 0.76f),
                        0.28f to Color.Black.copy(alpha = 0.16f),
                        0.68f to Color.Black.copy(alpha = 0.12f),
                        1.0f to Color.Black.copy(alpha = 0.78f)
                    )
                )
            )
        )
        Column(Modifier.align(Alignment.CenterStart).padding(horizontal = 26.dp, vertical = 18.dp)) {
            Text(item.section.uppercase(), color = c.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.8.sp)
            Spacer(Modifier.height(7.dp))
            Text(item.title, color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!item.description.isNullOrBlank()) {
                Spacer(Modifier.height(5.dp))
                Text(item.description, color = Color.White.copy(alpha = 0.88f), fontSize = 13.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/**
 * Лента контента приложения. Высота и заголовок зарезервированы:
 * смена приложения/загрузка карточек не двигает соседние блоки главного экрана.
 */
@Composable
private fun PreviewShelf(c: HomeCtx, downFocusRequester: FocusRequester): FocusRequester {
    if (!c.showPreviewShelf) return FocusRequester.Default
    val previewState = rememberLazyListState()
    val app = c.focused ?: return FocusRequester.Default
    val appPreviewItems = remember(c.previewItems, app.packageName) {
        c.previewItems.filter { it.packageName == app.packageName }
    }
    if (c.previewMode == PreviewMode.OFF) return FocusRequester.Default
    val previewKeys = remember(app.packageName, appPreviewItems) {
        appPreviewItems.mapIndexed { index, item -> "${item.packageName}-${item.title}-${item.posterUri ?: index}" }
    }
    // У каждой карточки собственный requester: он никогда не переезжает на другой LazyRow item.
    val previewFocusRequesters = remember(app.packageName, previewKeys) {
        previewKeys.map { FocusRequester() }
    }
    val entryFocusRequester = previewFocusRequesters.getOrNull(previewState.firstVisibleItemIndex)
        ?: previewFocusRequesters.firstOrNull() ?: FocusRequester.Default

    Column(
        Modifier.fillMaxWidth().height(180.dp).padding(top = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(34.dp).padding(horizontal = PAD),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                when (c.previewMode) {
                    PreviewMode.WATCH_NEXT -> "ПРОДОЛЖИТЬ ПРОСМОТР"
                    PreviewMode.RECOMMENDATIONS -> "РЕКОМЕНДАЦИИ"
                    PreviewMode.AUTO -> "ДЛЯ ВАС"
                    PreviewMode.OFF -> ""
                },
                color = c.skin.text,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.6.sp
            )
            Spacer(Modifier.width(9.dp))
            Text(app.label, modifier = Modifier.weight(1f), color = c.skin.faint, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.weight(1f))
            if (c.previewLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(13.dp),
                    color = c.accent,
                    strokeWidth = 1.5.dp
                )
            }
        }

        if (appPreviewItems.isEmpty()) {
            Box(
                Modifier.fillMaxWidth().weight(1f).padding(horizontal = PAD),
                contentAlignment = Alignment.TopStart
            ) {
                if (!c.previewLoading && c.previewMessage.isNotBlank()) {
                    Text(
                        c.previewMessage,
                        modifier = Modifier.padding(top = 10.dp),
                        color = c.skin.faint,
                        fontSize = 12.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        } else {
            LazyRow(
                state = previewState,
                modifier = Modifier.fillMaxWidth().weight(1f)
                    .focusGroup()
                    .focusRestorer {
                        previewFocusRequesters.getOrNull(previewState.firstVisibleItemIndex)
                            ?: previewFocusRequesters.firstOrNull() ?: FocusRequester.Default
                    },
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(start = PAD + 20.dp, end = PAD + 20.dp, top = 7.dp, bottom = 5.dp)
            ) {
                itemsIndexed(
                    appPreviewItems,
                    key = { index, item -> "${item.packageName}-${item.title}-${item.posterUri ?: index}" }
                ) { index, item ->
                    val interactionSource = remember(item.packageName, item.title) { MutableInteractionSource() }
                    val isFocused by interactionSource.collectIsFocusedAsState()
                    val cardShape = RoundedCornerShape(10.dp)
                    Column(
                        modifier = Modifier
                            .width(156.dp)
                            .focusRequester(previewFocusRequesters[index])
                            .focusProperties {
                                up = c.focusCoordinator.homeNavEntry
                                down = downFocusRequester
                            }
                            // focusRestorer на LazyRow сохраняет последнюю карточку полки.
                            .onFocusChanged { if (it.isFocused) c.onPreviewFocused(item) }
                            .clickable(
                                interactionSource = interactionSource,
                                indication = null
                            ) { c.onPreviewClick(item) }
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(88.dp)
                                .clip(cardShape)
                                .background(c.skin.surface)
                                .border(
                                    width = if (isFocused) 3.dp else 1.dp,
                                    color = if (isFocused) c.accent else c.skin.line.copy(alpha = 0.7f),
                                    shape = cardShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!item.posterUri.isNullOrBlank()) {
                                AsyncImage(
                                    model = item.posterUri,
                                    contentDescription = item.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxWidth().height(88.dp)
                                )
                            } else {
                                Image(
                                    bitmap = app.icon,
                                    contentDescription = null,
                                    modifier = Modifier.size(48.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(5.dp))
                        Text(
                            item.title,
                            color = if (isFocused) c.accent else c.skin.text,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!item.description.isNullOrBlank()) {
                            Text(
                                item.description,
                                color = c.skin.faint,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (item.section == "Продолжить просмотр" && item.duration > 0L) {
                            val progress = (item.playbackPosition.toFloat() / item.duration.toFloat()).coerceIn(0f, 1f)
                            Box(
                                Modifier.fillMaxWidth().padding(top = 4.dp).height(3.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(c.skin.line)
                            ) {
                                Box(Modifier.fillMaxWidth(progress).height(3.dp).background(c.accent))
                            }
                        }
                    }
                }
            }
        }
    }
}

    return entryFocusRequester
}

// ------------------------------------------------------------ компактная сетка приложений

@Composable
private fun ColumnScope.GridHome(c: HomeCtx) {
    val tileH = tileDims(c.st, TileKind.WIDE).second
    val gridState = rememberLazyGridState()
    Spacer(Modifier.height(12.dp))
    PreviewHero(c)
    val previewEntryFocusRequester = PreviewShelf(c, c.contentFocus)
    Spacer(Modifier.weight(1f))
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = PAD),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("ИЗБРАННОЕ", color = c.skin.text, fontSize = 14.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
        Spacer(Modifier.width(10.dp))
        Text(c.apps.size.toString().padStart(2, '0'), color = c.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
    if (c.isLoading) {
        LoadingBox(c)
    } else {
        LazyHorizontalGrid(
            rows = GridCells.Fixed(2),
            state = gridState,
            modifier = Modifier.fillMaxWidth().height(tileH * 2 + 22.dp + 28.dp)
                .focusRestorer { c.contentFocus },
            contentPadding = PaddingValues(start = PAD + 28.dp, end = PAD + 28.dp, top = 14.dp, bottom = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            gridItemsIndexed(c.apps, key = { _, app -> app.packageName }) { index, app ->
                Tile(
                    c, app, index,
                    focusRequester = if (index == gridState.firstVisibleItemIndex) c.contentFocus else null,
                    upFocusRequester = if (index % 2 == 0) {
                        if (c.showPreviewShelf && c.previewItems.isNotEmpty()) previewEntryFocusRequester else c.focusCoordinator.homeNavEntry
                    } else null,
                    downFocusRequester = if (index % 2 == 1) FocusRequester.Cancel else null
                )
            }
        }
    }
    Spacer(Modifier.height(4.dp))
    c.statusRow()
}