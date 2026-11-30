package com.slimbox.pulselauncher

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import kotlinx.coroutines.delay

@Composable
fun AppPreviewShelf(
    app: InstalledApp?,
    channel: AppPreviewChannel?,
    permissionGranted: Boolean,
    channelsLoaded: Boolean,
    skin: Skin,
    focusEffects: Boolean,
    pageSize: Int = 5,
    collapsed: Boolean = false,
    onToggleCollapsed: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var cards by remember { mutableStateOf<List<AppPreviewItem>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var currentPage by remember { mutableIntStateOf(0) }
    var slideDirection by remember { mutableIntStateOf(1) }
    var pendingFocusSlot by remember { mutableIntStateOf(-1) }
    val visibleCount = pageSize.coerceIn(3, 6)

    LaunchedEffect(app?.packageName, channel?.id, permissionGranted) {
        cards = emptyList()
        currentPage = 0
        pendingFocusSlot = -1
        if (app == null || channel == null || !permissionGranted) {
            loading = false
            return@LaunchedEffect
        }
        loading = true
        delay(180L)
        cards = runCatching { loadAppPreviewsForChannel(context, channel) }.getOrDefault(emptyList())
        loading = false
    }

    val selectedApp = app
    val selectedChannel = channel
    if (selectedApp != null && permissionGranted && channelsLoaded && selectedChannel == null) {
        Row(
            modifier = modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "${selectedApp.label} · приложение не опубликовало каналы Android TV",
                color = skin.faint,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
    if (selectedApp != null && selectedChannel != null && permissionGranted) {
        Column(modifier.fillMaxWidth().padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                Text(selectedApp.label, color = skin.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Box(Modifier.clip(CircleShape).background(skin.accent.copy(alpha = .14f))
                    .border(1.dp, skin.accent.copy(alpha = .42f), CircleShape).padding(horizontal = 9.dp, vertical = 3.dp)) {
                    Text(selectedChannel.displayName, color = skin.accent, fontSize = 10.sp, fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.weight(1f))
                if (loading) Text("Загрузка…", color = skin.faint, fontSize = 10.sp)
                if (onToggleCollapsed != null) {
                    var toggleFocused by remember { mutableStateOf(false) }
                    val toggleScale by animateFloatAsState(
                        targetValue = if (toggleFocused) 1.08f else 1f,
                        animationSpec = spring(dampingRatio = .72f, stiffness = 420f),
                        label = "previewShelfToggleScale"
                    )
                    val toggleColor = if (toggleFocused) skin.accent else skin.faint
                    Box(
                        Modifier.size(34.dp)
                            .graphicsLayer { scaleX = toggleScale; scaleY = toggleScale }
                            .shadow(if (toggleFocused) 9.dp else 0.dp, CircleShape,
                                ambientColor = skin.accent.copy(alpha = .42f),
                                spotColor = skin.accent.copy(alpha = .30f))
                            .clip(CircleShape)
                            .background(if (toggleFocused) skin.accent.copy(alpha = .20f) else Color.White.copy(alpha = .055f))
                            .border(
                                if (toggleFocused) 1.5.dp else 1.dp,
                                if (toggleFocused) skin.accent.copy(alpha = .95f) else skin.line.copy(alpha = .72f),
                                CircleShape
                            )
                            .onFocusChanged { toggleFocused = it.isFocused }
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = onToggleCollapsed
                            )
                            .focusable(),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(Modifier.size(13.dp)) {
                            val startY = if (collapsed) size.height * .34f else size.height * .66f
                            val endY = if (collapsed) size.height * .66f else size.height * .34f
                            val stroke = if (toggleFocused) 2.25.dp.toPx() else 1.9.dp.toPx()
                            drawLine(toggleColor, androidx.compose.ui.geometry.Offset(size.width * .16f, startY),
                                androidx.compose.ui.geometry.Offset(size.width * .5f, endY), stroke, StrokeCap.Round)
                            drawLine(toggleColor, androidx.compose.ui.geometry.Offset(size.width * .5f, endY),
                                androidx.compose.ui.geometry.Offset(size.width * .84f, startY), stroke, StrokeCap.Round)
                        }
                    }
                }
            }
            AnimatedVisibility(
                visible = !collapsed,
                enter = expandVertically(animationSpec = tween(220)) + fadeIn(tween(160)),
                exit = shrinkVertically(animationSpec = tween(180)) + fadeOut(tween(120))
            ) {
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
            if (cards.isNotEmpty()) {
                val pages = remember(cards, visibleCount) { cards.chunked(visibleCount) }
                LaunchedEffect(selectedApp.packageName, selectedChannel.id, visibleCount, pages.size) {
                    if (currentPage > pages.lastIndex) currentPage = pages.lastIndex.coerceAtLeast(0)
                }
                val safePage = currentPage.coerceIn(0, (pages.size - 1).coerceAtLeast(0))
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val gap = 12.dp
                    val sideInset = 2.dp
                    val cardWidth = ((maxWidth - sideInset * 2 - gap * (visibleCount - 1)) / visibleCount).coerceAtLeast(84.dp)
                    val cardHeight = (cardWidth * 9f / 16f).coerceAtMost(164.dp)
                    val rowHeight = cardHeight + 22.dp
                    AnimatedContent(
                        targetState = safePage,
                        transitionSpec = {
                            val direction = if (slideDirection >= 0) 1 else -1
                            (slideInHorizontally(tween(210)) { width -> direction * (width / 3) } + fadeIn(tween(170)))
                                .togetherWith(slideOutHorizontally(tween(170)) { width -> -direction * (width / 3) } + fadeOut(tween(130)))
                        },
                        label = "previewShelfPage"
                    ) { pageIndex ->
                        val pageItems = pages.getOrNull(pageIndex).orEmpty()
                        val requesters = remember(pageIndex, visibleCount) { List(visibleCount) { FocusRequester() } }
                        LaunchedEffect(pageIndex, pendingFocusSlot, pageItems.size) {
                            if (pendingFocusSlot >= 0 && pageItems.isNotEmpty()) {
                                val slot = pendingFocusSlot.coerceIn(0, pageItems.lastIndex)
                                delay(45L)
                                runCatching { requesters[slot].requestFocus() }
                                pendingFocusSlot = -1
                            }
                        }
                        Row(Modifier.fillMaxWidth().height(rowHeight).padding(horizontal = sideInset, vertical = 8.dp).focusGroup(),
                            horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.CenterVertically) {
                            pageItems.forEachIndexed { index, item ->
                                PreviewPosterCard(
                                    item = item, accent = selectedApp.dominantColor, focusEffects = focusEffects,
                                    cardWidth = cardWidth, cardHeight = cardHeight, focusRequester = requesters[index],
                                    onMoveLeft = {
                                        if (index == 0) {
                                            if (pageIndex > 0) { slideDirection = -1; currentPage = pageIndex - 1; pendingFocusSlot = visibleCount - 1 }
                                            true
                                        } else false
                                    },
                                    onMoveRight = {
                                        if (index == pageItems.lastIndex) {
                                            if (pageIndex < pages.lastIndex) { slideDirection = 1; currentPage = pageIndex + 1; pendingFocusSlot = 0 }
                                            true
                                        } else false
                                    },
                                    onClick = { launchPreviewItem(context, item) }
                                )
                            }
                        }
                    }
                }
                if (pages.size > 1) {
                    Row(Modifier.fillMaxWidth().padding(top = 1.dp), horizontalArrangement = Arrangement.Center) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            pages.indices.forEach { index ->
                                val active = index == safePage
                                Box(Modifier.width(if (active) 18.dp else 5.dp).height(4.dp).clip(CircleShape)
                                    .background(if (active) skin.accent else Color.White.copy(alpha = .24f)))
                            }
                        }
                    }
                }
            }
            }
            }
        }
    }
}

