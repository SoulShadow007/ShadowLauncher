package com.slimbox.pulselauncher

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val AppsScreenSide = 44.dp

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class, androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
fun ColumnScope.AllAppsScreen(
    apps: List<InstalledApp>,
    settings: LauncherSettings,
    skin: Skin,
    pinnedPackages: Set<String>,
    entryFocus: FocusRequester,
    onLaunch: (InstalledApp) -> Unit,
    onOpenMenu: (InstalledApp) -> Unit
) {
    val gridState = rememberLazyGridState()
    Spacer(Modifier.height(8.dp))
    Column(Modifier.fillMaxWidth().padding(horizontal = AppsScreenSide)) {
        Text(
            skin.title("Все приложения (${apps.size})"),
            color = skin.text,
            fontSize = 24.sp,
            fontFamily = skin.heading,
            fontWeight = skin.headingWeight
        )
        if (settings.showHint) {
            Text(
                "Удерживайте ОК на приложении — меню. Галочка на плитке: приложение уже на главной",
                color = skin.faint,
                fontSize = 15.sp
            )
        }
    }
    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.FixedSize(
            if (skin.shell == Shell.REELO_CINEMA) tileDims(settings, TileKind.WIDE).first + 24.dp
            else tileDims(settings, skin.tileKind).first
        ),
        modifier = Modifier.fillMaxWidth().weight(1f)
            // Учитываем область системной навигации даже в immersive-режиме:
            // некоторые TV-прошивки рисуют её поверх контента.
            .windowInsetsPadding(WindowInsets.navigationBarsIgnoringVisibility)
            .focusRestorer(),
        // 32 dp — безопасный нижний отступ для ТВ + место для фокусной обводки.
        contentPadding = PaddingValues(start = AppsScreenSide, end = AppsScreenSide, top = 12.dp, bottom = 32.dp),
        horizontalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        itemsIndexed(apps, key = { _, app -> app.packageName }) { index, app ->
            Box(
                Modifier.padding(
                    horizontal = if (skin.shell == Shell.REELO_CINEMA) 8.dp else 0.dp,
                    vertical = 0.dp
                )
            ) {
                AppTile(
                    app = app,
                    st = settings,
                    skin = skin,
                    kind = if (skin.shell == Shell.REELO_CINEMA) TileKind.WIDE else skin.tileKind,
                    sizeOverride = null,
                    tileAccent = resolveAccent(settings.accent, skin, app.dominantColor),
                    pinned = app.packageName in pinnedPackages,
                    focusRequester = if (index == 0) entryFocus else null,
                    autoBringIntoView = true,
                    // В сетке достаточно небольшого запаса: большой 48dp запрос
                    // не помещается в нижний contentPadding и может обрезать последнюю строку.
                    bringIntoViewMargin = 16.dp,
                    onFocused = {},
                    onClick = { onLaunch(app) },
                    onLongClick = { onOpenMenu(app) }
                )
            }
        }
    }
}
