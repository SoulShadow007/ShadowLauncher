package com.slimbox.pulselauncher

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.abs

private val PAD = 44.dp

/** Всё, что нужно раскладке главного экрана. */
class HomeCtx(
    val skin: Skin,
    val st: LauncherSettings,
    val accent: Color,
    val apps: List<InstalledApp>,
    val focused: InstalledApp?,
    val contentFocus: FocusRequester,
    val isLoading: Boolean,
    val recents: List<InstalledApp>,
    val onFocused: (InstalledApp) -> Unit,
    val onLaunch: (InstalledApp) -> Unit,
    val onMenu: (InstalledApp) -> Unit,
    val openApps: () -> Unit,
    val statusRow: @Composable () -> Unit
)

/** Главный экран: у каждой оболочки своя раскладка. */
@Composable
fun ColumnScope.HomeContent(c: HomeCtx) {
    if (c.apps.isEmpty()) {
        EmptyHome(c)
        return
    }
    when (c.skin.home) {
        HomeLayout.ROW -> RowHome(c)
        HomeLayout.CONSOLE -> ConsoleHome(c)
        HomeLayout.MOSAIC -> MosaicHome(c)
        HomeLayout.SHOWCASE -> ShowcaseHome(c)
        HomeLayout.CONTENTS -> ContentsHome(c)
        HomeLayout.SYMMETRIC -> SymmetricHome(c)
        HomeLayout.POSTERS -> PostersHome(c)
        HomeLayout.BUBBLES -> BubblesHome(c)
        HomeLayout.LIVE -> LiveHome(c)
    }
}

// ------------------------------------------------------------ общие части

@Composable
private fun Tile(
    c: HomeCtx,
    app: InstalledApp,
    index: Int,
    kind: TileKind = c.skin.tileKind,
    sizeOverride: Pair<Dp, Dp>? = null,
    bob: State<Float>? = null,
    liveFlip: Boolean = false
) {
    AppTile(
        app = app,
        st = c.st,
        skin = c.skin,
        tileAccent = resolveAccent(c.st.accent, c.skin, app.dominantColor),
        kind = kind,
        sizeOverride = sizeOverride,
        bob = bob,
        bobIndex = index,
        liveFlip = liveFlip,
        focusRequester = if (index == 0) c.contentFocus else null,
        onFocused = { c.onFocused(app) },
        onClick = { c.onLaunch(app) },
        onLongClick = { c.onMenu(app) }
    )
}

@Composable
private fun HeroText(c: HomeCtx, app: InstalledApp?, centered: Boolean = false) {
    val skin = c.skin
    val align = if (centered) Alignment.CenterHorizontally else Alignment.Start
    Column(horizontalAlignment = align) {
        Text(
            skin.label(if (app?.isSystemApp == true) "Системное приложение" else "Приложение"),
            color = c.accent,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = skin.tracking.sp
        )
        Text(
            skin.title(app?.label ?: ""),
            color = skin.text,
            fontSize = 40.sp,
            fontFamily = skin.heading,
            fontWeight = skin.headingWeight,
            letterSpacing = if (skin.upperHeading) (skin.tracking / 2).sp else 0.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = if (centered) TextAlign.Center else TextAlign.Start
        )
        if (c.st.showHint) {
            Text(
                "ОК — запуск  ·  удерживайте ОК (или MENU) — меню приложения",
                color = skin.faint,
                fontSize = 15.sp
            )
        }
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

// Крупная карточка выбранного приложения (баннер или большой значок)
@Composable
private fun HeroCard(c: HomeCtx, app: InstalledApp?, modifier: Modifier) {
    val skin = c.skin
    val shape = RoundedCornerShape(22.dp)
    Box(modifier.clip(shape).background(skin.surface).border(1.dp, skin.line, shape)) {
        Crossfade(targetState = app, animationSpec = tween(350), label = "HeroCard") { a ->
            if (a != null) {
                Box(Modifier.fillMaxSize().background(a.bannerBg)) {
                    val banner = a.banner
                    if (c.st.tileStyle == TileStyle.BANNER && banner != null) {
                        val ratio = banner.width.toFloat() / banner.height.toFloat()
                        Image(
                            bitmap = banner,
                            contentDescription = a.label,
                            contentScale = if (abs(ratio - 16f / 9f) < 0.12f) ContentScale.Crop else ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(Modifier.fillMaxSize().background(a.dominantColor.copy(alpha = 0.30f)))
                        Image(
                            bitmap = a.icon,
                            contentDescription = a.label,
                            modifier = Modifier.align(Alignment.Center).fillMaxHeight(0.5f).aspectRatio(1f)
                        )
                    }
                    Box(
                        Modifier.fillMaxSize().background(
                            Brush.verticalGradient(0.6f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.55f))
                        )
                    )
                }
            }
        }
    }
}

// ------------------------------------------------------------ Графит: ряд внизу

@Composable
private fun ColumnScope.RowHome(c: HomeCtx) {
    Spacer(Modifier.weight(1f))
    if (c.st.showRecent && c.recents.isNotEmpty()) {
        Text(
            c.skin.label("Недавние"),
            color = c.skin.faint,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = c.skin.tracking.sp,
            modifier = Modifier.padding(horizontal = PAD)
        )
        // ряд на всю ширину экрана; отступы — внутри, поэтому края не обрезают плитки
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(start = PAD, end = PAD, top = 10.dp, bottom = 10.dp)
        ) {
            items(c.recents, key = { it.packageName }) { app ->
                MiniTile(
                    app = app,
                    skin = c.skin,
                    tileAccent = resolveAccent(c.st.accent, c.skin, app.dominantColor),
                    onFocused = { c.onFocused(app) },
                    onClick = { c.onLaunch(app) }
                )
            }
        }
    }
    Column(Modifier.padding(horizontal = PAD)) { HeroText(c, c.focused) }
    if (c.isLoading) {
        LoadingBox(c)
    } else {
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(22.dp),
            contentPadding = PaddingValues(start = PAD, end = PAD, top = 24.dp, bottom = 24.dp)
        ) {
            itemsIndexed(c.apps, key = { _, a -> a.packageName }) { i, app -> Tile(c, app, i) }
        }
    }
    c.statusRow()
}

