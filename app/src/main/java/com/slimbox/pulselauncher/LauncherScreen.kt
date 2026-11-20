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
import androidx.compose.foundation.focusGroup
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
import androidx.compose.ui.focus.focusProperties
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
import kotlinx.coroutines.Job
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
    var settingsOpen by remember { mutableStateOf(false) }
    val lastInteraction = remember { LongArray(1) { System.currentTimeMillis() } }
    // Отдельные requesters: HOME и ALL_APPS могут одновременно существовать
    // внутри AnimatedContent во время перехода между разделами.
    val contentFocus = remember { FocusRequester() }
    val allAppsFocus = remember { FocusRequester() }
    val previewFocus = remember { FocusRequester() }
    val settingsFocus = remember { FocusRequester() }
    // Отдельные постоянные цели фокуса верхней панели Android TV.
    val navHomeFocus = remember { FocusRequester() }
    val navAppsFocus = remember { FocusRequester() }
    val navSettingsFocus = remember { FocusRequester() }
    // Фокус восстанавливается только после системного возврата/внутренней кнопки,
    // но не после перехода по самой верхней панели.
    var restoreContentFocus by remember { mutableStateOf(false) }

    var allApps by remember { mutableStateOf<List<InstalledApp>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var resumed by remember { mutableStateOf(true) }
    var reloadTick by remember { mutableIntStateOf(0) }
    var focusedApp by remember { mutableStateOf<InstalledApp?>(null) }
    var menuTargetApp by remember { mutableStateOf<InstalledApp?>(null) }
    var menuFromHome by remember { mutableStateOf(false) }
    var previewSettingsTarget by remember { mutableStateOf<InstalledApp?>(null) }
    var previewMode by remember { mutableStateOf(PreviewMode.AUTO) }
    var previewItems by remember { mutableStateOf<List<AppPreviewItem>>(emptyList()) }
    var selectedPreview by remember { mutableStateOf<AppPreviewItem?>(null) }
    var previewLoading by remember { mutableStateOf(false) }
    var previewMessage by remember { mutableStateOf("") }
    var previewRefreshTick by remember { mutableIntStateOf(0) }
    var tvListingsGranted by remember { mutableStateOf(hasTvListingsPermission(context)) }
    var recents by remember { mutableStateOf(loadRecents(prefs)) }

    // Главная: только то, что пользователь добавил сам (по умолчанию пусто)
    var pinned by remember { mutableStateOf(loadPinned(prefs)) }

    // Свои фоновые картинки
    var bgSources by remember { mutableStateOf<List<String>>(emptyList()) }
    var showPicker by remember { mutableStateOf(false) }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) { }
            settings.update { videoUri = uri.toString(); bgFolder = ""; gifUri = ""; bgMode = BgMode.CUSTOM }
            Toast.makeText(context, "Видео установлено как фон", Toast.LENGTH_SHORT).show()
        }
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
    var netInfo by remember { mutableStateOf(NetInfo("…", false)) }
    var netDown by remember { mutableStateOf(0f) }
    var netUp by remember { mutableStateOf(0f) }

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
    var showTokenDialog by remember { mutableStateOf(false) }
    var updateUi by remember { mutableStateOf<UpdateUi>(UpdateUi.Hidden) }
    var updateJob by remember { mutableStateOf<Job?>(null) }
    var updateAvailable by remember { mutableStateOf<UpdateInfo?>(null) }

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
    val reeloNativeApp = remember(allApps) { allApps.firstOrNull { it.packageName == REELO_NATIVE_PACKAGE } }
    val homePreviewApp = if (settings.shell == Shell.REELO_CINEMA) {
        reeloNativeApp
    } else {
        focusedApp?.takeIf { it.packageName in pinned } ?: pinnedApps.firstOrNull()
    }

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
    val tvListingsPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        tvListingsGranted = granted
        previewRefreshTick++
        if (!granted) {
            Toast.makeText(context, "Доступ к рекомендациям не разрешён", Toast.LENGTH_SHORT).show()
        }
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

    // ---------------- обновление лаунчера
    val versionLabel = remember { "v${Updater.installedVersionName(context)} (сборка ${Updater.installedBuild(context)})" }

    fun checkForUpdate() {
        updateJob?.cancel()
        updateUi = UpdateUi.Checking
        updateJob = scope.launch {
            try {
                val info = Updater.fetchLatest(settings.updateToken, Updater.isDevelopmentBuild(context))
                val newer = Updater.isNewer(context, info)
                updateAvailable = if (newer) info else null
                updateUi = if (newer) UpdateUi.Available(info) else UpdateUi.UpToDate(Updater.installedBuild(context))
            } catch (e: CancellationException) {
                throw e
            } catch (e: UpdateException) {
                updateUi = UpdateUi.Error(e.message ?: "Ошибка обновления")
            } catch (e: Exception) {
                updateUi = UpdateUi.Error("Нет сети или GitHub недоступен")
            }
        }
    }

    fun downloadAndInstall(info: UpdateInfo) {
        if (!Updater.canInstall(context)) {
            updateUi = UpdateUi.NeedPermission(info)
            return
        }
        updateJob?.cancel()
        updateUi = UpdateUi.Downloading(0)
        updateJob = scope.launch {
            try {
                val file = Updater.download(context, info, settings.updateToken) { p ->
                    withContext(Dispatchers.Main.immediate) { updateUi = UpdateUi.Downloading(p) }
                }
                updateUi = UpdateUi.Installing
                withContext(Dispatchers.IO) { Updater.install(context, file) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: UpdateException) {
                updateUi = UpdateUi.Error(e.message ?: "Ошибка обновления")
            } catch (e: Exception) {
                updateUi = UpdateUi.Error("Не удалось скачать или установить: ${e.message ?: "ошибка"}")
            }
        }
    }

    // ---------------- эффекты
    LaunchedEffect(homeTick) {
        if (homeTick > 0) {
            val wasAlreadyHome = activeScreen == Screen.HOME
            restoreContentFocus = true
            activeScreen = Screen.HOME
            settingsOpen = false
            menuTargetApp = null
            previewSettingsTarget = null
            showWeather = false
            showCityPicker = false
            showNameDialog = false
            showHomeHint = false
            showPicker = false
            showTokenDialog = false
            updateJob?.cancel()
            updateUi = UpdateUi.Hidden

            // Повторный HOME не перезапрашивает рекомендации и постеры.
            // Если мы уже на главной, достаточно вернуть фокус; при переходе
            // с другого экрана его восстановит отдельный эффект activeScreen.
            if (wasAlreadyHome) {
                delay(80)
                try { contentFocus.requestFocus() } catch (_: Exception) { }
            }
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

    // Системные показатели читаем на IO: особенно температура CPU обращается к /sys.
    // Файловые операции не должны задерживать главный поток и DPAD.
    LaunchedEffect(resumed) {
        if (!resumed) return@LaunchedEffect
        while (true) {
            val metrics = withContext(Dispatchers.IO) {
                listOf(
                    readRamUsage(context),
                    readFreeStorage(),
                    readCpuTempC()?.let { "$it°C" } ?: "",
                    readNetworkLabel(context),
                    readUptime()
                )
            }
            ramStr = metrics[0]
            storageStr = metrics[1]
            tempStr = metrics[2].takeIf { it.isNotBlank() }
            netStr = metrics[3]
            uptimeStr = metrics[4]
            delay(10_000L)
        }
    }

    // При смене раздела: проверяем «главный лаунчер», сбрасываем выделение и ставим фокус пульта
    LaunchedEffect(activeScreen) {
        isHome = isDefaultHome(context)
        lastInteraction[0] = System.currentTimeMillis()
        // Не сбрасываем focusedApp: при возврате на HOME фокус и превью
        // должны вернуться к последнему выбранному избранному приложению.
    }
    // Первичный фокус ставится один раз. Позже верхняя панель не должна
    // терять его из-за повторных загрузок приложений или рекомендаций.
    LaunchedEffect(Unit) {
        delay(250)
        try { contentFocus.requestFocus() } catch (_: Exception) { }
    }

    // Возвращаем фокус в контент только после Back/HOME или кнопки внутри экрана.
    // Обычные переходы по NavBar сохраняют фокус на выбранной кнопке панели.
    LaunchedEffect(activeScreen, resumed, restoreContentFocus) {
        if (!resumed || !restoreContentFocus) return@LaunchedEffect
        val destination = activeScreen
        delay(320)
        if (activeScreen == destination && restoreContentFocus) {
            try {
                when (destination) {
                    Screen.HOME -> contentFocus.requestFocus()
                    // LazyVerticalGrid восстанавливает последнюю видимую позицию сам.
                    // Не вызываем requester первой ячейки: она может быть вне композиции.
                    Screen.SETTINGS, Screen.ZEN -> Unit
                }
            } catch (_: Exception) { }
            restoreContentFocus = false
        }
    }

    // Для каждого выбранного приложения сохраняется собственный режим превью.
    LaunchedEffect(homePreviewApp?.packageName, settings.shell) {
        selectedPreview = null
        previewMode = if (settings.shell == Shell.REELO_CINEMA) {
            PreviewMode.AUTO
        } else {
            homePreviewApp?.let { loadPreviewMode(prefs, it.packageName) } ?: PreviewMode.AUTO
        }
    }

    // Превью обновляется только при смене выбранного приложения или возврате на главный экран.
    // Запросы к TV Provider выполняются в IO и отменяются при быстром перемещении по плиткам.
    LaunchedEffect(homePreviewApp?.packageName, previewMode, tvListingsGranted, activeScreen, resumed, previewRefreshTick) {
        if (activeScreen != Screen.HOME || !resumed || homePreviewApp == null || previewMode == PreviewMode.OFF) {
            previewItems = emptyList()
            previewLoading = false
            previewMessage = ""
            return@LaunchedEffect
        }
        if (Build.VERSION.SDK_INT < 26) {
            previewItems = emptyList()
            previewLoading = false
            previewMessage = "Карточки Android TV поддерживаются начиная с Android 8.0"
            return@LaunchedEffect
        }
        if (!tvListingsGranted) {
            previewItems = emptyList()
            previewLoading = false
            previewMessage = "Удержи ОК на приложении и выбери «Настроить превью», чтобы включить рекомендации"
            return@LaunchedEffect
        }
        // Быстрое перемещение фокуса не должно запускать цепочку запросов к TV Provider.
        // Загружаем карточки только после короткой паузы на выбранном приложении.
        delay(250)
        previewItems = emptyList()
        previewLoading = true
        previewMessage = ""
        try {
            val items = loadAppPreviews(context, homePreviewApp.packageName, previewMode)
            previewItems = items
            previewMessage = if (items.isEmpty()) "Это приложение не публикует карточки для главного экрана" else ""
            // Не держим полку рекомендаций в состоянии загрузки, пока ищутся постеры.
            previewLoading = false
            if (settings.shell == Shell.REELO_CINEMA && items.isNotEmpty()) {
                val posters = resolveCinemetaPosters(items, prefs)
                if (posters.isNotEmpty()) {
                    val enrichedItems = items.map { item ->
                        posters[item.title]?.let { item.copy(posterUri = it) } ?: item
                    }
                    previewItems = enrichedItems
                    selectedPreview?.let { selected ->
                        selectedPreview = enrichedItems.firstOrNull { it.title == selected.title }
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            previewMessage = "Не удалось получить рекомендации приложения"
        } finally {
            previewLoading = false
        }
    }

    // Лаунчер на экране или нет. Пока открыто другое приложение, лаунчер приостановлен:
    // время простоя не считаем и после возврата начинаем отсчёт заново
    val lifecycleOwner = LocalLifecycleOwner.current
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

    // Сеть в строке показателей: тип, значок VPN и (если включено) скорость сейчас.
    // Замеры раз в секунду, только пока пункт виден и лаунчер на экране
    LaunchedEffect(settings.showNet, settings.netWidget, resumed, activeScreen) {
        if (!settings.showNet || !resumed || activeScreen != Screen.HOME) return@LaunchedEffect
        val sampler = NetSampler()
        var tick = 0
        netInfo = withContext(Dispatchers.IO) { readNetInfo(context) }
        if (settings.netWidget) sampler.sample()
        while (true) {
            delay(1000)
            if (tick % 5 == 4) netInfo = withContext(Dispatchers.IO) { readNetInfo(context) }
            tick++
            if (settings.netWidget) {
                val r = withContext(Dispatchers.IO) { sampler.sample() }
                if (r != null) {
                    netDown = r.first
                    netUp = r.second
                }
            }
        }
    }

    // Заставка при бездействии (только пока лаунчер на экране)
    LaunchedEffect(settings.idle, activeScreen, resumed) {
        if (settings.idle == IdleMode.OFF || activeScreen == Screen.ZEN || !resumed) return@LaunchedEffect
        while (true) {
            delay(10_000L)
            val noDialogs = menuTargetApp == null && previewSettingsTarget == null && !showWeather && !showCityPicker &&
                !showNameDialog && !showHomeHint && !showPicker && !showTokenDialog && updateUi is UpdateUi.Hidden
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

    // Раз в 6 часов тихо проверяем, нет ли новой сборки, и подсказываем в настройках
    LaunchedEffect(Unit) {
        delay(8000)
        val last = prefs.getLong("upd_check", 0L)
        if (System.currentTimeMillis() - last > 6 * 60 * 60 * 1000L) {
            try {
                val info = Updater.fetchLatest(settings.updateToken, Updater.isDevelopmentBuild(context))
                prefs.edit().putLong("upd_check", System.currentTimeMillis()).apply()
                if (Updater.isNewer(context, info)) {
                    updateAvailable = info
                    Toast.makeText(context, "Доступно обновление лаунчера — Настройки → Система", Toast.LENGTH_LONG).show()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // тихая проверка: без сети или без токена просто ничего не показываем
            }
        }
    }

    BackHandler(enabled = true) {
        when {
            showHomeHint -> showHomeHint = false
            showTokenDialog -> showTokenDialog = false
            updateUi !is UpdateUi.Hidden -> {
                updateJob?.cancel()
                updateUi = UpdateUi.Hidden
            }
            showNameDialog -> showNameDialog = false
            showPicker -> showPicker = false
            showCityPicker -> showCityPicker = false
            showWeather -> showWeather = false
            previewSettingsTarget != null -> previewSettingsTarget = null
            menuTargetApp != null -> menuTargetApp = null
            settingsOpen -> settingsOpen = false
            activeScreen != Screen.HOME -> {
                restoreContentFocus = true
                activeScreen = Screen.HOME
            }
            else -> {
                // Back на корневом экране лаунчера не должен закрывать Activity.
                lastInteraction[0] = System.currentTimeMillis()
                try { contentFocus.requestFocus() } catch (_: Exception) { }
            }
        }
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
            // Пока заставка открыта, фоновая сцена лаунчера скрыта полностью.
            // Раньше обе сцены продолжали анимироваться одновременно под заставкой.
            if (activeScreen != Screen.ZEN) {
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
                    videoUri = settings.videoUri,
                    weather = weather
                )
            }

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
                        current = if (settingsOpen) Screen.SETTINGS else activeScreen,
                        onHome = { activeScreen = Screen.HOME },
                        onApps = { activeScreen = Screen.ALL_APPS },
                        onSettings = { settingsOpen = true },
                        homeFocusRequester = navHomeFocus,
                        appsFocusRequester = navAppsFocus,
                        settingsFocusRequester = navSettingsFocus,
                        downFocusRequester = when {
                            settingsOpen -> settingsFocus
                            activeScreen == Screen.HOME -> contentFocus
                            activeScreen == Screen.ALL_APPS -> null
                            else -> null
                        }
                    )
                }

                @Composable
                fun SettingsOverlay() {
                    LaunchedEffect(Unit) {
                        delay(80)
                        try { settingsFocus.requestFocus() } catch (_: Exception) { }
                    }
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
                                updateStatus = updateAvailable?.let { "Доступна сборка ${it.build}" } ?: "Проверить",
                                updateAvailable = updateAvailable != null,
                                versionLabel = versionLabel,
                                updateTokenSet = settings.updateToken.isNotBlank(),
                                firstFocus = settingsFocus,
                                onPickBackground = { openPicker() },
                                onPickVideo = { videoPicker.launch(arrayOf("video/*")) },
                                onClearBackground = {
                                    settings.update {
                                        bgFolder = ""
                                        gifUri = ""
                                        videoUri = ""
                                        if (bgMode == BgMode.CUSTOM) bgMode = BgMode.SKIN
                                    }
                                },
                                onPickCity = { showCityPicker = true },
                                onRefreshWeather = { manualRefresh = true; weatherTick++ },
                                onShowSaver = { settingsOpen = false; activeScreen = Screen.ZEN },
                                onCheckUpdate = { checkForUpdate() },
                                onEditUpdateToken = { showTokenDialog = true },
                                onSetHome = {
                                    if (!requestDefaultHome(context)) showHomeHint = true
                                },
                                onCleanRam = { cleanRam() },
                                onOpenAndroidSettings = { openSystemSettings(context) },
                                onEditName = { showNameDialog = true },
                                onReset = { settings = LauncherSettings.reset(prefs) },
                                onDismiss = { settingsOpen = false },
                                modifier = Modifier.fillMaxSize()
                            )
                }

                Column(
                    modifier = Modifier.fillMaxSize()
                        .focusProperties { canFocus = !settingsOpen }
                        .then(if (settings.shell == Shell.REELO_CINEMA) Modifier else Modifier.padding(vertical = 22.dp))
                ) {
                    // ---- верхняя панель: часы Reelo встроены в полноэкранную сцену
                    if (settings.shell != Shell.REELO_CINEMA) TopHeader(
                        skin = skin,
                        accent = accent,
                        timeStr = timeStr,
                        dateStr = dateStr,
                        greeting = if (settings.showGreeting) greetStr else "",
                        animated = settings.animations,
                        weatherShow = settings.weatherShow,
                        weatherSlot = { compact -> WeatherSlot(compact) },
                        navSlot = { NavSlot() }
                    )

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
                            // строка показателей: ОЗУ, диск, температура, сеть (скорость и значок VPN), время работы
                            val statusRow: @Composable () -> Unit = {
                                val items = buildList<@Composable () -> Unit> {
                                    if (settings.showRam) add { StatusItem("ОЗУ", ramStr, skin) }
                                    if (settings.showDisk) add { StatusItem("Диск", storageStr, skin) }
                                    if (settings.showTemp && tmp != null) add { StatusItem("Темп.", tmp, skin) }
                                    if (settings.showNet) {
                                        add { NetStatusItem(netInfo, netDown, netUp, settings.netWidget, skin, accent) }
                                    }
                                    if (settings.showUptime) add { StatusItem("Работает", uptimeStr, skin) }
                                }
                                if (items.isNotEmpty()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = SIDE),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        items.forEachIndexed { i, item ->
                                            if (i > 0) StatusDivider(skin)
                                            item()
                                        }
                                    }
                                }
                            }
                            // раскладка главного экрана зависит от оболочки
                            HomeContent(
                                HomeCtx(
                                    skin = skin,
                                    st = settings,
                                    accent = accent,
                                    apps = pinnedApps,
                                    focused = homePreviewApp,
                                    contentFocus = contentFocus,
                                    previewFocusRequester = previewFocus,
                                    navHomeFocus = navHomeFocus,
                                    isLoading = isLoading,
                                    recents = recentApps,
                                    previewItems = previewItems,
                                    selectedPreview = selectedPreview,
                                    onPreviewFocused = { selectedPreview = it },
                                    previewMode = previewMode,
                                    previewLoading = previewLoading,
                                    previewMessage = previewMessage,
                                    onPreviewClick = { launchPreviewItem(context, it) },
                                    onFocused = { app ->
                                        focusedApp = app
                                        if (settings.focusSound) audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK)
                                    },
                                    onLaunch = { launchApp(it) },
                                    reeloNativeInstalled = allApps.any { it.packageName == REELO_NATIVE_PACKAGE },
                                    tvListingsGranted = tvListingsGranted,
                                    onRequestTvListingsPermission = {
                                        try {
                                            tvListingsPermissionLauncher.launch("android.permission.READ_TV_LISTINGS")
                                        } catch (_: Exception) {
                                            Toast.makeText(context, "Запрос разрешения недоступен", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    onOpenReelo = {
                                        val nativeIntent = context.packageManager.getLaunchIntentForPackage(REELO_NATIVE_PACKAGE)
                                        try {
                                            if (nativeIntent != null) {
                                                context.startActivity(nativeIntent)
                                            } else {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://reelo.one")))
                                            }
                                        } catch (_: Exception) {
                                            Toast.makeText(context, "Не удалось открыть Reelo", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    onMenu = { menuFromHome = true; menuTargetApp = it },
                                    openApps = { restoreContentFocus = false; activeScreen = Screen.ALL_APPS },
                                    statusRow = statusRow,
                                    timeStr = timeStr,
                                    dateStr = dateStr,
                                    greeting = greetStr,
                                    onOpenSettings = { settingsOpen = true },
                                    weatherSlot = { WeatherSlot(compact = true) }
                                )
                            )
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
                                columns = GridCells.FixedSize(if (skin.shell == Shell.REELO_CINEMA) tileDims(settings, TileKind.WIDE).first + 24.dp else tileDims(settings, skin.tileKind).first),
                                modifier = Modifier.fillMaxWidth().weight(1f).focusGroup(),
                                contentPadding = PaddingValues(start = SIDE, end = SIDE, top = 36.dp, bottom = 124.dp),
                                horizontalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterHorizontally),
                                verticalArrangement = Arrangement.spacedBy(26.dp)
                            ) {
                                gridItems(allApps, key = { it.packageName }) { app ->
                                    Box(
                                        Modifier.padding(
                                            horizontal = if (skin.shell == Shell.REELO_CINEMA) 8.dp else 0.dp,
                                            vertical = if (skin.shell == Shell.REELO_CINEMA) 14.dp else 0.dp
                                        )
                                    ) {
                                    AppTile(
                                        app = app,
                                        st = settings,
                                        skin = skin,
                                        kind = if (skin.shell == Shell.REELO_CINEMA) TileKind.WIDE else skin.tileKind,
                                        sizeOverride = null,
                                        tileAccent = resolveAccent(settings.accent, skin, app.dominantColor),
                                        pinned = app.packageName in pinned,
                                        focusRequester = if (allApps.isNotEmpty() && app.packageName == allApps.first().packageName) allAppsFocus else null,
                                        // focusedApp используется на главном экране, но не в сетке приложений.
                                        // Не заставляем весь экран пересобираться при каждом шаге DPAD.
                                        onFocused = {},

                                        onClick = { launchApp(app) },
                                        onLongClick = { menuFromHome = false; menuTargetApp = app },
                                        // LazyVerticalGrid прокручивает фокусируемую ячейку сама.
                                        // Второй bringIntoViewRequester создавал конкурирующие scroll-запросы.
                                        bringIntoViewOnFocus = false
                                    )
                                    }
                                }
                            }
                        }

                        Screen.SETTINGS -> { }

                        Screen.ZEN -> { }
                    }
                    }
                    }
                    }
                }
                if (settingsOpen && activeScreen != Screen.ZEN) SettingsOverlay()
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
                    onPreviewSettings = {
                        if (homePreviewApp?.packageName == app.packageName) {
                            previewMode = loadPreviewMode(prefs, app.packageName)
                        }
                        previewSettingsTarget = app
                        menuTargetApp = null
                    },
                    onDismiss = { menuTargetApp = null }
                )
            }

            previewSettingsTarget?.let { app ->
                AppPreviewSettingsModal(
                    app = app,
                    accent = resolveAccent(settings.accent, skin, app.dominantColor),
                    selected = previewMode.takeIf { homePreviewApp?.packageName == app.packageName }
                        ?: loadPreviewMode(prefs, app.packageName),
                    permissionGranted = tvListingsGranted,
                    supported = Build.VERSION.SDK_INT >= 26,
                    onRequestPermission = {
                        try {
                            tvListingsPermissionLauncher.launch("android.permission.READ_TV_LISTINGS")
                        } catch (_: Exception) {
                            Toast.makeText(context, "На этом устройстве запрос разрешения недоступен", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onSelect = { mode ->
                        savePreviewMode(prefs, app.packageName, mode)
                        if (homePreviewApp?.packageName == app.packageName) previewMode = mode
                        previewSettingsTarget = null
                        previewRefreshTick++
                        if (mode != PreviewMode.OFF && Build.VERSION.SDK_INT >= 26 && !tvListingsGranted) {
                            try { tvListingsPermissionLauncher.launch("android.permission.READ_TV_LISTINGS") } catch (_: Exception) { }
                        }
                    },
                    onDismiss = { previewSettingsTarget = null }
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

            if (updateUi !is UpdateUi.Hidden) {
                UpdateDialog(
                    state = updateUi,
                    versionLabel = versionLabel,
                    accent = accent,
                    onInstall = { downloadAndInstall(it) },
                    onCheck = { checkForUpdate() },
                    onOpenPermission = {
                        if (!Updater.openInstallPermission(context)) {
                            Toast.makeText(context, "На этой прошивке нет такого экрана — используйте команду ADB", Toast.LENGTH_LONG).show()
                        }
                    },
                    onCancel = {
                        updateJob?.cancel()
                        updateUi = UpdateUi.Hidden
                    },
                    onDismiss = {
                        updateJob?.cancel()
                        updateUi = UpdateUi.Hidden
                    }
                )
            }

            if (showTokenDialog) {
                TextInputDialog(
                    title = "Токен GitHub (только чтение)",
                    initial = settings.updateToken,
                    accent = accent,
                    onConfirm = { token ->
                        settings.update { updateToken = token }
                        showTokenDialog = false
                    },
                    onDismiss = { showTokenDialog = false }
                )
            }

            if (showHomeHint) {
                InfoDialog(
                    title = "Сделать лаунчер главным",
                    text = "На этой прошивке нет системного выбора домашнего приложения. " +
                        "Подключите приставку по ADB и выполните команду:\n\n${adbSetHomeCommand(context)}\n\n" +
                        "Либо нажмите кнопку Home: если система предложит выбрать лаунчер, выберите этот и «Всегда».",
                    accent = accent,
                    onDismiss = { showHomeHint = false }
                )
            }
        }
    }
}
