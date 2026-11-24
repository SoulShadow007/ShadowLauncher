package com.slimbox.pulselauncher

import android.content.Context
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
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
    val weatherTint = when (weather?.let { weatherKind(it.code) }) {
        WeatherKind.CLEAR, WeatherKind.PARTLY -> Color(0xFFFFC66D)
        WeatherKind.RAIN -> Color(0xFF78BCEB)
        WeatherKind.SNOW -> Color(0xFFB7DDF7)
        WeatherKind.STORM -> Color(0xFFB6A2F5)
        else -> skin.accent
    }
    Row(
        Modifier.clip(RoundedCornerShape(16.dp))
            .background(skin.surface.copy(alpha = .78f))
            .border(1.2.dp, weatherTint.copy(alpha = .58f), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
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
                Text(clock, color = skin.text, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(10.dp))
                Text(weather?.let { fmtTemp(it.temp, false) } ?: "—°", color = weatherTint, fontSize = 21.sp, fontWeight = FontWeight.Bold)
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
    val pulse = rememberInfiniteTransition(label = "system-status-pulse").animateFloat(
        initialValue = .48f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1700), repeatMode = androidx.compose.animation.core.RepeatMode.Reverse),
        label = "system-status-glow"
    ).value
    Row(
        modifier.fillMaxWidth().height(34.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Brush.horizontalGradient(listOf(skin.surface.copy(alpha = .72f), skin.surface.copy(alpha = .42f), skin.surface.copy(alpha = .72f))))
            .border(1.dp, skin.line.copy(alpha = .85f), RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        DeckStatusItem("CPU", temp, skin, pulse)
        DeckStatusItem("RAM", ram, skin, pulse)
        DeckStatusItem("СЕТЬ", network.kind, skin, pulse)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(7.dp).clip(CircleShape).background((if (network.vpn) Color(0xFF56D6A5) else skin.faint).copy(alpha = pulse)))
            Spacer(Modifier.width(6.dp))
            Text(if (network.vpn) "VPN" else "VPN —", color = skin.dim, fontSize = 10.sp)
        }
    }
}

