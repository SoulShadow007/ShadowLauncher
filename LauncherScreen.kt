package com.slimbox.pulselauncher

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil.ImageLoader
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class Screen { HOME, ALL_APPS, SETTINGS, ZEN }

private val DefaultAccent = Color(0xFF10B981)

private fun greetingFor(hour: Int, name: String): String {
    val base = when {
        hour < 5 -> "Доброй ночи"
        hour < 12 -> "Доброе утро"
        hour < 18 -> "Добрый день"
        else -> "Добрый вечер"
    }
    return if (name.isBlank()) base else "$base, $name"
}

@Composable
fun LauncherScreen(homeTick: Int) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("gedyhome_slimbox_ru", Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val gifImageLoader = remember {
        ImageLoader.Builder(context).components {
            if (Build.VERSION.SDK_INT >= 28) add(ImageDecoderDecoder.Factory()) else add(GifDecoder.Factory())
        }.build()
    }

    // ---------------- состояние
    var settings by remember { mutableStateOf(LauncherSettings(prefs)) }
    var activeScreen by remember { mutableStateOf(Screen.HOME) }
    val lastInteraction = remember { LongArray(1) { System.currentTimeMillis() } }

    var allApps by remember { mutableStateOf<List<InstalledApp>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var reloadTick by remember { mutableIntStateOf(0) }
    var focusedApp by remember { mutableStateOf<InstalledApp?>(null) }
    var menuTargetApp by remember { mutableStateOf<InstalledApp?>(null) }
    var recents by remember { mutableStateOf(loadRecents(prefs)) }

    var orderedPackages by remember {
        mutableStateOf<List<String>>(prefs.getString("order", "")?.split(",")?.filter { it.isNotBlank() } ?: emptyList())
    }
    var hiddenPackages by remember {
        mutableStateOf<Set<String>>(prefs.getStringSet("hidden_pkgs", emptySet())?.toSet() ?: emptySet())
    }

    var timeStr by remember { mutableStateOf("--:--") }
    var dateStr by remember { mutableStateOf("") }
    var greetStr by remember { mutableStateOf("") }
    var ramStr by remember { mutableStateOf("…") }
    var storageStr by remember { mutableStateOf("…") }
    var tempStr by remember { mutableStateOf<String?>(null) }
    var netStr by remember { mutableStateOf("…") }
    var uptimeStr by remember { mutableStateOf("…") }
    var cleaning by remember { mutableStateOf(false) }
    var isHome by remember { mutableStateOf(isDefaultHome(context)) }

    var city by remember { mutableStateOf(loadCity(prefs)) }
    var weather by remember { mutableStateOf(loadWeatherCache(prefs, loadCity(prefs))) }
    var weatherFailed by remember { mutableStateOf(false) }
    var weatherTick by remember { mutableIntStateOf(0) }
    var showWeather by remember { mutableStateOf(false) }
    var showCityPicker by remember { mutableStateOf(false) }
    var showNameDialog by remember { mutableStateOf(false) }
    var showHomeHint by remember { mutableStateOf(false) }

    // ---------------- масштаб интерфейса («разрешение»)
    val dm = context.resources.displayMetrics
    val pxW = maxOf(dm.widthPixels, dm.heightPixels)
    val pxH = minOf(dm.widthPixels, dm.heightPixels)
    val designW = if (settings.uiScale == UiScale.AUTO) {
        (pxW / 3f).coerceIn(960f, 1600f)   // 4K -> 1280 dp, 1080p и ниже -> 960 dp
    } else {
        settings.uiScale.widthDp.toFloat()
    }
    val virtualDensity = Density(density = pxW / designW, fontScale = 1f)

    // ---------------- вычисляемое
    val sortedAll = remember(allApps, orderedPackages) {
        allApps.sortedBy { a ->
            val i = orderedPackages.indexOf(a.packageName)
            if (i == -1) 9999 else i
        }
    }
    val sortedNames = remember(sortedAll) { sortedAll.map { it.packageName } }
    val visibleApps = remember(sortedAll, hiddenPackages) { sortedAll.filter { it.packageName !in hiddenPackages } }
    val recentApps = remember(recents, allApps, hiddenPackages) {
        recents.mapNotNull { p -> allApps.find { it.packageName == p } }.filter { it.packageName !in hiddenPackages }
    }
    val accent = settings.accent.color ?: (focusedApp?.dominantColor ?: DefaultAccent)
    val animSpeed = settings.animSpeed.factor

    // ---------------- действия
    fun saveOrder(list: List<String>) {
        orderedPackages = list
        prefs.edit().putString("order", list.joinToString(",")).apply()
    }

    fun saveHidden(set: Set<String>) {
        hiddenPackages = set
        prefs.edit().putStringSet("hidden_pkgs", set).apply()
    }

    fun launchApp(app: InstalledApp) {
        recents = pushRecent(prefs, app.packageName)
        launchPackage(context, app.packageName)
    }

    fun applyGif(uri: String) {
        settings.update {
            gifUri = uri
            theme = LauncherTheme.CUSTOM_GIF
        }
    }

    val gifPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) { }
            applyGif(uri.toString())
        }
    }

    // На многих ТВ-боксах нет системного выбора файлов: тогда берём файл из папки приложения
    fun pickGif() {
        try {
            gifPicker.launch(arrayOf("image/gif", "image/*"))
        } catch (_: Exception) {
            val dir = context.getExternalFilesDir("backgrounds")
            val file = dir?.listFiles { f ->
                f.extension.lowercase(Locale.ROOT) in setOf("gif", "webp", "png", "jpg", "jpeg")
            }?.firstOrNull()
            if (file != null) {
                applyGif(Uri.fromFile(file).toString())
            } else {
                Toast.makeText(
                    context,
                    "Нет выбора файлов. Положи GIF в папку: ${dir?.absolutePath ?: "недоступно"}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    fun cleanRam() {
        if (cleaning) return
        cleaning = true
        scope.launch {
            val freed = cleanBackgroundApps(context, allApps)
            ramStr = readRamUsage(context)
            cleaning = false
            Toast.makeText(
                context,
                if (freed > 0) "Свободно +$freed МБ" else "Фоновых процессов для очистки не нашлось",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    // ---------------- эффекты
    LaunchedEffect(homeTick) {
        if (homeTick > 0) {
            activeScreen = Screen.HOME
            menuTargetApp = null
            showWeather = false
            showCityPicker = false
            showNameDialog = false
            showHomeHint = false
        }
    }

    // Часы: обновляем ровно на границе минуты
    LaunchedEffect(settings.clock24, settings.userName) {
        val tFmt = SimpleDateFormat(if (settings.clock24) "HH:mm" else "h:mm a", Locale("ru"))
        val dFmt = SimpleDateFormat("EEEE, d MMMM", Locale("ru"))
        while (true) {
            val now = Date()
            timeStr = tFmt.format(now)
            dateStr = dFmt.format(now).replaceFirstChar { it.uppercase() }
            greetStr = greetingFor(Calendar.getInstance().get(Calendar.HOUR_OF_DAY), settings.userName)
            delay(60_000L - (System.currentTimeMillis() % 60_000L) + 50L)
        }
    }

    // Системные показатели
    LaunchedEffect(Unit) {
        while (true) {
            ramStr = readRamUsage(context)
            storageStr = readFreeStorage()
            tempStr = readCpuTempC()?.let { "$it°C" }
            netStr = readNetworkLabel(context)
            uptimeStr = readUptime()
            delay(10_000L)
        }
    }

    // Нажимали ли «Главный лаунчер» в настройках — перепроверяем при открытии экрана
    LaunchedEffect(activeScreen) {
        isHome = isDefaultHome(context)
        lastInteraction[0] = System.currentTimeMillis()
    }

    // Заставка при бездействии (только пока лаунчер на экране)
    LaunchedEffect(settings.idle, activeScreen) {
        if (settings.idle == IdleMode.OFF || activeScreen == Screen.ZEN) return@LaunchedEffect
        while (true) {
            delay(10_000L)
            val noDialogs = menuTargetApp == null && !showWeather && !showCityPicker && !showNameDialog && !showHomeHint
            val idleMs = System.currentTimeMillis() - lastInteraction[0]
            if (noDialogs && idleMs > settings.idle.minutes * 60_000L) {
                activeScreen = Screen.ZEN
                break
            }
        }
    }

    // Список приложений: при старте и при установке/удалении/обновлении пакетов
    DisposableEffect(Unit) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, i: Intent?) { reloadTick++ }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }

    LaunchedEffect(reloadTick) {
        if (reloadTick > 0) delay(600) // несколько событий подряд склеиваем в одну перезагрузку
        val loaded = scanDeviceApps(context, DefaultAccent)
        allApps = loaded
        if (orderedPackages.isEmpty()) {
            val initial = loaded.sortedBy { a ->
                val i = defaultPriority.indexOf(a.packageName)
                if (i == -1) 999 else i
            }.map { it.packageName }
            saveOrder(initial)
        }
        val f = focusedApp
        if (f == null || loaded.none { it.packageName == f.packageName }) focusedApp = loaded.firstOrNull()
        isLoading = false
    }

    // Погода нужна виджету и теме «По погоде»; обновляем раз в 30 минут, при ошибке — через 2
    val needWeather = settings.weatherShow || settings.theme == LauncherTheme.WEATHER
    LaunchedEffect(city, weatherTick, needWeather) {
        if (!needWeather) return@LaunchedEffect
        while (true) {
            try {
                val w = WeatherRepo.fetch(city)
                weather = w
                weatherFailed = false
                prefs.edit().putString("w_cache", w.toJson()).apply()
                delay(30 * 60 * 1000L)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                weatherFailed = weather == null
                delay(2 * 60 * 1000L)
            }
        }
    }

    BackHandler(enabled = true) {
        if (activeScreen != Screen.HOME) activeScreen = Screen.HOME
    }

    val tmp = tempStr
    val weatherLine = weather?.let { "${fmtTemp(it.temp, settings.fahrenheit)} · ${weatherText(it.code)} · ${it.city}" } ?: ""

    // ---------------- интерфейс
    CompositionLocalProvider(LocalDensity provides virtualDensity) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF04070B))
                .onPreviewKeyEvent { lastInteraction[0] = System.currentTimeMillis(); false }
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            lastInteraction[0] = System.currentTimeMillis()
                            if (event.type == PointerEventType.Press && activeScreen == Screen.ZEN) {
                                activeScreen = Screen.HOME
                            }
                        }
                    }
                }
        ) {
            ThemeBackground(
                theme = settings.theme,
                accent = accent,
                speed = animSpeed,
                animated = settings.animations,
                dim = settings.dim.alpha,
                gifUri = settings.gifUri,
                gifLoader = gifImageLoader,
                weather = weather
            )

            if (activeScreen == Screen.ZEN) {
                ZenScreen(timeStr, dateStr, weatherLine, accent) { activeScreen = Screen.HOME }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 44.dp, vertical = 26.dp)
                ) {
                    // ---- верхняя строка: часы слева, погода справа
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column {
                            if (settings.showGreeting && greetStr.isNotBlank()) {
                                Text(greetStr, color = accent, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Text(timeStr, color = Color.White, fontSize = 54.sp, fontWeight = FontWeight.Light)
                            Text(dateStr, color = Color.White.copy(alpha = 0.7f), fontSize = 15.sp)
                        }
                        if (settings.weatherShow) {
                            WeatherWidget(
                                weather = weather,
                                failed = weatherFailed,
                                cityName = city.name,
                                accent = accent,
                                fahrenheit = settings.fahrenheit,
                                animated = settings.animations && settings.weatherAnimated,
                                speed = animSpeed,
                                onClick = { if (weather != null) showWeather = true else showCityPicker = true }
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    // ---- навигация
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.08f))
                            .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(50))
                            .padding(6.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        GedyNavPill("Главная", activeScreen == Screen.HOME, accent) { activeScreen = Screen.HOME }
                        GedyNavPill("Приложения (${visibleApps.size})", activeScreen == Screen.ALL_APPS, accent) {
                            activeScreen = Screen.ALL_APPS
                        }
                        GedyNavPill("Заставка", false, accent) { activeScreen = Screen.ZEN }
                        GedyNavPill("Настройки", activeScreen == Screen.SETTINGS, accent) { activeScreen = Screen.SETTINGS }
                    }

                    when (activeScreen) {
                        Screen.HOME -> {
                            Spacer(Modifier.weight(1f))

                            if (settings.showRecent && recentApps.isNotEmpty()) {
                                Text("НЕДАВНИЕ", color = Color.White.copy(alpha = 0.45f), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                                ) {
                                    items(recentApps, key = { it.packageName }) { app ->
                                        MiniTile(
                                            app = app,
                                            tileAccent = settings.accent.color ?: app.dominantColor,
                                            onFocused = { focusedApp = app },
                                            onClick = { launchApp(app) }
                                        )
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                            }

                            val current = focusedApp ?: visibleApps.firstOrNull()
                            Text(
                                if (current?.isSystemApp == true) "СИСТЕМНОЕ ПРИЛОЖЕНИЕ" else "ПРИЛОЖЕНИЕ",
                                color = accent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                current?.label ?: "",
                                color = Color.White,
                                fontSize = 40.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (settings.showHint) {
                                Text(
                                    "ОК — запуск  ·  удерживайте ОК (или MENU) — сортировка и скрытие",
                                    color = Color.White.copy(alpha = 0.5f),
                                    fontSize = 13.sp
                                )
                            }
                            Spacer(Modifier.height(12.dp))

                            if (isLoading) {
                                CircularProgressIndicator(color = accent)
                            } else {
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp)
                                ) {
                                    items(visibleApps, key = { it.packageName }) { app ->
                                        AppTile(
                                            app = app,
                                            st = settings,
                                            tileAccent = settings.accent.color ?: app.dominantColor,
                                            onFocused = {
                                                focusedApp = app
                                                if (settings.focusSound) audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK)
                                            },
                                            onClick = { launchApp(app) },
                                            onLongClick = { menuTargetApp = app }
                                        )
                                    }
                                }
                            }

                            // ---- строка системных показателей
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                                if (settings.showRam) StatusItem("ОЗУ", ramStr, accent)
                                if (settings.showDisk) StatusItem("ДИСК", storageStr, accent)
                                if (settings.showTemp && tmp != null) StatusItem("ТЕМП.", tmp, accent)
                                if (settings.showNet) StatusItem("СЕТЬ", netStr, accent)
                                if (settings.showUptime) StatusItem("РАБОТАЕТ", uptimeStr, accent)
                            }
                        }

                        Screen.ALL_APPS -> {
                            Spacer(Modifier.height(16.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Приложения (${visibleApps.size})",
                                    color = Color.White,
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                if (hiddenPackages.isNotEmpty()) {
                                    Box(Modifier.width(280.dp)) {
                                        ModalMenuButton("Показать скрытые (${hiddenPackages.size})", accent) {
                                            saveHidden(emptySet())
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            LazyVerticalGrid(
                                columns = GridCells.Adaptive(minSize = (settings.tileSize.widthDp + 16).dp),
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                verticalArrangement = Arrangement.spacedBy(18.dp)
                            ) {
                                gridItems(visibleApps, key = { it.packageName }) { app ->
                                    AppTile(
                                        app = app,
                                        st = settings,
                                        tileAccent = settings.accent.color ?: app.dominantColor,
                                        onFocused = { focusedApp = app },
                                        onClick = { launchApp(app) },
                                        onLongClick = { menuTargetApp = app }
                                    )
                                }
                            }
                        }

                        Screen.SETTINGS -> {
                            Spacer(Modifier.height(16.dp))
                            SettingsScreen(
                                st = settings,
                                accent = accent,
                                cityName = city.name,
                                pxWidth = pxW,
                                pxHeight = pxH,
                                designWidthDp = designW.toInt(),
                                tempNow = tmp,
                                isDefaultHome = isHome,
                                cleaning = cleaning,
                                onPickGif = { pickGif() },
                                onPickCity = { showCityPicker = true },
                                onRefreshWeather = { weatherTick++ },
                                onSetHome = {
                                    if (!requestDefaultHome(context)) showHomeHint = true
                                },
                                onCleanRam = { cleanRam() },
                                onOpenAndroidSettings = { openSystemSettings(context) },
                                onEditName = { showNameDialog = true },
                                onReset = { settings = LauncherSettings.reset(prefs) },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Screen.ZEN -> { }
                    }
                }
            }

            // ---------------- модальные окна
            menuTargetApp?.let { app ->
                GedyCardOptionsModal(
                    app = app,
                    accent = settings.accent.color ?: app.dominantColor,
                    onMoveToFront = {
                        saveOrder(listOf(app.packageName) + sortedNames.filter { it != app.packageName })
                        menuTargetApp = null
                    },
                    // Сдвиг не закрывает окно — можно нажимать несколько раз подряд
                    onMoveLeft = { saveOrder(moveInOrder(sortedNames, hiddenPackages, app.packageName, -1)) },
                    onMoveRight = { saveOrder(moveInOrder(sortedNames, hiddenPackages, app.packageName, 1)) },
                    onHide = {
                        saveHidden(hiddenPackages + app.packageName)
                        if (focusedApp?.packageName == app.packageName) focusedApp = null
                        menuTargetApp = null
                    },
                    onDetails = {
                        openAppDetails(context, app.packageName)
                        menuTargetApp = null
                    },
                    onDismiss = { menuTargetApp = null }
                )
            }

            val w = weather
            if (showWeather && w != null) {
                WeatherDialog(
                    weather = w,
                    accent = accent,
                    fahrenheit = settings.fahrenheit,
                    animated = settings.animations && settings.weatherAnimated,
                    speed = animSpeed,
                    onChangeCity = { showWeather = false; showCityPicker = true },
                    onRefresh = { weatherTick++ },
                    onDismiss = { showWeather = false }
                )
            }

            if (showCityPicker) {
                CityPickerDialog(
                    accent = accent,
                    onPick = { pick ->
                        city = pick
                        saveCity(prefs, pick)
                        weather = null
                        weatherFailed = false
                        weatherTick++
                        showCityPicker = false
                    },
                    onDismiss = { showCityPicker = false }
                )
            }

            if (showNameDialog) {
                TextInputDialog(
                    title = "Как к вам обращаться?",
                    initial = settings.userName,
                    accent = accent,
                    onConfirm = { name ->
                        settings.update { userName = name }
                        showNameDialog = false
                    },
                    onDismiss = { showNameDialog = false }
                )
            }

            if (showHomeHint) {
                InfoDialog(
                    title = "Сделать лаунчер главным",
                    text = "На этой прошивке нет системного выбора домашнего приложения. " +
                        "Подключите приставку по ADB и выполните команду:\n\n$ADB_SET_HOME\n\n" +
                        "Либо нажмите кнопку Home: если система предложит выбрать лаунчер, выберите этот и «Всегда».",
                    accent = accent,
                    onDismiss = { showHomeHint = false }
                )
            }
        }
    }
}