// ------------------------------------------------------------ PlayStation: карточка + док значков

@Composable
private fun ColumnScope.ConsoleHome(c: HomeCtx) {
    // Верх: большая карточка выбранного приложения и рядом его название.
    // Высоту карточка берёт из оставшегося места, поэтому на любом экране всё помещается.
    Row(
        modifier = Modifier.weight(1f).fillMaxWidth().padding(start = PAD, end = PAD, top = 10.dp, bottom = 6.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        HeroCard(c, c.focused, Modifier.fillMaxHeight().aspectRatio(16f / 9f, matchHeightConstraintsFirst = true))
        Spacer(Modifier.width(28.dp))
        Column(Modifier.weight(1f)) { HeroText(c, c.focused) }
    }
    // Низ: док квадратных значков, выбранный увеличивается, подпись только у него
    if (c.isLoading) {
        LoadingBox(c)
    } else {
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            contentPadding = PaddingValues(start = PAD, end = PAD, top = 22.dp, bottom = 14.dp)
        ) {
            itemsIndexed(c.apps, key = { _, a -> a.packageName }) { i, app -> Tile(c, app, i, kind = TileKind.SQUARE) }
        }
    }
    c.statusRow()
}

// ------------------------------------------------------------ Xbox: мозаика

@Composable
private fun ColumnScope.MosaicHome(c: HomeCtx) {
    val dims = tileDims(c.st, TileKind.WIDE)
    val gap = 18.dp
    val bigH = dims.second * 2 + gap
    val bigW = bigH * 1.5f
    Spacer(Modifier.weight(1f))
    if (c.isLoading) {
        LoadingBox(c)
    } else {
        // первая плитка — крупная (на две строки), остальные — мелкие в два ряда
        LazyHorizontalGrid(
            rows = GridCells.Fixed(2),
            modifier = Modifier.fillMaxWidth().height(bigH + 32.dp),
            contentPadding = PaddingValues(start = PAD, end = PAD, top = 16.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalArrangement = Arrangement.spacedBy(gap)
        ) {
            gridItemsIndexed(
                c.apps,
                key = { _, a -> a.packageName },
                span = { i, _ -> GridItemSpan(if (i == 0) 2 else 1) }
            ) { i, app ->
                Tile(c, app, i, sizeOverride = if (i == 0) Pair(bigW, bigH) else null)
            }
        }
    }
    c.statusRow()
}

// ------------------------------------------------------------ Apple TV: витрина по центру

@Composable
private fun ColumnScope.ShowcaseHome(c: HomeCtx) {
    val dims = tileDims(c.st, TileKind.WIDE)
    val big = Pair(dims.first * 1.25f, dims.second * 1.25f)
    Spacer(Modifier.weight(1f))
    if (c.isLoading) {
        LoadingBox(c)
    } else {
        // крупные плитки по центру экрана, название выбранной — под ней
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(30.dp, Alignment.CenterHorizontally),
            contentPadding = PaddingValues(start = PAD, end = PAD, top = 30.dp, bottom = 20.dp)
        ) {
            itemsIndexed(c.apps, key = { _, a -> a.packageName }) { i, app -> Tile(c, app, i, sizeOverride = big) }
        }
    }
    Spacer(Modifier.weight(1.2f))
    c.statusRow()
}