@Composable
private fun DeckStatusItem(label: String, value: String, skin: Skin, pulse: Float) {
    Row(
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(skin.surface.copy(alpha = .28f)).padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(5.dp).clip(CircleShape).background(skin.accent.copy(alpha = pulse)))
        Spacer(Modifier.width(6.dp))
        Text(label, color = skin.faint, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = .7.sp)
        Spacer(Modifier.width(6.dp))
        Text(value, color = skin.text.copy(alpha = .92f), fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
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

private enum class DeckSettingsSection(val title: String, val subtitle: String) {
    APPEARANCE("Оформление", "Темы, фон и карточки"),
    SCREEN("Экран", "Затемнение и размер плиток"),
    WEATHER("Погода и часы", "Погода, город и прогноз"),
    APPS("Приложения", "Избранное и подписи"),
    SYSTEM("Система", "Строка состояния и запуск")
}

@Composable
fun ShadowDeckSettingsDialog(
    skin: Skin,
    selectedShell: Shell,
    selectedTileSize: TileSize,
    wallpaperLabel: String,
    showWeather: Boolean,
    showSystemStats: Boolean,
    showDimOverlay: Boolean,
    showAppLabels: Boolean,
    onSelectShell: (Shell) -> Unit,
    onSelectTileSize: (TileSize) -> Unit,
    onToggleWeather: (Boolean) -> Unit,
    onToggleSystemStats: (Boolean) -> Unit,
    onToggleDimOverlay: (Boolean) -> Unit,
    onToggleAppLabels: (Boolean) -> Unit,
    onSetDefaultLauncher: () -> Unit,
    onOpenWeatherSettings: () -> Unit,
    onPickImage: () -> Unit,
    onPickVideo: () -> Unit,
    onClearWallpaper: () -> Unit,
    onDismiss: () -> Unit
) {
    var section by remember { mutableStateOf(DeckSettingsSection.APPEARANCE) }
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Row(
            Modifier.width(850.dp).heightIn(max = 650.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xFF10141B))
                .border(1.dp, Color(0x42FFFFFF), RoundedCornerShape(24.dp))
                .padding(22.dp)
        ) {
            Column(Modifier.width(205.dp).fillMaxHeight()) {
                Text("SHADOWDECK", color = skin.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                Text("Настройки", color = Color(0xFFF5F3EE), fontSize = 25.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp, bottom = 22.dp))
                DeckSettingsSection.entries.forEach { item ->
                    val active = section == item
                    var focused by remember(item) { mutableStateOf(false) }
                    Column(
                        Modifier.fillMaxWidth().padding(bottom = 7.dp)
                            .onFocusChanged { focused = it.isFocused }
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (active || focused) skin.accent.copy(alpha = if (focused) .24f else .15f) else Color.White.copy(alpha = .035f))
                            .border(if (focused) 2.dp else if (active) 1.dp else .5.dp,
                                if (focused || active) skin.accent.copy(alpha = .9f) else Color.White.copy(alpha = .10f),
                                RoundedCornerShape(12.dp))
                            .clickable { section = item }
                            .focusable()
                            .padding(horizontal = 12.dp, vertical = 12.dp)
                    ) {
                        Text(item.title, color = if (active || focused) Color.White else Color(0xFFD1D5DC), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text(item.subtitle, color = Color(0xFF929AA7), fontSize = 10.sp, modifier = Modifier.padding(top = 3.dp))
                    }
                }
                Spacer(Modifier.weight(1f))
                SettingsAction("ЗАКРЫТЬ", skin.accent, onDismiss, Modifier.fillMaxWidth())
            }
            Box(Modifier.padding(horizontal = 18.dp).width(1.dp).height(590.dp).background(Color.White.copy(alpha = .10f)))
            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(end = 5.dp)) {
                Text(section.title.uppercase(), color = skin.accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.8.sp)
                Text(section.subtitle, color = Color(0xFFF5F3EE), fontSize = 22.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 5.dp, bottom = 20.dp))
                when (section) {
                    DeckSettingsSection.APPEARANCE -> {
                        SettingsGroupTitle("ТЕМЫ")
                        val rows = Shell.entries.chunked(3)
                        rows.forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                                row.forEach { shell ->
                                    ThemeChoiceCard(shell, shell == selectedShell, { onSelectShell(shell) }, Modifier.weight(1f))
                                }
                                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                        SettingsGroupTitle("ФОНОВОЕ ИЗОБРАЖЕНИЕ И ВИДЕО")
                        Text(wallpaperLabel, color = Color(0xFFB8C0CB), fontSize = 12.sp, modifier = Modifier.padding(top = 7.dp, bottom = 12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            SettingsAction("ВЫБРАТЬ ОБОИ", skin.accent, onPickImage, Modifier.weight(1f))
                            SettingsAction("ВЫБРАТЬ ВИДЕО", skin.accent, onPickVideo, Modifier.weight(1f))
                            SettingsAction("СБРОСИТЬ", Color(0xFF9CA3AD), onClearWallpaper, Modifier.weight(1f))
                        }
                    }
                    DeckSettingsSection.SCREEN -> {
                        SettingsGroupTitle("РАЗМЕР КАРТОЧЕК")
                        Row(horizontalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                            TileSize.entries.forEach { size ->
                                SettingsAction(size.label, skin.accent, { onSelectTileSize(size) }, Modifier.weight(1f), selected = size == selectedTileSize)
                            }
                        }
                        SettingsGroupTitle("ВНЕШНИЙ ВИД ФОНА")
                        SettingsToggleRow("Затемнение фона", "Отключите, чтобы обои отображались без тёмного слоя", showDimOverlay, skin.accent) { onToggleDimOverlay(!showDimOverlay) }
                    }
                    DeckSettingsSection.WEATHER -> {
                        SettingsToggleRow("Показывать погоду и часы", "Виджет в верхней части главного экрана", showWeather, skin.accent) { onToggleWeather(!showWeather) }
                        SettingsAction("ГОРОД И ПОГОДА", skin.accent, onOpenWeatherSettings, Modifier.fillMaxWidth())
                        Text("Нажмите на виджет погоды на главном экране, чтобы открыть подробный прогноз на 7 дней.", color = Color(0xFF9CA3AD), fontSize = 11.sp, modifier = Modifier.padding(top = 12.dp))
                    }
                    DeckSettingsSection.APPS -> {
                        SettingsToggleRow("Названия приложений", "Показывать подписи на избранных карточках", showAppLabels, skin.accent) { onToggleAppLabels(!showAppLabels) }
                    }
                    DeckSettingsSection.SYSTEM -> {
                        SettingsToggleRow("Системные показатели", "CPU, RAM, сеть и VPN в нижней панели", showSystemStats, skin.accent) { onToggleSystemStats(!showSystemStats) }
                        SettingsAction("ЛАУНЧЕР ПО УМОЛЧАНИЮ", skin.accent, onSetDefaultLauncher, Modifier.fillMaxWidth())
                        Text("Android откроет системный экран выбора приложения «Главный экран». Подтвердите ShadowDeck на телевизоре.", color = Color(0xFF9CA3AD), fontSize = 11.sp, modifier = Modifier.padding(top = 12.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsGroupTitle(title: String) {
    Text(title, color = Color(0xFF9CA3AD), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp, modifier = Modifier.padding(bottom = 10.dp, top = 3.dp))
}

@Composable
private fun SettingsToggleRow(title: String, description: String, enabled: Boolean, accent: Color, onToggle: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(bottom = 12.dp)
            .clip(RoundedCornerShape(13.dp))
            .background(Color.White.copy(alpha = .045f))
            .border(1.dp, if (enabled) accent.copy(alpha = .48f) else Color.White.copy(alpha = .10f), RoundedCornerShape(13.dp))
            .clickable(onClick = onToggle).focusable()
            .padding(horizontal = 15.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Color(0xFFF5F3EE), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(description, color = Color(0xFF929AA7), fontSize = 10.sp, modifier = Modifier.padding(top = 4.dp))
        }
        Box(
            Modifier.width(48.dp).height(27.dp).clip(RoundedCornerShape(20.dp))
                .background(if (enabled) accent.copy(alpha = .85f) else Color(0xFF454B55))
                .padding(3.dp),
            contentAlignment = if (enabled) Alignment.CenterEnd else Alignment.CenterStart
        ) {
            Box(Modifier.size(21.dp).clip(CircleShape).background(Color.White))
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