@Composable
private fun PreviewPosterCard(
    item: AppPreviewItem,
    accent: Color,
    focusEffects: Boolean,
    cardWidth: androidx.compose.ui.unit.Dp,
    cardHeight: androidx.compose.ui.unit.Dp,
    focusRequester: FocusRequester,
    onMoveLeft: () -> Boolean,
    onMoveRight: () -> Boolean,
    onClick: () -> Unit
) {
    var focused by remember(item.title, item.posterUri) { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused && focusEffects) 1.055f else 1f,
        animationSpec = spring(dampingRatio = .76f, stiffness = 360f), label = "previewPosterScale")
    val shape = RoundedCornerShape(13.dp)
    val progress = if (item.duration > 0L && item.playbackPosition > 0L)
        (item.playbackPosition.toFloat() / item.duration.toFloat()).coerceIn(.02f, 1f) else null
    Box(Modifier.width(cardWidth).height(cardHeight).zIndex(if (focused) 2f else 0f)
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .shadow(if (focused && focusEffects) 18.dp else 3.dp, shape,
            ambientColor = accent.copy(alpha = if (focused) .55f else .10f),
            spotColor = accent.copy(alpha = if (focused) .48f else .08f))
        .clip(shape).background(Color(0xFF171D27))
        .border(if (focused) 2.dp else 1.dp, if (focused) accent else Color.White.copy(alpha = .13f), shape)
        .focusRequester(focusRequester).onFocusChanged { focused = it.isFocused }
        .onPreviewKeyEvent { event ->
            if (event.type == KeyEventType.KeyDown) when (event.key) {
                Key.DirectionLeft -> onMoveLeft()
                Key.DirectionRight -> onMoveRight()
                else -> false
            } else false
        }
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
    ) {
        item.posterUri?.takeIf { it.isNotBlank() }?.let { poster ->
            AsyncImage(model = poster, contentDescription = item.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xE6090C12)))))
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 9.dp, vertical = 7.dp)) {
            Text(item.title, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            item.description?.takeIf { it.isNotBlank() }?.let {
                Text(it, color = Color.White.copy(alpha = .72f), fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            progress?.let { value ->
                Spacer(Modifier.height(4.dp))
                Box(Modifier.fillMaxWidth().height(3.dp).clip(CircleShape).background(Color.White.copy(alpha = .25f))) {
                    Box(Modifier.fillMaxWidth(value).height(3.dp).background(accent, CircleShape))
                }
            }
        }
    }
}
