package com.slimbox.pulselauncher

import android.content.Context
import android.os.Build
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.focusable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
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
    fahrenheit: Boolean,
    animated: Boolean,
    clock24Hour: Boolean,
    onClick: () -> Unit
) {
    var clock by remember { mutableStateOf("--:--") }
    var date by remember { mutableStateOf("") }
    LaunchedEffect(clock24Hour) {
        while (true) {
            val now = Date()
            clock = SimpleDateFormat(if (clock24Hour) "HH:mm" else "h:mm a", Locale("ru")).format(now)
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
    Row(Modifier.clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (weather != null) {
            WeatherIcon(kind = weatherKind(weather.code), isDay = weather.isDay,
                modifier = Modifier.size(31.dp), animated = animated, light = skin.isLight)
        } else {
            Text("☁", color = skin.accent, fontSize = 22.sp)
        }
        Spacer(Modifier.width(8.dp))
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(clock, color = skin.text, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(10.dp))
                Text(weather?.let { fmtTemp(it.temp, fahrenheit) } ?: "—°", color = weatherTint, fontSize = 21.sp, fontWeight = FontWeight.Bold)
            }
            Text("$cityName · $date", color = skin.dim, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun ShadowDeckSystemStatusBar(context: Context, skin: Skin, modifier: Modifier = Modifier, showThermals: Boolean = true, showDisk: Boolean = true, showTraffic: Boolean = true, showVpn: Boolean = true, showUptime: Boolean = true) {
    var ram by remember { mutableStateOf("…") }
    var temp by remember { mutableStateOf("—") }
    var network by remember { mutableStateOf(NetInfo("Проверка…", false)) }
    var downMbps by remember { mutableStateOf(0f) }
    var upMbps by remember { mutableStateOf(0f) }
    var disk by remember { mutableStateOf("…") }
    var uptime by remember { mutableStateOf("…") }
    val sampler = remember { NetSampler() }
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) {
        // System sampling is suspended while another app is in the foreground.
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                val stats = withContext(Dispatchers.IO) { Triple(readRamUsage(context), readCpuTempC(), readNetInfo(context)) }
                val traffic = withContext(Dispatchers.IO) { sampler.sample() }
                ram = stats.first
                temp = stats.second?.let { "$it°" } ?: "Н/Д"
                network = stats.third
                disk = withContext(Dispatchers.IO) { readFreeStorage() }
                uptime = withContext(Dispatchers.IO) { readUptime() }
                if (traffic != null) { downMbps = traffic.first; upMbps = traffic.second }
                delay(2_000L)
            }
        }
    }
    Row(modifier.padding(start = 12.dp, end = 12.dp, top = 5.dp, bottom = 4.dp).height(26.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp)) {
        if (showThermals) {
            StatusValue("CPU", temp, skin)
            StatusValue("RAM", ram, skin)
        }
        if (showDisk) {
            StatusValue("Диск", disk, skin)
        }
        if (showTraffic) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                NetworkTypeIcon(network.kind, skin.accent, Modifier.size(12.dp))
                Spacer(Modifier.width(6.dp)); Text(network.kind, color = skin.dim, fontSize = 10.sp, maxLines = 1)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                TrafficArrowIcon(down = true, color = Color(0xFF75C9A7), modifier = Modifier.size(10.dp))
                Spacer(Modifier.width(4.dp)); Text(fmtMbps(downMbps), color = skin.text, fontSize = 10.sp, maxLines = 1)
                Spacer(Modifier.width(8.dp))
                TrafficArrowIcon(down = false, color = Color(0xFF78BCEB), modifier = Modifier.size(10.dp))
                Spacer(Modifier.width(4.dp)); Text(fmtMbps(upMbps), color = skin.text, fontSize = 10.sp, maxLines = 1)
            }
        }
        if (showVpn) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                VpnLockIcon(if (network.vpn) Color(0xFF56D6A5) else skin.faint.copy(alpha = .65f), Modifier.size(11.dp))
                Spacer(Modifier.width(5.dp)); Text(if (network.vpn) "VPN" else "VPN выкл.", color = skin.dim, fontSize = 9.sp)
            }
        }
        if (showUptime) {
            StatusValue("Работает", uptime, skin)
        }
    }
}
@Composable
private fun TrafficArrowIcon(down: Boolean, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val cx = size.width / 2f
        if (down) {
            drawLine(color, Offset(cx, size.height * .12f), Offset(cx, size.height * .78f), 1.7.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
            drawLine(color, Offset(size.width * .22f, size.height * .52f), Offset(cx, size.height * .82f), 1.7.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
            drawLine(color, Offset(size.width * .78f, size.height * .52f), Offset(cx, size.height * .82f), 1.7.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
        } else {
            drawLine(color, Offset(cx, size.height * .88f), Offset(cx, size.height * .22f), 1.7.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
            drawLine(color, Offset(size.width * .22f, size.height * .48f), Offset(cx, size.height * .18f), 1.7.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
            drawLine(color, Offset(size.width * .78f, size.height * .48f), Offset(cx, size.height * .18f), 1.7.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
        }
    }
}

@Composable
private fun StatusValue(label: String, value: String, skin: Skin) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = skin.faint, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = .6.sp)
        Spacer(Modifier.width(6.dp)); Text(value, color = skin.text, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
    APPEARANCE("Оформление", "Темы, шрифты и фон"), SCREEN("Экран", "Размер, оформление и показатели"), WEATHER("Погода и часы", "Погода, город и прогноз"), APPS("Приложения", "Библиотека и избранное"), SYSTEM("Система", "Запуск, обновление и сброс"), ADVANCED("Дополнительно", "Диагностика и система")
}

@Composable
private fun DeckSectionGlyph(section: DeckSettingsSection, tint: Color) {
    Canvas(Modifier.size(20.dp)) {
        val w = size.width; val h = size.height
        when (section) {
            DeckSettingsSection.APPEARANCE -> listOf(.25f, .5f, .75f).forEachIndexed { i, x ->
                drawLine(tint, Offset(w*x,h*.16f), Offset(w*x,h*.84f), 2.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
                drawCircle(tint, 2.2.dp.toPx(), Offset(w*x,h*listOf(.36f,.66f,.46f)[i]))
            }
            DeckSettingsSection.SCREEN -> {
                drawRoundRect(tint, Offset(w*.10f,h*.12f), androidx.compose.ui.geometry.Size(w*.80f,h*.62f), androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()), style = Stroke(2.dp.toPx()))
                drawLine(tint, Offset(w*.5f,h*.75f), Offset(w*.5f,h*.88f), 2.dp.toPx())
                drawLine(tint, Offset(w*.30f,h*.89f), Offset(w*.70f,h*.89f), 2.dp.toPx())
            }
            DeckSettingsSection.WEATHER -> {
                drawCircle(tint, 4.dp.toPx(), Offset(w*.5f,h*.5f))
                repeat(8) { i -> val a=i*(Math.PI/4.0); drawLine(tint, Offset(w*.5f+kotlin.math.cos(a).toFloat()*w*.31f,h*.5f+kotlin.math.sin(a).toFloat()*h*.31f), Offset(w*.5f+kotlin.math.cos(a).toFloat()*w*.44f,h*.5f+kotlin.math.sin(a).toFloat()*h*.44f), 1.8.dp.toPx(), cap=androidx.compose.ui.graphics.StrokeCap.Round) }
            }
            DeckSettingsSection.APPS -> for (r in 0..1) for (c in 0..1) drawRoundRect(tint, Offset(w*(.14f+c*.40f),h*(.14f+r*.40f)), androidx.compose.ui.geometry.Size(w*.28f,h*.28f), androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()), style=Stroke(1.8.dp.toPx()))
            DeckSettingsSection.SYSTEM -> {
                drawCircle(tint,5.dp.toPx(),Offset(w*.5f,h*.5f),style=Stroke(2.dp.toPx())); drawCircle(tint,1.8.dp.toPx(),Offset(w*.5f,h*.5f))
                repeat(8) { i -> val a=i*(Math.PI/4.0); drawLine(tint,Offset(w*.5f+kotlin.math.cos(a).toFloat()*w*.32f,h*.5f+kotlin.math.sin(a).toFloat()*h*.32f),Offset(w*.5f+kotlin.math.cos(a).toFloat()*w*.46f,h*.5f+kotlin.math.sin(a).toFloat()*h*.46f),2.dp.toPx(),cap=androidx.compose.ui.graphics.StrokeCap.Round) }
            }
            DeckSettingsSection.ADVANCED -> {
                drawLine(tint, Offset(w*.18f,h*.28f), Offset(w*.82f,h*.28f), 2.dp.toPx(), cap=androidx.compose.ui.graphics.StrokeCap.Round)
                drawLine(tint, Offset(w*.18f,h*.50f), Offset(w*.82f,h*.50f), 2.dp.toPx(), cap=androidx.compose.ui.graphics.StrokeCap.Round)
                drawLine(tint, Offset(w*.18f,h*.72f), Offset(w*.82f,h*.72f), 2.dp.toPx(), cap=androidx.compose.ui.graphics.StrokeCap.Round)
                drawCircle(tint, 2.5.dp.toPx(), Offset(w*.38f,h*.28f)); drawCircle(tint, 2.5.dp.toPx(), Offset(w*.65f,h*.50f)); drawCircle(tint, 2.5.dp.toPx(), Offset(w*.48f,h*.72f))
            }
        }
    }
}

@Composable
fun ShadowDeckSettingsDialog(
    skin: Skin,
    selectedShell: Shell,
    selectedFont: String,
    selectedTileSize: TileSize,
    wallpaperLabel: String,
    folderLabel: String,
    slideshowInterval: Int,
    slideshowShuffle: Boolean,
    smoothWallpaperTransitions: Boolean,
    showWeather: Boolean,
    showSystemStats: Boolean,
    showDimOverlay: Boolean,
    showAppLabels: Boolean,
    showFavoriteBanners: Boolean,
    weatherPosition: String,
    appSortMode: String,
    showPinnedOnly: Boolean, showSystemApps: Boolean, fahrenheit: Boolean, animateWeather: Boolean, clock24Hour: Boolean, focusEffects: Boolean,
    showThermals: Boolean, showTraffic: Boolean, showVpnStatus: Boolean,
    smartCardsEnabled: Boolean,
    tvListingsGranted: Boolean,
    onRequestTvListingsPermission: () -> Unit,
    previewPageSize: Int,
    onPreviewPageSize: (Int) -> Unit,
    onToggleSmartCards: (Boolean) -> Unit,
    onOpenTileEditor: () -> Unit,
    onAppSortMode: (String) -> Unit,
    onRefreshApps: () -> Unit,
    onTogglePinnedOnly: (Boolean) -> Unit, onToggleSystemApps: (Boolean) -> Unit, onToggleFahrenheit: (Boolean) -> Unit, onToggleWeatherAnimation: (Boolean) -> Unit,
    onToggleClock24Hour: (Boolean) -> Unit, onToggleFocusEffects: (Boolean) -> Unit,
    onToggleThermals: (Boolean) -> Unit, onToggleTraffic: (Boolean) -> Unit, onToggleVpnStatus: (Boolean) -> Unit,
    onWeatherPosition: (String) -> Unit,
    onSelectShell: (Shell) -> Unit,
    onSelectFont: (String) -> Unit,
    onSelectTileSize: (TileSize) -> Unit,
    onToggleWeather: (Boolean) -> Unit,
    onToggleSystemStats: (Boolean) -> Unit,
    onToggleDimOverlay: (Boolean) -> Unit,
    onToggleAppLabels: (Boolean) -> Unit,
    onToggleFavoriteBanners: (Boolean) -> Unit,
    onSetDefaultLauncher: () -> Unit,
    isHome: Boolean,
    adbCommand: String,
    onOpenAndroidSettings: () -> Unit,
    onOpenWeatherSettings: () -> Unit,
    onPickImage: () -> Unit,
    onPickVideo: () -> Unit,
    onPickFolder: () -> Unit,
    onSlideshowInterval: (Int) -> Unit,
    onSlideshowShuffle: (Boolean) -> Unit,
    onSmoothWallpaperTransitions: (Boolean) -> Unit,
    onClearWallpaper: () -> Unit,
    updateStatus: String,
    updateAvailable: Boolean,
    versionLabel: String,
    onCheckUpdate: () -> Unit,
    cleaning: Boolean,
    onCleanRam: () -> Unit,
    confirmReset: Boolean,
    onReset: () -> Unit,
    showDisk: Boolean,
    showUptime: Boolean,
    onToggleDisk: (Boolean) -> Unit,
    onToggleUptime: (Boolean) -> Unit,
    weatherBusy: Boolean,
    onRefreshWeather: () -> Unit,
    onDismiss: () -> Unit
) {
    var section by remember { mutableStateOf(DeckSettingsSection.APPEARANCE) }
    val firstSectionFocusRequester = remember { FocusRequester() }
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Row(
            Modifier.width(760.dp).height(520.dp)
                .clip(skin.shape(24))
                .background(
                    if (skin.bgTop != null) Brush.verticalGradient(listOf(skin.bgTop, skin.bgBottom ?: skin.bg))
                    else Brush.verticalGradient(listOf(skin.surface, skin.bg))
                )
                .border(1.dp, skin.line.copy(alpha = .9f), skin.shape(24))
                .padding(16.dp)
        ) {
            LaunchedEffect(Unit) {
                delay(160L)
                runCatching { firstSectionFocusRequester.requestFocus() }
            }
            Column(Modifier.width(158.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                DeckSettingsSection.entries.forEachIndexed { index, item ->
                    val active = section == item
                    var focused by remember(item) { mutableStateOf(false) }
                    Row(
                        Modifier.fillMaxWidth().height(40.dp)
                            .then(if (index == 0) Modifier.focusRequester(firstSectionFocusRequester) else Modifier)
                            .onFocusChanged { focused = it.isFocused }
                            .clip(RoundedCornerShape(11.dp))
                            .background(
                                when {
                                    focused -> skin.accent.copy(alpha = .20f)
                                    active -> skin.accent.copy(alpha = .10f)
                                    else -> Color.White.copy(alpha = .02f)
                                }
                            )
                            .border(
                                if (focused) 1.5.dp else 0.dp,
                                if (focused) skin.accent.copy(alpha = .9f) else Color.Transparent,
                                RoundedCornerShape(11.dp)
                            )
                            .clickable { section = item }
                            .focusable()
                            .padding(horizontal = 11.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        DeckSectionGlyph(item, if (active || focused) skin.accent else skin.dim)
                        Spacer(Modifier.width(9.dp))
                        Text(
                            item.title,
                            color = if (active || focused) skin.text else skin.dim,
                            fontSize = 11.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
            }
            Box(Modifier.padding(horizontal = 14.dp).width(1.dp).fillMaxHeight().background(skin.line.copy(alpha = .7f)))
            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(start = 2.dp)) {
                Text(section.title.uppercase(), color = skin.accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                Text(section.subtitle, color = skin.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp, bottom = 14.dp))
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
                        SettingsGroupTitle("ШРИФТЫ")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp)) {
                            SettingsAction("АВТО", skin.accent, { onSelectFont("AUTO") }, Modifier.weight(1f), selected = selectedFont == "AUTO")
                            SettingsAction("SANS", skin.accent, { onSelectFont("SANS") }, Modifier.weight(1f), selected = selectedFont == "SANS")
                            SettingsAction("SERIF", skin.accent, { onSelectFont("SERIF") }, Modifier.weight(1f), selected = selectedFont == "SERIF")
                            SettingsAction("MONO", skin.accent, { onSelectFont("MONO") }, Modifier.weight(1f), selected = selectedFont == "MONO")
                        }
                        SettingsAction("РЕДАКТОР ПЛИТОК И АНИМАЦИЙ", skin.accent, onOpenTileEditor, Modifier.fillMaxWidth().padding(bottom = 12.dp))
                        SettingsGroupTitle("ФОНОВОЕ ИЗОБРАЖЕНИЕ И ВИДЕО")
                        Text(wallpaperLabel, color = skin.dim, fontSize = 12.sp, modifier = Modifier.padding(top = 7.dp, bottom = 12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            SettingsAction("ВЫБРАТЬ ОБОИ", skin.accent, onPickImage, Modifier.weight(1f))
                            SettingsAction("ВЫБРАТЬ ВИДЕО", skin.accent, onPickVideo, Modifier.weight(1f))
                            SettingsAction("СБРОСИТЬ", Color(0xFF9CA3AD), onClearWallpaper, Modifier.weight(1f))
                        }
                        SettingsGroupTitle("СЛАЙД-ШОУ ИЗ ПАПКИ")
                        Text(folderLabel, color = skin.dim, fontSize = 12.sp, modifier = Modifier.padding(top = 5.dp, bottom = 8.dp))
                        SettingsAction("ВЫБРАТЬ ПАПКУ С МЕДИА", skin.accent, onPickFolder, Modifier.fillMaxWidth())
                        Text("Автоматически чередует изображения и видео из выбранной папки.", color = skin.faint, fontSize = 10.sp, modifier = Modifier.padding(top = 7.dp, bottom = 8.dp))
                        SettingsGroupTitle("ИНТЕРВАЛ СМЕНЫ")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            listOf(1, 5, 10, 30).forEach { minutes ->
                                SettingsAction("${minutes} МИН", skin.accent, { onSlideshowInterval(minutes) }, Modifier.weight(1f), selected = slideshowInterval == minutes)
                            }
                        }
                        SettingsToggleRow("Случайный порядок", "Не повторять текущий файл при выборе следующего", slideshowShuffle, skin.accent) { onSlideshowShuffle(!slideshowShuffle) }
                        SettingsToggleRow("Плавная смена фона", "Мягкое затемнение и появление следующего изображения или видео", smoothWallpaperTransitions, skin.accent) { onSmoothWallpaperTransitions(!smoothWallpaperTransitions) }
                    }
                    DeckSettingsSection.SCREEN -> {
                        SettingsGroupTitle("РАЗМЕР КАРТОЧЕК")
                        Row(horizontalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                            TileSize.entries.forEach { size ->
                                SettingsAction(size.label, skin.accent, { onSelectTileSize(size) }, Modifier.weight(1f), selected = size == selectedTileSize)
                            }
                        }
                        SettingsGroupTitle("ОФОРМЛЕНИЕ")
                        SettingsToggleRow("Затемнение фона", "Отключите, чтобы обои отображались без тёмного слоя", showDimOverlay, skin.accent) { onToggleDimOverlay(!showDimOverlay) }
                        SettingsToggleRow("Эффекты фокуса", "Лёгкое увеличение выбранной плитки и пункта меню", focusEffects, skin.accent) { onToggleFocusEffects(!focusEffects) }
                        SettingsGroupTitle("ПОКАЗАТЕЛИ")
                        SettingsToggleRow("Панель показателей", "Показывать или скрывать нижнюю строку состояния целиком", showSystemStats, skin.accent) { onToggleSystemStats(!showSystemStats) }
                        SettingsToggleRow("CPU и RAM", "Температура процессора и использование памяти", showThermals, skin.accent) { onToggleThermals(!showThermals) }
                        SettingsToggleRow("Свободное место", "Свободное пространство накопителя", showDisk, skin.accent) { onToggleDisk(!showDisk) }
                        SettingsToggleRow("Сеть и скорость", "Тип подключения и входящий/исходящий трафик", showTraffic, skin.accent) { onToggleTraffic(!showTraffic) }
                        SettingsToggleRow("VPN", "Отображать состояние VPN-подключения", showVpnStatus, skin.accent) { onToggleVpnStatus(!showVpnStatus) }
                        SettingsToggleRow("Время работы", "Сколько приставка работает без перезагрузки", showUptime, skin.accent) { onToggleUptime(!showUptime) }
                    }
                    DeckSettingsSection.WEATHER -> {
                        SettingsToggleRow("Показывать погоду и часы", "Виджет в верхней части главного экрана", showWeather, skin.accent) { onToggleWeather(!showWeather) }
                        SettingsAction("ГОРОД И ПОГОДА", skin.accent, onOpenWeatherSettings, Modifier.fillMaxWidth())
                        SettingsGroupTitle("РАСПОЛОЖЕНИЕ ВИДЖЕТА")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            SettingsAction("СЛЕВА", skin.accent, { onWeatherPosition("LEFT") }, Modifier.weight(1f), selected = weatherPosition == "LEFT")
                            SettingsAction("СПРАВА", skin.accent, { onWeatherPosition("RIGHT") }, Modifier.weight(1f), selected = weatherPosition == "RIGHT")
                        }
                        SettingsGroupTitle("ОТОБРАЖЕНИЕ")
                        SettingsToggleRow("Температура в Фаренгейтах", "Переключение между °C и °F", fahrenheit, skin.accent) { onToggleFahrenheit(!fahrenheit) }
                        SettingsToggleRow("Анимация погодных иконок", "Ненавязчивое движение погодных символов", animateWeather, skin.accent) { onToggleWeatherAnimation(!animateWeather) }
                        SettingsToggleRow("24-часовой формат", "Например, 18:45 вместо 6:45 PM", clock24Hour, skin.accent) { onToggleClock24Hour(!clock24Hour) }
                        Text("Нажмите на виджет погоды на главном экране, чтобы открыть подробный прогноз на 7 дней.", color = skin.faint, fontSize = 10.sp, modifier = Modifier.padding(top = 8.dp))
                        SettingsAction(if (weatherBusy) "ОБНОВЛЯЮ ПОГОДУ…" else "ОБНОВИТЬ ПОГОДУ", skin.accent, onRefreshWeather, Modifier.fillMaxWidth().padding(top = 8.dp))
                    }
                    DeckSettingsSection.APPS -> {
                        SettingsToggleRow("Умные карточки", "Показывать недавно запущенные приложения над избранным", smartCardsEnabled, skin.accent) { onToggleSmartCards(!smartCardsEnabled) }
                        SettingsToggleRow("Баннеры в избранном", "Показывать широкие изображения приложений на главной", showFavoriteBanners, skin.accent) { onToggleFavoriteBanners(!showFavoriteBanners) }
                        SettingsToggleRow("Названия приложений", "Показывать подписи на избранных карточках", showAppLabels, skin.accent) { onToggleAppLabels(!showAppLabels) }
                        SettingsGroupTitle("ДОСТУП К КАНАЛАМ ANDROID TV")
                        Text(
                            if (tvListingsGranted) "Доступ разрешён. ShadowDeck может читать каналы и программы приложений."
                            else "Доступ не разрешён. Предпросмотр каналов будет скрыт, пока вы не предоставите разрешение.",
                            color = skin.dim,
                            fontSize = 10.sp,
                            modifier = Modifier.padding(top = 5.dp, bottom = 8.dp)
                        )
                        if (!tvListingsGranted) {
                            SettingsAction("ЗАПРОСИТЬ ДОСТУП К КАНАЛАМ", skin.accent, onRequestTvListingsPermission, Modifier.fillMaxWidth().padding(bottom = 10.dp))
                        }
                        SettingsGroupTitle("КАРУСЕЛЬ ПРЕДПРОСМОТРА")
                        Text("Количество карточек на одной странице", color = skin.dim, fontSize = 10.sp, modifier = Modifier.padding(bottom = 7.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                            listOf(6, 5, 4, 3).forEach { count ->
                                SettingsAction("$count ПЛИТКИ", skin.accent, { onPreviewPageSize(count) }, Modifier.weight(1f), selected = previewPageSize == count)
                            }
                        }
                        SettingsToggleRow("Только избранные", "Скрывать остальные приложения в библиотеке", showPinnedOnly, skin.accent) { onTogglePinnedOnly(!showPinnedOnly) }
                        SettingsToggleRow("Системные приложения", "Показывать системные приложения в библиотеке", showSystemApps, skin.accent) { onToggleSystemApps(!showSystemApps) }
                        SettingsGroupTitle("ПОРЯДОК В БИБЛИОТЕКЕ")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            SettingsAction("ПО ИМЕНИ ↑", skin.accent, { onAppSortMode("AZ") }, Modifier.weight(1f), selected = appSortMode == "AZ")
                            SettingsAction("ПО ИМЕНИ ↓", skin.accent, { onAppSortMode("ZA") }, Modifier.weight(1f), selected = appSortMode == "ZA")
                            SettingsAction("СИСТЕМНЫЙ", skin.accent, { onAppSortMode("DEFAULT") }, Modifier.weight(1f), selected = appSortMode == "DEFAULT")
                        }
                        Text("Порядок применяется сразу к сетке приложений.", color = skin.faint, fontSize = 11.sp, modifier = Modifier.padding(top = 8.dp, bottom = 8.dp))
                        SettingsAction("ОБНОВИТЬ СПИСОК ПРИЛОЖЕНИЙ", skin.accent, onRefreshApps, Modifier.fillMaxWidth())
                        Text("Повторно просканировать установленные приложения и обновить иконки после установки или удаления.", color = skin.faint, fontSize = 9.sp, modifier = Modifier.padding(top = 5.dp))
                    }
                    DeckSettingsSection.SYSTEM -> {
                        SettingsGroupTitle("ЗАПУСК")
                        SettingsAction(
                            if (isHome) "ЛАУНЧЕР ПО УМОЛЧАНИЮ · ДА" else "НАЗНАЧИТЬ ЛАУНЧЕР ПО УМОЛЧАНИЮ",
                            skin.accent,
                            onSetDefaultLauncher,
                            Modifier.fillMaxWidth(),
                            selected = isHome
                        )
                        Text(
                            if (isHome) "Кнопка Home открывает ShadowDeck."
                            else "Выберите ShadowDeck в системном окне. Если Home всё равно открывает родной лаунчер — один раз выполните по ADB:\n$adbCommand",
                            color = skin.faint,
                            fontSize = 10.sp,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                        SettingsGroupTitle("ОБНОВЛЕНИЕ")
                        SettingsAction(updateStatus, skin.accent, onCheckUpdate, Modifier.fillMaxWidth(), selected = updateAvailable)
                        Text("Установлено $versionLabel. Скачивает новую сборку с GitHub и устанавливает поверх.", color = skin.faint, fontSize = 10.sp, modifier = Modifier.padding(top = 8.dp))
                        SettingsGroupTitle("ОБСЛУЖИВАНИЕ")
                        SettingsAction(if (cleaning) "ОЧИСТКА ОЗУ…" else "ОЧИСТИТЬ ОЗУ", skin.accent, onCleanRam, Modifier.fillMaxWidth())
                        Text("Закрывает фоновые приложения, кроме VPN.", color = skin.faint, fontSize = 10.sp, modifier = Modifier.padding(top = 8.dp))
                        SettingsAction(if (confirmReset) "НАЖМИТЕ ЕЩЁ РАЗ ДЛЯ СБРОСА" else "СБРОСИТЬ НАСТРОЙКИ", Color(0xFFE56A6A), onReset, Modifier.fillMaxWidth().padding(top = 10.dp))
                        Text("Вернёт лаунчер к исходным настройкам.", color = skin.faint, fontSize = 10.sp, modifier = Modifier.padding(top = 8.dp))
                    }
                    DeckSettingsSection.ADVANCED -> {
                        SettingsGroupTitle("ИНФОРМАЦИЯ ОБ УСТРОЙСТВЕ")
                        Text("${Build.MANUFACTURER} ${Build.MODEL}", color = skin.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 3.dp))
                        Text("Android ${Build.VERSION.RELEASE} · API ${Build.VERSION.SDK_INT}", color = skin.dim, fontSize = 11.sp, modifier = Modifier.padding(bottom = 3.dp))
                        Text("Интерфейс оптимизирован для экрана 16:9 и управления пультом D-pad.", color = skin.faint, fontSize = 10.sp, modifier = Modifier.padding(bottom = 12.dp))
                        SettingsGroupTitle("СИСТЕМА")
                        SettingsAction("ОТКРЫТЬ НАСТРОЙКИ ANDROID", skin.accent, onOpenAndroidSettings, Modifier.fillMaxWidth())
                        Text("Доступные системные пункты зависят от прошивки телевизора.", color = skin.faint, fontSize = 10.sp, modifier = Modifier.padding(top = 8.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsGroupTitle(title: String) {
    val skin = LocalSkin.current
    Text(title, color = skin.dim, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp, modifier = Modifier.padding(bottom = 7.dp, top = 2.dp))
}

@Composable
private fun SettingsToggleRow(title: String, description: String, enabled: Boolean, accent: Color, onToggle: () -> Unit) {
    val skin = LocalSkin.current
    var focused by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().padding(bottom = 6.dp)
            .onFocusChanged { focused = it.isFocused }
            .clip(skin.shape(12))
            .background(skin.surface.copy(alpha = if (focused) .72f else .42f))
            .border(if (focused) 2.dp else 1.dp, if (focused) accent else if (enabled) accent.copy(alpha = .62f) else skin.line, skin.shape(12))
            .clickable(onClick = onToggle).focusable()
            .padding(horizontal = 11.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = skin.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text(description, color = skin.dim, fontSize = 9.sp, modifier = Modifier.padding(top = 2.dp))
        }
        Box(Modifier.width(40.dp).height(22.dp).clip(RoundedCornerShape(20.dp))
            .background(if (enabled) accent.copy(alpha = .85f) else skin.line).padding(3.dp),
            contentAlignment = if (enabled) Alignment.CenterEnd else Alignment.CenterStart) {
            Box(Modifier.size(16.dp).clip(CircleShape).background(Color.White))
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
        modifier.height(76.dp).onFocusChanged { focused = it.isFocused }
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
    val skin = LocalSkin.current
    var focused by remember { mutableStateOf(false) }
    val active = focused || selected
    Box(
        modifier.height(38.dp).onFocusChanged { focused = it.isFocused }
            .clip(skin.shape(11))
            .background(if (active) accent.copy(alpha = .12f) else skin.surface.copy(alpha = .48f))
            .border(if (focused) 2.dp else 1.dp, accent.copy(alpha = if (active) 1f else .58f), skin.shape(11))
            .clickable(onClick = onClick)
            .focusable()
            .padding(horizontal = 13.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = skin.text, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
