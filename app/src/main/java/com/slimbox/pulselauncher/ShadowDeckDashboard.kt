package com.slimbox.pulselauncher

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.focusable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ShadowDeckWeatherHeader(
    weather: WeatherData?,
    cityName: String,
    skin: Skin,
    onClick: () -> Unit
) {
    var clock by remember { mutableStateOf("--:--") }
    var date by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        while (true) {
            val now = Date()
            clock = SimpleDateFormat("HH:mm", Locale("ru")).format(now)
            date = SimpleDateFormat("d MMMM", Locale("ru")).format(now)
            delay(15_000L)
        }
    }
    Row(
        Modifier.clip(RoundedCornerShape(16.dp))
            .background(skin.surface.copy(alpha = .72f))
            .border(1.dp, skin.line, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (weather != null) {
            WeatherIcon(kind = weatherKind(weather.code), isDay = weather.isDay,
                modifier = Modifier.size(31.dp), animated = false, light = skin.isLight)
        } else {
            Text("☁", color = skin.accent, fontSize = 22.sp)
        }
        Spacer(Modifier.width(8.dp))
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(clock, color = skin.text, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(8.dp))
                Text(weather?.let { fmtTemp(it.temp, false) } ?: "—°", color = skin.text, fontSize = 14.sp)
            }
            Text("$cityName · $date", color = skin.dim, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun ShadowDeckSystemStatusBar(
    context: Context,
    skin: Skin,
    modifier: Modifier = Modifier
) {
    var ram by remember { mutableStateOf("…") }
    var temp by remember { mutableStateOf("—") }
    var network by remember { mutableStateOf(NetInfo("Проверка…", false)) }
    LaunchedEffect(Unit) {
        while (true) {
            val stats = withContext(Dispatchers.IO) {
                Triple(readRamUsage(context), readCpuTempC(), readNetInfo(context))
            }
            ram = stats.first
            temp = stats.second?.let { "$it°" } ?: "Н/Д"
            network = stats.third
            delay(10_000L)
        }
    }
    Row(
        modifier.fillMaxWidth().height(28.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(skin.surface.copy(alpha = .48f))
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        DeckStatusItem("CPU", temp, skin)
        DeckStatusItem("RAM", ram, skin)
        DeckStatusItem("СЕТЬ", network.kind, skin)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(if (network.vpn) Color(0xFF56D6A5) else skin.faint))
            Spacer(Modifier.width(6.dp))
            Text(if (network.vpn) "VPN" else "VPN —", color = skin.dim, fontSize = 10.sp)
        }
    }
}

@Composable
private fun DeckStatusItem(label: String, value: String, skin: Skin) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = skin.faint, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = .7.sp)
        Spacer(Modifier.width(6.dp))
        Text(value, color = skin.dim, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun DashboardMetric(
    title: String,
    value: String,
    detail: String,
    skin: Skin,
    modifier: Modifier = Modifier,
    status: Boolean? = null
) {
    Column(
        modifier = modifier.height(92.dp)
            .clip(RoundedCornerShape(if (skin.shell == Shell.REELO_CINEMA) 12.dp else skin.corner.dp))
            .background(Brush.linearGradient(listOf(skin.surface.copy(alpha = .94f), skin.surface.copy(alpha = .70f))))
            .border(1.dp, skin.line, RoundedCornerShape(if (skin.shell == Shell.REELO_CINEMA) 12.dp else skin.corner.dp))
            .padding(horizontal = 15.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text(title, color = skin.faint, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp, maxLines = 1)
        Text(value, color = skin.text, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 5.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 3.dp)) {
            if (status != null) {
                Box(Modifier.size(6.dp).clip(CircleShape).background(if (status) Color(0xFF56D6A5) else Color(0xFF8A8E98)))
                Spacer(Modifier.width(6.dp))
            }
            Text(detail, color = skin.dim, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun WeatherDashboardCard(
    weather: WeatherData?,
    cityName: String,
    clock: String,
    date: String,
    skin: Skin,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.height(92.dp)
            .clip(RoundedCornerShape(if (skin.shell == Shell.REELO_CINEMA) 12.dp else skin.corner.dp))
            .background(Brush.linearGradient(listOf(skin.surface.copy(alpha = .96f), skin.surface.copy(alpha = .74f))))
            .border(1.dp, skin.line, RoundedCornerShape(if (skin.shell == Shell.REELO_CINEMA) 12.dp else skin.corner.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (weather != null) {
            WeatherIcon(
                kind = weatherKind(weather.code),
                isDay = weather.isDay,
                modifier = Modifier.size(42.dp),
                animated = false,
                light = skin.isLight
            )
        } else {
            Text("☁", color = skin.accent, fontSize = 30.sp)
        }
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (weather != null) fmtTemp(weather.temp, false) else "Погода", color = skin.text, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(8.dp))
                Text(clock, color = skin.text, fontSize = 19.sp, fontWeight = FontWeight.Light)
            }
            Text(weather?.let { weatherText(it.code) } ?: "Нажмите для обновления", color = skin.dim, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("$cityName · $date", color = skin.faint, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text("⌄", color = skin.accent, fontSize = 16.sp, modifier = Modifier.padding(start = 5.dp))
    }
}

@Composable
fun ShadowDeckSettingsDialog(
    skin: Skin,
    selectedShell: Shell,
    selectedTileSize: TileSize,
    wallpaperLabel: String,
    showWeather: Boolean,
    showSystemStats: Boolean,
    onSelectShell: (Shell) -> Unit,
    onSelectTileSize: (TileSize) -> Unit,
    onToggleWeather: (Boolean) -> Unit,
    onToggleSystemStats: (Boolean) -> Unit,
    onSetDefaultLauncher: () -> Unit,
    onOpenWeatherSettings: () -> Unit,
    onPickImage: () -> Unit,
    onPickVideo: () -> Unit,
    onClearWallpaper: () -> Unit,
    onDismiss: () -> Unit
) {
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            Modifier.width(700.dp)
                .heightIn(max = 680.dp)
                .verticalScroll(rememberScrollState())
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xFF111419))
                .border(1.dp, Color(0x35FFFFFF), RoundedCornerShape(24.dp))
                .padding(26.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("НАСТРОЙКИ SHADOWDECK", color = skin.accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                    Text("Оформление и фон", color = Color(0xFFF5F3EE), fontSize = 25.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 5.dp))
                }
                SettingsAction("ЗАКРЫТЬ", skin.accent, onDismiss)
            }
            Spacer(Modifier.height(20.dp))
            Text("ТЕМЫ", color = Color(0xFF9CA3AD), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp)
            Spacer(Modifier.height(10.dp))
            val rows = Shell.entries.chunked(4)
            rows.forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                    row.forEach { shell ->
                        ThemeChoiceCard(
                            shell = shell,
                            selected = shell == selectedShell,
                            onClick = { onSelectShell(shell) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            Spacer(Modifier.height(12.dp))
            Text("РАЗМЕР ПЛИТОК", color = Color(0xFF9CA3AD), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp)
            Spacer(Modifier.height(9.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                TileSize.entries.forEach { size ->
                    SettingsAction(
                        label = size.label,
                        accent = skin.accent,
                        onClick = { onSelectTileSize(size) },
                        modifier = Modifier.weight(1f),
                        selected = size == selectedTileSize
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Text("ПОГОДА И ИНФОРМАЦИЯ", color = Color(0xFF9CA3AD), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                SettingsAction(if (showWeather) "ПОГОДА: ВКЛ" else "ПОГОДА: ВЫКЛ", skin.accent, { onToggleWeather(!showWeather) }, Modifier.weight(1f), selected = showWeather)
                SettingsAction(if (showSystemStats) "СИСТЕМНЫЕ ПОКАЗАТЕЛИ: ВКЛ" else "СИСТЕМНЫЕ ПОКАЗАТЕЛИ: ВЫКЛ", skin.accent, { onToggleSystemStats(!showSystemStats) }, Modifier.weight(1f), selected = showSystemStats)
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                SettingsAction("ГОРОД И ПОГОДА", skin.accent, onOpenWeatherSettings, Modifier.weight(1f))
                SettingsAction("ЛАУНЧЕР ПО УМОЛЧАНИЮ", skin.accent, onSetDefaultLauncher, Modifier.weight(1f))
            }
            Spacer(Modifier.height(12.dp))
            Text("ОБОИ И ВИДЕОЗАСТАВКИ", color = Color(0xFF9CA3AD), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp)
            Text(wallpaperLabel, color = Color(0xFFF5F3EE), fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp, bottom = 12.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SettingsAction("ВЫБРАТЬ ОБОИ", skin.accent, onPickImage, Modifier.weight(1f))
                SettingsAction("ВЫБРАТЬ ВИДЕО", skin.accent, onPickVideo, Modifier.weight(1f))
                SettingsAction("СБРОСИТЬ ФОН", Color(0xFFB4B8C0), onClearWallpaper, Modifier.weight(1f))
            }
            Text(
                "Файлы выбираются через системный проводник Android. Доступ к выбранным файлам сохраняется после перезапуска.",
                color = Color(0xFF8D939D), fontSize = 11.sp, modifier = Modifier.padding(top = 12.dp)
            )
        }
    }
}

@Composable
private fun ThemeChoiceCard(
    shell: Shell,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = remember(shell) { skinFor(shell) }
    var focused by remember(shell) { mutableStateOf(false) }
    val active = selected || focused
    Column(
        modifier.height(90.dp).onFocusChanged { focused = it.isFocused }
            .clip(RoundedCornerShape(14.dp))
            .background(theme.bg)
            .border(if (focused) 2.5.dp else if (selected) 2.dp else 1.dp,
                if (active) theme.accent else Color(0x30FFFFFF), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .focusable()
            .padding(12.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Text(shell.label, color = theme.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(if (selected) "АКТИВНАЯ" else shell.blurb, color = theme.accent, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun SettingsAction(
    label: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false
) {
    var focused by remember { mutableStateOf(false) }
    val active = focused || selected
    Box(
        modifier.height(42.dp).onFocusChanged { focused = it.isFocused }
            .clip(RoundedCornerShape(11.dp))
            .background(accent.copy(alpha = if (active) .24f else .10f))
            .border(if (focused) 2.dp else 1.dp, accent.copy(alpha = if (active) 1f else .42f), RoundedCornerShape(11.dp))
            .clickable(onClick = onClick)
            .focusable()
            .padding(horizontal = 13.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = Color(0xFFF5F3EE), fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
