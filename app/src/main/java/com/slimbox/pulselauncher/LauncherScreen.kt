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
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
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

@OptIn(ExperimentalFoundationApi::class)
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
    val contentFocus = remember { FocusRequester() }

    var allApps by remember { mutableStateOf<List<InstalledApp>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var reloadTick by remember { mutableIntStateOf(0) }
    var focusedApp by remember { mutableStateOf<InstalledApp?>(null) }
    var menuTargetApp by remember { mutableStateOf<InstalledApp?>(null) }
    var menuFromHome by remember { mutableStateOf(false) }
    var recents by remember { mutableStateOf(loadRecents(prefs)) }

    // Главная: только то, что пользователь добавил сам (по умолчанию пусто)
    var pinned by remember { mutableStateOf(loadPinned(prefs)) }

    // Свои фоновые картинки
    var bgSources by remember { mutableStateOf<List<String>>(emptyList()) }
    var showPicker by remember { mutableStateOf(false) }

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
    var netInfo by remember { mutableStateOf(NetInfo("…", false, null)) }
    var netDown by remember { mutableStateOf(0f) }
    var netUp by remember { mutableStateOf(0f) }
    var netHistory by remember { mutableStateOf<List<Float>>(emptyList()) }

    var city by remember { mutableStateOf(loadCity(prefs)) }
    var weather by remember { mutableStateOf(loadWeatherCache(prefs, loadCity(prefs))) }
    var weatherFailed by remember { mutableStateOf(false) }
    var weatherTick by remember { mutableIntStateOf(0) }
    var weatherBusy by remember { mutableStateOf(false) }
    var weatherError by remember { mutableStateOf(false) }
    var manualRefresh by remember { mutableStateOf(false) }
    var weatherUpdatedAt by remember { mutableStateOf(prefs.getLong("w_time", 0L)) }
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
    val skin = remember(settings.shell) { skinFor(settings.shell) }
    val accent = resolveAccent(settings.accent, skin, focusedApp?.dominantColor)
    val animSpeed = settings.animSpeed.factor

    val pinnedApps = remember(pinned, allApps) { pinned.mapNotNull { p -> allApps.find { it.packageName == p } } }
    val recentApps = remember(recents, allApps) { recents.mapNotNull { p -> allApps.find { it.packageName == p } } }

    // ---------------- действия
    fun savePinnedList(list: List<String>) {
        pinned = list
        savePinned(prefs, list)
    }

    fun togglePin(pkg: String) {
        savePinnedList(if (pkg in pinned) pinned.filter { it != pkg } else pinned + pkg)
    }

    fun launchApp(app: InstalledApp) {
        recents = pushRecent(prefs, app.packageName)
        launchPackage(context, app.packageName)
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

    // Выбор своих картинок: сперва разрешение на чтение, затем собственный выбор файлов пультом
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        showPicker = true
    }
    fun openPicker() {
        if (hasMediaPermission(context)) {
            showPicker = true
        } else {
            try {
                permLauncher.launch(mediaPermission())
            } catch (_: Exception) {
                showPicker = true
            }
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
            showPicker = false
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

    // При смене раздела: проверяем «главный лаунчер», сбрасываем выделение и ставим фокус пульта
    LaunchedEffect(activeScreen) {
        isHome = isDefaultHome(context)
        lastInteraction[0] = System.currentTimeMillis()
        focusedApp = null
    }
    LaunchedEffect(activeScreen, isLoading, pinnedApps.isEmpty()) {
        if (activeScreen != Screen.ZEN) {
            delay(450)
            try { contentFocus.requestFocus() } catch (_: Exception) { }
        }
    }

    // Лаунчер на экране или нет. Пока открыто другое приложение, лаунчер приостановлен:
    // время простоя не считаем и после возврата начинаем отсчёт заново
    val lifecycleOwner = LocalLifecycleOwner.current
    var resumed by remember { mutableStateOf(true) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    lastInteraction[0] = System.currentTimeMillis()
                    resumed = true
                }
                Lifecycle.Event.ON_PAUSE -> resumed = false
                else -> { }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Живой виджет сети: замеры раз в секунду, только пока виджет нужен и лаунчер на экране
    LaunchedEffect(settings.netWidget, resumed, activeScreen) {
        if (!settings.netWidget || !resumed || activeScreen != Screen.HOME) return@LaunchedEffect
        val sampler = NetSampler()
        var tick = 0
        netInfo = withContext(Dispatchers.IO) { readNetInfo(context) }
        sampler.sample(netInfo.vpn)
        while (true) {
            delay(1000)
            if (tick % 5 == 4) netInfo = withContext(Dispatchers.IO) { readNetInfo(context) }
            tick++
            val r = withContext(Dispatchers.IO) { sampler.sample(netInfo.vpn) }
            if (r != null) {
                netDown = r.first
                netUp = r.second
                netHistory = (netHistory + r.first).takeLast(40)
            }
        }
    }

    // Заставка при бездействии (только пока лаунчер на экране)
    LaunchedEffect(settings.idle, activeScreen, resumed) {
        if (settings.idle == IdleMode.OFF || activeScreen == Screen.ZEN || !resumed) return@LaunchedEffect
        while (true) {
            delay(10_000L)
            val noDialogs = menuTargetApp == null && !showWeather && !showCityPicker &&
                !showNameDialog && !showHomeHint && !showPicker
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
        allApps = scanDeviceApps(context, DefaultAccent)
        isLoading = false
    }

    // Погода нужна виджету и фону «По погоде»; обновляем раз в 30 минут, при ошибке — через 2.
    // Ручное обновление (кнопка) работает всегда и сообщает результат.
    val needWeather = settings.weatherShow || settings.bgMode == BgMode.WEATHER
    LaunchedEffect(city, weatherTick, needWeather) {
        if (!needWeather && !manualRefresh) return@LaunchedEffect
        while (true) {
            weatherBusy = true
            try {
                val w = WeatherRepo.fetch(city)
                weather = w
                weatherFailed = false
                weatherError = false
                weatherUpdatedAt = System.currentTimeMillis()
                prefs.edit().putString("w_cache", w.toJson()).putLong("w_time", weatherUpdatedAt).apply()
                weatherBusy = false
                if (manualRefresh) {
                    manualRefresh = false
                    Toast.makeText(context, "Погода обновлена", Toast.LENGTH_SHORT).show()
                }
                if (!needWeather) return@LaunchedEffect
                delay(30 * 60 * 1000L)
            } catch (e: CancellationException) {
                weatherBusy = false
                throw e
            } catch (e: Exception) {
                weatherFailed = weather == null
                weatherError = true
                weatherBusy = false
                if (manualRefresh) {
                    manualRefresh = false
                    Toast.makeText(context, "Не удалось обновить погоду — проверьте сеть", Toast.LENGTH_LONG).show()
                }
                if (!needWeather) return@LaunchedEffect
                delay(2 * 60 * 1000L)
            }
        }
    }

    // Свои картинки: список файлов собираем вне главного потока
    LaunchedEffect(settings.bgFolder, settings.gifUri, settings.slideShuffle) {
        bgSources = withContext(Dispatchers.IO) {
            if (settings.bgFolder.isNotBlank()) {
                val l = listImages(settings.bgFolder).map { Uri.fromFile(it).toString() }
                if (settings.slideShuffle) l.shuffled() else l
            } else if (settings.gifUri.isNotBlank()) {
                listOf(settings.gifUri)
            } else {
                emptyList()
            }
        }
    }

    BackHandler(enabled = true) {
        if (activeScreen != Screen.HOME) activeScreen = Screen.HOME
    }

    val tmp = tempStr
    val weatherStatus = when {
        weatherBusy -> "Обновляется…"
        weatherError -> "Ошибка сети — повторю"
        weatherUpdatedAt > 0L -> "Обновлено " + SimpleDateFormat("HH:mm", Locale("ru")).format(Date(weatherUpdatedAt))
        else -> "Ещё не загружено"
    }
    val weatherLine = weather?.let { "${fmtTemp(it.temp, settings.fahrenheit)} · ${weatherText(it.code)} · ${it.city}" } ?: ""
    val bgSummary = when {
        settings.bgFolder.isNotBlank() -> "Папка: ${File(settings.bgFolder).name} (${bgSources.size})"
        settings.gifUri.isNotBlank() -> "Файл: ${Uri.parse(settings.gifUri).lastPathSegment ?: ""}"
        else -> "Не выбрано"
    }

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
                    // мышь — вспомогательное устройство: только сбрасывает заставку и счётчик бездействия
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
                bgSources = bgSources,
                slideMs = settings.slideInterval.seconds * 1000L,
                targetW = pxW,
                targetH = pxH,
                gifLoader = gifImageLoader,
                weather = weather
            )

            if (activeScreen == Screen.ZEN) {
                ScreensaverScreen(
                    mode = settings.saver,
                    timeStr = timeStr,
                    dateStr = dateStr,
                    weather = weather,
                    fahrenheit = settings.fahrenheit,
                    accent = accent,
                    skin = skin,
                    speed = animSpeed,
                    bgSources = bgSources,
                    targetW = pxW,
                    targetH = pxH,
                    loader = gifImageLoader
                ) { activeScreen = Screen.HOME }
            } else {
                @Composable
                fun WeatherSlot(compact: Boolean) {
                    WeatherWidget(
                        weather = weather,
                        failed = weatherFailed,
                        cityName = city.name,
                        accent = accent,
                        fahrenheit = settings.fahrenheit,
                        animated = settings.animations && settings.weatherAnimated,
                        speed = animSpeed,
                        compact = compact,
                        onClick = { if (weather != null) showWeather = true else showCityPicker = true }
                    )
                }

                @Composable
                fun NavSlot() {
                    NavBar(
                        skin = skin,
                        accent = accent,
                        current = activeScreen,
                        onHome = { activeScreen = Screen.HOME },
                        onApps = { activeScreen = Screen.ALL_APPS },
                        onSettings = { activeScreen = Screen.SETTINGS }
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(vertical = 22.dp)
                ) {
                    // ---- верхняя панель: часы | навигация | погода.
                    // Если места мало, погода сжимается, а при совсем узком экране навигация уходит строкой ниже:
                    // кнопки никогда не пропадают
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        val avail = maxWidth - SIDE * 2
                        val navW = navWidthEstimate(skin.nav).dp
                        val clockW = 230.dp
                        val fullW = if (settings.weatherShow) 240.dp else 0.dp
                        val compactW = if (settings.weatherShow) 150.dp else 0.dp
                        val compactWeather = settings.weatherShow && avail < clockW + navW + fullW + 24.dp
                        val weatherW = if (compactWeather) compactW else fullW
                        val inline = avail >= clockW + navW + weatherW + 24.dp
                        val greeting = if (settings.showGreeting) greetStr else ""

                        if (inline) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = SIDE),
                                verticalAlignment = Alignment.Top
                            ) {
                                ClockBlock(timeStr, dateStr, greeting, skin, accent, settings.animations)
                                Box(
                                    modifier = Modifier.weight(1f).padding(top = 12.dp, start = 12.dp, end = 12.dp),
                                    contentAlignment = Alignment.TopCenter
                                ) { NavSlot() }
                                if (settings.weatherShow) WeatherSlot(compactWeather)
                            }
                        } else {
                            Column(Modifier.fillMaxWidth().padding(horizontal = SIDE)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Top
                                ) {
                                    ClockBlock(timeStr, dateStr, greeting, skin, accent, settings.animations)
                                    if (settings.weatherShow) WeatherSlot(true)
                                }
                                Spacer(Modifier.height(8.dp))
                                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { NavSlot() }
                            }
                        }
                    }

                    // Раздел меняется плавно: старый гаснет, новый выезжает чуть снизу
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                    AnimatedContent(
                        targetState = activeScreen,
                        transitionSpec = {
                            (fadeIn(tween(260, delayMillis = 100)) +
                                slideInVertically(tween(260, delayMillis = 100)) { it / 16 }) togetherWith
                                fadeOut(tween(120))
                        },
                        label = "ScreenSwitch"
                    ) { screen ->
                    Column(Modifier.fillMaxSize()) {
                    when (screen) {
                        Screen.HOME -> {
                            val grid2 = skin.arrangement == HomeArrangement.GRID2
                            val current = focusedApp?.takeIf { it.packageName in pinned } ?: pinnedApps.firstOrNull()
                            Spacer(Modifier.weight(1f))

                            if (!grid2 && settings.showRecent && recentApps.isNotEmpty() && pinnedApps.isNotEmpty()) {
                                Text(
                                    skin.label("Недавние"),
                                    color = skin.faint,
                                    fontSize = 14.sp,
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

                            if (pinnedApps.isEmpty()) {
                                // ---- пустая главная: приложения добавляются из раздела «Приложения»
                                Column(Modifier.padding(horizontal = SIDE)) {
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
                                        SkinButton("Открыть «Приложения»", accent, focusRequester = contentFocus) {
                                            activeScreen = Screen.ALL_APPS
                                        }
                                    }
                                    Spacer(Modifier.height(24.dp))
                                }
                            } else {
                                Column(Modifier.padding(horizontal = SIDE)) {
                                    Text(
                                        skin.label(if (current?.isSystemApp == true) "Системное приложение" else "Приложение"),
                                        color = accent,
                                        fontSize = 14.sp,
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
                                    if (settings.showHint && !grid2) {
                                        Text(
                                            "ОК — запуск  ·  удерживайте ОК (или MENU) — меню приложения",
                                            color = skin.faint,
                                            fontSize = 15.sp
                                        )
                                    }
                                }

                                if (grid2) {
                                    // Две строки плиток (стиль Xbox / Метро)
                                    val tileH = settings.tileSize.widthDp.dp * 9 / 16
                                    LazyHorizontalGrid(
                                        rows = GridCells.Fixed(2),
                                        modifier = Modifier.fillMaxWidth().height(tileH * 2 + 22.dp + 32.dp),
                                        contentPadding = PaddingValues(start = SIDE, end = SIDE, top = 16.dp, bottom = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(22.dp),
                                        verticalArrangement = Arrangement.spacedBy(22.dp)
                                    ) {
                                        gridItems(pinnedApps, key = { it.packageName }) { app ->
                                            AppTile(
                                                app = app,
                                                st = settings,
                                                skin = skin,
                                                tileAccent = resolveAccent(settings.accent, skin, app.dominantColor),
                                                focusRequester = if (app.packageName == pinnedApps.first().packageName) contentFocus else null,
                                                onFocused = {
                                                    focusedApp = app
                                                    if (settings.focusSound) audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK)
                                                },
                                                onClick = { launchApp(app) },
                                                onLongClick = { menuFromHome = true; menuTargetApp = app }
                                            )
                                        }
                                    }
                                } else if (isLoading) {
                                    Box(Modifier.padding(horizontal = SIDE, vertical = 24.dp)) {
                                        CircularProgressIndicator(color = accent)
                                    }
                                } else {
                                    // Ряд на всю ширину: плитки уходят под край экрана, а не обрезаются на отступе.
                                    // Вертикальный запас больше увеличения и тени — ничего не режется.
                                    LazyRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(22.dp),
                                        contentPadding = PaddingValues(start = SIDE, end = SIDE, top = 24.dp, bottom = 24.dp)
                                    ) {
                                        items(pinnedApps, key = { it.packageName }) { app ->
                                            AppTile(
                                                app = app,
                                                st = settings,
                                                skin = skin,
                                                tileAccent = resolveAccent(settings.accent, skin, app.dominantColor),
                                                focusRequester = if (app.packageName == pinnedApps.first().packageName) contentFocus else null,
                                                onFocused = {
                                                    focusedApp = app
                                                    if (settings.focusSound) audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK)
                                                },
                                                onClick = { launchApp(app) },
                                                onLongClick = { menuFromHome = true; menuTargetApp = app }
                                            )
                                        }
                                    }
                                }
                            }

                            // ---- строка системных показателей
                            val statusItems = buildList {
                                if (settings.showRam) add("ОЗУ" to ramStr)
                                if (settings.showDisk) add("Диск" to storageStr)
                                if (settings.showTemp && tmp != null) add("Темп." to tmp)
                                if (settings.showNet && !settings.netWidget) add("Сеть" to netStr)
                                if (settings.showUptime) add("Работает" to uptimeStr)
                            }
                            if (statusItems.isNotEmpty() || settings.netWidget) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = SIDE),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    statusItems.forEachIndexed { i, item ->
                                        if (i > 0) StatusDivider(skin)
                                        StatusItem(item.first, item.second, skin)
                                    }
                                    Spacer(Modifier.weight(1f))
                                    if (settings.netWidget) {
                                        NetWidget(netInfo, netDown, netUp, netHistory, skin, accent)
                                    }
                                }
                            }
                        }

                        Screen.ALL_APPS -> {
                            Spacer(Modifier.height(18.dp))
                            Column(Modifier.fillMaxWidth().padding(horizontal = SIDE)) {
                                Text(
                                    skin.title("Все приложения (${allApps.size})"),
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
                                // Ячейка равна ширине плитки, лишнее место делится по краям:
                                // плитки стоят близко друг к другу и группа центрируется
                                columns = GridCells.FixedSize(
                                    (if (skin.tileKind == TileKind.SQUARE) settings.tileSize.widthDp * 0.75f
                                    else settings.tileSize.widthDp.toFloat()).dp
                                ),
                                modifier = Modifier.fillMaxWidth().weight(1f),
                                contentPadding = PaddingValues(start = SIDE, end = SIDE, top = 40.dp, bottom = 40.dp),
                                horizontalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterHorizontally),
                                verticalArrangement = Arrangement.spacedBy(20.dp)
                            ) {
                                gridItems(allApps, key = { it.packageName }) { app ->
                                    AppTile(
                                        app = app,
                                        st = settings,
                                        skin = skin,
                                        tileAccent = resolveAccent(settings.accent, skin, app.dominantColor),
                                        pinned = app.packageName in pinned,
                                        focusRequester = if (app.packageName == allApps.first().packageName) contentFocus else null,
                                        onFocused = { focusedApp = app },
                                        onClick = { launchApp(app) },
                                        onLongClick = { menuFromHome = false; menuTargetApp = app }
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
                                bgSummary = bgSummary,
                                pxWidth = pxW,
                                pxHeight = pxH,
                                designWidthDp = designW.toInt(),
                                tempNow = tmp,
                                isDefaultHome = isHome,
                                cleaning = cleaning,
                                weatherStatus = weatherStatus,
                                weatherBusy = weatherBusy,
                                firstFocus = contentFocus,
                                onPickBackground = { openPicker() },
                                onClearBackground = {
                                    settings.update {
                                        bgFolder = ""
                                        gifUri = ""
                                        if (bgMode == BgMode.CUSTOM) bgMode = BgMode.SKIN
                                    }
                                },
                                onPickCity = { showCityPicker = true },
                                onRefreshWeather = { manualRefresh = true; weatherTick++ },
                                onShowSaver = { activeScreen = Screen.ZEN },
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
                    }
                }
            }

            // ---------------- модальные окна
            menuTargetApp?.let { app ->
                val isPinned = app.packageName in pinned
                AppOptionsModal(
                    app = app,
                    accent = resolveAccent(settings.accent, skin, app.dominantColor),
                    pinned = isPinned,
                    onHome = menuFromHome && isPinned,
                    onTogglePin = {
                        togglePin(app.packageName)
                        if (focusedApp?.packageName == app.packageName) focusedApp = null
                        menuTargetApp = null
                    },
                    onMoveToFront = {
                        savePinnedList(listOf(app.packageName) + pinned.filter { it != app.packageName })
                        menuTargetApp = null
                    },
                    // Сдвиг не закрывает окно — можно нажимать несколько раз подряд
                    onMoveLeft = { savePinnedList(moveInOrder(pinned, emptySet(), app.packageName, -1)) },
                    onMoveRight = { savePinnedList(moveInOrder(pinned, emptySet(), app.packageName, 1)) },
                    onDetails = {
                        openAppDetails(context, app.packageName)
                        menuTargetApp = null
                    },
                    onUninstall = {
                        uninstallApp(context, app.packageName)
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
                    onRefresh = { manualRefresh = true; weatherTick++ },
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

            if (showPicker) {
                FilePickerDialog(
                    accent = accent,
                    roots = remember { storageRoots(context) },
                    onPickFile = { f ->
                        settings.update {
                            gifUri = Uri.fromFile(f).toString()
                            bgFolder = ""
                            bgMode = BgMode.CUSTOM
                        }
                        showPicker = false
                    },
                    onPickFolder = { f ->
                        settings.update {
                            bgFolder = f.absolutePath
                            gifUri = ""
                            bgMode = BgMode.CUSTOM
                        }
                        showPicker = false
                    },
                    onDismiss = { showPicker = false }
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