// ------------------------------------------------------------ Бумага: оглавление журнала

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ContentsRow(c: HomeCtx, app: InstalledApp, index: Int) {
    val skin = c.skin
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val isHovered by interactionSource.collectIsHoveredAsState()
    val active = isFocused || isHovered
    val longFired = remember { BooleanArray(1) }
    LaunchedEffect(isFocused) { if (isFocused) c.onFocused(app) }
    val acc = resolveAccent(c.st.accent, skin, app.dominantColor)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .remoteLongPress(longFired) { c.onMenu(app) }
            .skinSurface(skin, active, acc, cornerDp = 3)
            .then(if (index == 0) Modifier.focusRequester(c.contentFocus) else Modifier)
            .hoverable(interactionSource)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = { c.onLaunch(app) },
                onLongClick = { c.onMenu(app) }
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(String.format(Locale.US, "%02d", index + 1), color = skin.faint, fontSize = 15.sp, fontFamily = skin.heading)
        Spacer(Modifier.width(16.dp))
        Text(
            app.label,
            color = if (active) acc else skin.text,
            fontSize = 28.sp,
            fontFamily = skin.heading,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        // пунктирная линия от названия к значку, как в оглавлении
        Canvas(Modifier.weight(1f).height(2.dp).padding(horizontal = 12.dp)) {
            drawLine(
                skin.faint,
                Offset(0f, size.height / 2),
                Offset(size.width, size.height / 2),
                strokeWidth = 1.5.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 6.dp.toPx()))
            )
        }
        Image(bitmap = app.icon, contentDescription = null, modifier = Modifier.size(32.dp))
    }
}

@Composable
private fun FigurePlate(c: HomeCtx, app: InstalledApp?) {
    val skin = c.skin
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Crossfade(targetState = app, animationSpec = tween(300), label = "Figure") { a ->
            if (a != null) {
                Box(
                    Modifier
                        .size(250.dp)
                        .skinSurface(skin, false, c.accent, cornerDp = 3)
                        .padding(14.dp)
                ) {
                    Box(
                        Modifier.fillMaxSize().background(a.dominantColor.copy(alpha = 0.25f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(bitmap = a.icon, contentDescription = a.label, modifier = Modifier.size(140.dp))
                    }
                }
            } else {
                Box(Modifier.size(250.dp))
            }
        }
        Spacer(Modifier.height(10.dp))
        val n = app?.let { c.apps.indexOf(it) + 1 } ?: 0
        Text(
            if (app != null) "Рис. $n. ${app.label}" else "",
            color = skin.dim,
            fontSize = 16.sp,
            fontFamily = skin.heading,
            fontStyle = FontStyle.Italic,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ColumnScope.ContentsHome(c: HomeCtx) {
    Row(
        modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = PAD, vertical = 6.dp)
    ) {
        if (c.isLoading) {
            LoadingBox(c)
        } else {
            LazyColumn(
                modifier = Modifier.weight(1.2f).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 14.dp)
            ) {
                itemsIndexed(c.apps, key = { _, a -> a.packageName }) { i, app -> ContentsRow(c, app, i) }
            }
        }
        Spacer(Modifier.width(36.dp))
        Box(Modifier.weight(0.8f).fillMaxHeight(), contentAlignment = Alignment.Center) {
            FigurePlate(c, c.focused)
        }
    }
    c.statusRow()
}

// ------------------------------------------------------------ Арт-деко: симметрия в рамке

@Composable
private fun OrnamentTitle(c: HomeCtx, app: InstalledApp?) {
    val skin = c.skin
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(90.dp).height(1.dp).background(c.accent))
        Spacer(Modifier.width(14.dp))
        Box(Modifier.size(7.dp).rotate(45f).background(c.accent))
        Spacer(Modifier.width(18.dp))
        Text(
            skin.label(app?.label ?: ""),
            color = skin.text,
            fontSize = 30.sp,
            fontFamily = skin.heading,
            fontWeight = skin.headingWeight,
            letterSpacing = 6.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        Spacer(Modifier.width(18.dp))
        Box(Modifier.size(7.dp).rotate(45f).background(c.accent))
        Spacer(Modifier.width(14.dp))
        Box(Modifier.width(90.dp).height(1.dp).background(c.accent))
    }
}

@Composable
private fun ColumnScope.SymmetricHome(c: HomeCtx) {
    Spacer(Modifier.weight(1f))
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = PAD)
            .border(1.dp, c.accent.copy(alpha = 0.45f), CutCornerShape(16.dp))
            .padding(vertical = 14.dp)
    ) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            OrnamentTitle(c, c.focused)
            if (c.isLoading) {
                LoadingBox(c)
            } else {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(22.dp, Alignment.CenterHorizontally),
                    contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 26.dp, bottom = 26.dp)
                ) {
                    itemsIndexed(c.apps, key = { _, a -> a.packageName }) { i, app -> Tile(c, app, i) }
                }
            }
        }
    }
    Spacer(Modifier.weight(0.5f))
    c.statusRow()
}

