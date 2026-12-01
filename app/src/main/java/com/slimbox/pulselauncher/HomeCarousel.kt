package com.slimbox.pulselauncher

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay

internal data class HomeCarouselItem(
    val packageName: String,
    val label: String,
    val icon: ImageBitmap?,
    val banner: ImageBitmap?,
    val accentColor: Color?,
    val source: InstalledApp
)

@Composable
internal fun AppCarousel(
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

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val horizontalEdgePadding = 24.dp
            val itemSpacing = when (tileSize) {
                TileSize.S -> 14.dp
                TileSize.M -> 16.dp
                TileSize.L -> 18.dp
            }
            val totalSpacing = itemSpacing * (pageSize - 1)
            val cardWidth = ((maxWidth - horizontalEdgePadding * 2 - totalSpacing) / pageSize)
                .coerceAtLeast(80.dp)
            val cardHeight = cardWidth * (9f / 16f)
            val carouselHeight = cardHeight + 28.dp

            AnimatedContent(
                targetState = safePage,
                modifier = Modifier.fillMaxWidth().height(carouselHeight),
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
                        .padding(horizontal = horizontalEdgePadding, vertical = 14.dp)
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
    val cardHeight = cardWidth * (9f / 16f)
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

