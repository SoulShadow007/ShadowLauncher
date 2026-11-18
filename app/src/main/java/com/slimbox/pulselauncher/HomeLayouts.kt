package com.slimbox.pulselauncher

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val PAD = 44.dp

/** Всё, что нужно главному экрану. */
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

/** Главный экран. Всё прижато к низу: ряд плиток (или две строки у Xbox и Метро) и строка показателей. */
@Composable
fun ColumnScope.HomeContent(c: HomeCtx) {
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
private fun Tile(c: HomeCtx, app: InstalledApp, index: Int) {
    AppTile(
        app = app,
        st = c.st,
        skin = c.skin,
        tileAccent = resolveAccent(c.st.accent, c.skin, app.dominantColor),
        focusRequester = if (index == 0) c.contentFocus else null,
        onFocused = { c.onFocused(app) },
        onClick = { c.onLaunch(app) },
        onLongClick = { c.onMenu(app) }
    )
}

@Composable
private fun HeroPanel(c: HomeCtx, app: InstalledApp?, showHint: Boolean) {
    val skin = c.skin
    val shape = RoundedCornerShape(22.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = PAD)
            .clip(shape)
            .background(skin.surface.copy(alpha = 0.78f))
            .border(1.dp, skin.line.copy(alpha = 0.9f), shape)
            .padding(horizontal = 26.dp, vertical = 22.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (app != null) {
            Box(
                modifier = Modifier
                    .size(82.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(app.dominantColor.copy(alpha = 0.22f))
                    .border(1.dp, app.dominantColor.copy(alpha = 0.42f), RoundedCornerShape(18.dp)),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    bitmap = app.icon,
                    contentDescription = app.label,
                    modifier = Modifier.size(58.dp)
                )
            }
            Spacer(Modifier.width(24.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                skin.label(if (app?.isSystemApp == true) "СИСТЕМНОЕ ПРИЛОЖЕНИЕ" else "СЕЙЧАС В ФОКУСЕ"),
                color = c.accent,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp
            )
            Spacer(Modifier.height(4.dp))
            Text(
                skin.title(app?.label ?: "Выберите приложение"),
                color = skin.text,
                fontSize = 42.sp,
                fontFamily = skin.heading,
                fontWeight = skin.headingWeight,
                letterSpacing = if (skin.upperHeading) (skin.tracking / 2).sp else 0.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (showHint && c.st.showHint) {
                Spacer(Modifier.height(5.dp))
                Text(
                    "ОК — запуск     ·     MENU — действия",
                    color = skin.faint,
                    fontSize = 14.sp
                )
            }
        }
        if (app != null) {
            Column(horizontalAlignment = Alignment.End) {
                Text("ГОТОВО К ЗАПУСКУ", color = skin.faint, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                Spacer(Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(c.accent.copy(alpha = 0.16f))
                        .padding(horizontal = 13.dp, vertical = 7.dp)
                ) {
                    Text("ОТКРЫТЬ  ›", color = c.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
                }
            }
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

// ------------------------------------------------------------ ряд плиток внизу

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
    HeroPanel(c, c.focused, showHint = true)
    if (c.isLoading) {
        LoadingBox(c)
    } else {
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            contentPadding = PaddingValues(start = PAD, end = PAD, top = 28.dp, bottom = 28.dp)
        ) {
            itemsIndexed(c.apps, key = { _, a -> a.packageName }) { i, app -> Tile(c, app, i) }
        }
    }
    c.statusRow()
}

// ------------------------------------------------------------ две строки плиток (Xbox, Метро)

@Composable
private fun ColumnScope.GridHome(c: HomeCtx) {
    val tileH = tileDims(c.st, TileKind.WIDE).second
    Spacer(Modifier.weight(1f))
    HeroPanel(c, c.focused, showHint = false)
    if (c.isLoading) {
        LoadingBox(c)
    } else {
        LazyHorizontalGrid(
            rows = GridCells.Fixed(2),
            modifier = Modifier.fillMaxWidth().height(tileH * 2 + 22.dp + 32.dp),
            contentPadding = PaddingValues(start = PAD, end = PAD, top = 16.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(22.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            gridItemsIndexed(c.apps, key = { _, a -> a.packageName }) { i, app -> Tile(c, app, i) }
        }
    }
    c.statusRow()
}