// ------------------------------------------------------------ Кинозал: афиши и вывеска

@Composable
private fun MarqueeBulbs(accent: Color, modifier: Modifier) {
    val t by rememberInfiniteTransition(label = "Marquee").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(12000, easing = LinearEasing), RepeatMode.Restart),
        label = "MarqueeT"
    )
    Canvas(modifier) {
        val step = 20.dp.toPx()
        val n = (size.width / step).toInt().coerceAtLeast(2)
        val phase = (t * 10f).toInt()
        for (k in 0 until n) {
            val on = ((k + phase) % 3) == 0
            drawCircle(
                accent.copy(alpha = if (on) 1f else 0.30f),
                radius = (if (on) 3.4f else 2.6f).dp.toPx(),
                center = Offset(k * step + step / 2, size.height / 2)
            )
        }
    }
}

@Composable
private fun ColumnScope.PostersHome(c: HomeCtx) {
    val skin = c.skin
    Spacer(Modifier.weight(1f))
    Column(Modifier.padding(horizontal = PAD)) {
        Text(
            skin.label("Сейчас в зале"),
            color = c.accent,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 5.sp
        )
        Text(
            c.focused?.label ?: "",
            color = skin.text,
            fontSize = 44.sp,
            fontFamily = skin.heading,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(6.dp))
        MarqueeBulbs(c.accent, Modifier.fillMaxWidth().height(14.dp))
    }
    if (c.isLoading) {
        LoadingBox(c)
    } else {
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(22.dp),
            contentPadding = PaddingValues(start = PAD, end = PAD, top = 26.dp, bottom = 26.dp)
        ) {
            itemsIndexed(c.apps, key = { _, a -> a.packageName }) { i, app -> Tile(c, app, i) }
        }
    }
    c.statusRow()
}

// ------------------------------------------------------------ Глубина: пузыри на воде

@Composable
private fun ColumnScope.BubblesHome(c: HomeCtx) {
    // пузыри слегка покачиваются на воде; цикл 24 с, три колебания — движение медленное
    val bobState: State<Float>? = if (c.st.animations) {
        rememberInfiniteTransition(label = "Bob").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween((24000 / c.st.animSpeed.factor).toInt(), easing = LinearEasing), RepeatMode.Restart),
            label = "BobT"
        )
    } else {
        null
    }
    Spacer(Modifier.weight(1f))
    Column(Modifier.fillMaxWidth().padding(horizontal = PAD), horizontalAlignment = Alignment.CenterHorizontally) {
        HeroText(c, c.focused, centered = true)
    }
    if (c.isLoading) {
        LoadingBox(c)
    } else {
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(34.dp, Alignment.CenterHorizontally),
            contentPadding = PaddingValues(start = PAD, end = PAD, top = 34.dp, bottom = 34.dp)
        ) {
            itemsIndexed(c.apps, key = { _, a -> a.packageName }) { i, app -> Tile(c, app, i, bob = bobState) }
        }
    }
    Spacer(Modifier.weight(0.4f))
    c.statusRow()
}

// ------------------------------------------------------------ Метро: живые плитки

@Composable
private fun ColumnScope.LiveHome(c: HomeCtx) {
    val dims = tileDims(c.st, TileKind.WIDE)
    val gap = 14.dp
    // по очереди одна плитка переворачивается и показывает название приложения
    var flipping by remember { mutableStateOf(-1) }
    LaunchedEffect(c.apps.size, c.st.animations) {
        flipping = -1
        if (!c.st.animations || c.apps.size < 2) return@LaunchedEffect
        var i = 0
        while (true) {
            delay(3500)
            flipping = i % c.apps.size
            delay(2600)
            flipping = -1
            i++
        }
    }
    Spacer(Modifier.weight(1f))
    Text(
        c.skin.title("Приложения"),
        color = c.skin.text,
        fontSize = 38.sp,
        fontFamily = c.skin.heading,
        fontWeight = FontWeight.Light,
        modifier = Modifier.padding(horizontal = PAD)
    )
    if (c.isLoading) {
        LoadingBox(c)
    } else {
        LazyHorizontalGrid(
            rows = GridCells.Fixed(2),
            modifier = Modifier.fillMaxWidth().height(dims.second * 2 + gap + 32.dp),
            contentPadding = PaddingValues(start = PAD, end = PAD, top = 16.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalArrangement = Arrangement.spacedBy(gap)
        ) {
            gridItemsIndexed(c.apps, key = { _, a -> a.packageName }) { i, app ->
                Tile(c, app, i, liveFlip = (i == flipping && c.focused?.packageName != app.packageName))
            }
        }
    }
    c.statusRow()
}
