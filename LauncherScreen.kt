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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LocalTextStyle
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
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

private val DefaultAccent = Color(0xFFFF5B2E)
private val SIDE = 44.dp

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
    val skin = remember(settings.shell) { skinFor(settings.shell) }
    val accent = resolveAccent(settings.accent, skin, focusedApp?.dominantColor)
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
            bgMode = BgMode.CUSTOM_GIF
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
    val needWeather = settings.weatherShow || settings.bgMode == BgMode.WEATHER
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
    CompositionLocalProvider(
        LocalDensity provides virtualDensity,
        LocalSkin provides skin,
        LocalTextStyle provides TextStyle(fontFamily = skin.body)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(skin.bg)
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
                skin = skin,
                bgMode = settings.bgMode,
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
                        .padding(vertical = 22.dp)
                ) {
                    // ---- верхняя панель: часы | навигация | погода
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = SIDE),
                        verticalAlignment = Alignment.Top
                    ) {
                        ClockBlock(timeStr, dateStr, if (settings.showGreeting) greetStr else "", skin, accent)
                        Box(
                            modifier = Modifier.weight(1f).padding(top = 12.dp, start = 12.dp, end = 12.dp),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            NavBar(
                                skin = skin,
                                accent = accent,
                                current = activeScreen,
                                onHome = { activeScreen = Screen.HOME },
                                onApps = { activeScreen = Screen.ALL_APPS },
                                onSettings = { activeScreen = Screen.SETTINGS }
                            )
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

                    when (activeScreen) {
                        Screen.HOME -> {
                            Spacer(Modifier.weight(1f))

                            if (settings.showRecent && recentApps.isNotEmpty()) {
                                Text(
                                    skin.label("Недавние"),
                                    color = skin.faint,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = skin.tracking.sp,
                                    modifier = Modifier.padding(horizontal = SIDE)
                                )
                                // ряд на всю ширину экрана; отступы — внутри, поэтому края не обрезают плитки
                                LazyRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    contentPadding = PaddingValues(start = SIDE, end = SIDE, top = 10.dp, bottom = 10.dp)
                                ) {
                                    items(recentApps, key = { it.packageName }) { app ->
                                        MiniTile(
                                            app = app,
                                            skin = skin,
                                            tileAccent = resolveAccent(settings.accent, skin, app.dominantColor),
                                            onFocused = { focusedApp = app },
                                            onClick = { launchApp(app) }
                                        )
                                    }
                                }
                            }

                            val current = focusedApp ?: visibleApps.firstOrNull()
                            Column(Modifier.padding(horizontal = SIDE)) {
                                Text(
                                    skin.label(if (current?.isSystemApp == true) "Системное приложение" else "Приложение"),
                                    color = accent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = skin.tracking.sp
                                )
                                Text(
                                    skin.title(current?.label ?: ""),
                                    color = skin.text,
                                    fontSize = 40.sp,
                                    fontFamily = skin.heading,
                                    fontWeight = skin.headingWeight,
                                    letterSpacing = if (skin.upperHeading) (skin.tracking / 2).sp else 0.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (settings.showHint) {
                                    Text(
                                        "ОК — запуск  ·  удерживайте ОК (или MENU) — сортировка и скрытие",
                                        color = skin.faint,
                                        fontSize = 13.sp
                                    )
                                }
                            }

                            if (isLoading) {
                                Box(Modifier.padding(horizontal = SIDE, vertical = 24.dp)) {
                                    CircularProgressIndicator(color = accent)
                                }
                            } else {
                                // Ряд на всю ширину: плитки уходят под край экрана, а не обрезаются на отступе.
                                // Вертикальный запас больше увеличения и жёсткой тени — ничего не режется.
                                LazyRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(22.dp),
                                    contentPadding = PaddingValues(start = SIDE, end = SIDE, top = 24.dp, bottom = 24.dp)
                                ) {
                                    items(visibleApps, key = { it.packageName }) { app ->
                                        AppTile(
                                            app = app,
                                            st = settings,
                                            skin = skin,
                                            tileAccent = resolveAccent(settings.accent, skin, app.dominantColor),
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
                            val statusItems = buildList {
                                if (settings.showRam) add("ОЗУ" to ramStr)
                                if (settings.showDisk) add("Диск" to storageStr)
                                if (settings.showTemp && tmp != null) add("Темп." to tmp)
                                if (settings.showNet) add("Сеть" to netStr)
                                if (settings.showUptime) add("Работает" to uptimeStr)
                            }
                            if (statusItems.isNotEmpty()) {
                                Row(
                                    modifier = Modifier.padding(horizontal = SIDE),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    statusItems.forEachIndexed { i, item ->
                                        if (i > 0) StatusDivider(skin)
                                        StatusItem(item.first, item.second, skin)
                                    }
                                }
                            }
                        }

                        Screen.ALL_APPS -> {
                            Spacer(Modifier.height(18.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = SIDE),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    skin.title("Приложения (${visibleApps.size})"),
                                    color = skin.text,
                                    fontSize = 24.sp,
                                    fontFamily = skin.heading,
                                    fontWeight = skin.headingWeight
                                )
                                if (hiddenPackages.isNotEmpty()) {
                                    Box(Modifier.width(280.dp)) {
                                        ModalMenuButton("Показать скрытые (${hiddenPackages.size})", accent) {
                                            saveHidden(emptySet())
                                        }
                                    }
                                }
                            }
                            LazyVerticalGrid(
                                columns = GridCells.Adaptive(minSize = (settings.tileSize.widthDp + 22).dp),
                                modifier = Modifier.fillMaxWidth().weight(1f),
                                contentPadding = PaddingValues(start = SIDE, end = SIDE, top = 24.dp, bottom = 24.dp),
                                horizontalArrangement = Arrangement.spacedBy(22.dp),
                                verticalArrangement = Arrangement.spacedBy(26.dp)
                            ) {
                                gridItems(visibleApps, key = { it.packageName }) { app ->
                                    AppTile(
                                        app = app,
                                        st = settings,
                                        skin = skin,
                                        tileAccent = resolveAccent(settings.accent, skin, app.dominantColor),
                                        onFocused = { focusedApp = app },
                                        onClick = { launchApp(app) },
                                        onLongClick = { menuTargetApp = app }
                                    )
                                }
                            }
                        }

                        Screen.SETTINGS -> {
                            Spacer(Modifier.height(18.dp))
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
                                modifier = Modifier.weight(1f).padding(horizontal = SIDE)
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
                    accent = resolveAccent(settings.accent, skin, app.dominantColor),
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
