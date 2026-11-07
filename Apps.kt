package com.slimbox.pulselauncher

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.net.VpnService
import android.net.wifi.WifiManager
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import android.provider.Settings
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.palette.graphics.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Collections
import java.util.Locale

const val APP_VERSION = "2.2.0"

// ============================================================ настройки

enum class TileSize(val label: String, val widthDp: Int) {
    S("Малые", 168), M("Средние", 200), L("Крупные", 236)
}

enum class TileStyle(val label: String) { BANNER("Баннеры"), ICON("Иконки") }

enum class TileCorner(val label: String, val dp: Int) {
    SHARP("Острые", 8), SOFT("Мягкие", 16), ROUND("Круглые", 26)
}

enum class FocusScale(val label: String, val value: Float) {
    NONE("Без увеличения", 1f), LIGHT("Лёгкое", 1.05f), STRONG("Сильное", 1.12f)
}

enum class AnimSpeed(val label: String, val factor: Float) {
    SLOW("Медленно", 0.6f), NORMAL("Обычно", 1f), FAST("Быстро", 1.6f)
}

enum class UiScale(val label: String, val widthDp: Int) {
    AUTO("Авто", 0),
    BIG("Крупный · 960 dp", 960),
    STD("4K 55″ · 1280 dp", 1280),
    COMPACT("Компактный · 1600 dp", 1600),
    SMALL("Мелкий · 1920 dp", 1920)
}

enum class LauncherTheme(val label: String) {
    AURORA("Северное сияние"),
    DUSK("Сумерки"),
    OCEAN("Океан"),
    WEATHER("По погоде"),
    MIDNIGHT("Полночь (экономия)"),
    CUSTOM_GIF("Свой GIF")
}

enum class DimLevel(val label: String, val alpha: Float) {
    NONE("Нет", 0f), LOW("Слабое", 0.15f), MID("Среднее", 0.3f), HIGH("Сильное", 0.45f)
}

enum class IdleMode(val label: String, val minutes: Int) {
    OFF("Выключена", 0), M5("5 мин", 5), M10("10 мин", 10), M30("30 мин", 30)
}

enum class Accent(val label: String, val color: Color?) {
    APP("По иконке приложения", null),
    EMERALD("Изумруд", Color(0xFF10B981)),
    SKY("Небо", Color(0xFF38BDF8)),
    VIOLET("Фиолет", Color(0xFFA78BFA)),
    AMBER("Янтарь", Color(0xFFF59E0B)),
    ROSE("Роза", Color(0xFFFB7185))
}

inline fun <reified T : Enum<T>> T.next(): T {
    val all = enumValues<T>()
    return all[(ordinal + 1) % all.size]
}

/** Все настройки лаунчера. Ключи с префиксом s_ (кроме gif_uri). Сброс = удалить ключи и создать заново. */
class LauncherSettings(private val prefs: SharedPreferences) {

    private inline fun <reified T : Enum<T>> load(key: String, def: T): T {
        val n = prefs.getString(key, null)
        return enumValues<T>().firstOrNull { it.name == n } ?: def
    }

    // плитки
    var tileSize by mutableStateOf(load("s_tile_size", TileSize.M))
    var tileStyle by mutableStateOf(load("s_tile_style", TileStyle.BANNER))
    var tileLabels by mutableStateOf(prefs.getBoolean("s_tile_labels", true))
    var tileCorner by mutableStateOf(load("s_tile_corner", TileCorner.SOFT))
    var focusScale by mutableStateOf(load("s_focus_scale", FocusScale.LIGHT))
    var accent by mutableStateOf(load("s_accent", Accent.APP))

    // тема и анимации
    var theme by mutableStateOf(load("s_theme", LauncherTheme.AURORA))
    var animations by mutableStateOf(prefs.getBoolean("s_animations", true))
    var animSpeed by mutableStateOf(load("s_anim_speed", AnimSpeed.NORMAL))
    var dim by mutableStateOf(load("s_dim", DimLevel.NONE))
    var gifUri by mutableStateOf(prefs.getString("gif_uri", "") ?: "")

    // погода
    var weatherShow by mutableStateOf(prefs.getBoolean("s_weather_show", true))
    var weatherAnimated by mutableStateOf(prefs.getBoolean("s_weather_anim", true))
    var fahrenheit by mutableStateOf(prefs.getBoolean("s_fahrenheit", false))

    // интерфейс
    var uiScale by mutableStateOf(load("s_ui_scale", UiScale.AUTO))
    var clock24 by mutableStateOf(prefs.getBoolean("s_clock24", true))
    var showGreeting by mutableStateOf(prefs.getBoolean("s_greeting", true))
    var userName by mutableStateOf(prefs.getString("s_user_name", "") ?: "")
    var showHint by mutableStateOf(prefs.getBoolean("s_hint", true))
    var showRecent by mutableStateOf(prefs.getBoolean("s_recent", true))
    var focusSound by mutableStateOf(prefs.getBoolean("s_focus_sound", true))
    var idle by mutableStateOf(load("s_idle", IdleMode.M10))

    // показатели
    var showRam by mutableStateOf(prefs.getBoolean("s_m_ram", true))
    var showDisk by mutableStateOf(prefs.getBoolean("s_m_disk", true))
    var showTemp by mutableStateOf(prefs.getBoolean("s_m_temp", true))
    var showNet by mutableStateOf(prefs.getBoolean("s_m_net", true))
    var showUptime by mutableStateOf(prefs.getBoolean("s_m_uptime", false))

    fun persist() {
        prefs.edit()
            .putString("s_tile_size", tileSize.name)
            .putString("s_tile_style", tileStyle.name)
            .putBoolean("s_tile_labels", tileLabels)
            .putString("s_tile_corner", tileCorner.name)
            .putString("s_focus_scale", focusScale.name)
            .putString("s_accent", accent.name)
            .putString("s_theme", theme.name)
            .putBoolean("s_animations", animations)
            .putString("s_anim_speed", animSpeed.name)
            .putString("s_dim", dim.name)
            .putString("gif_uri", gifUri)
            .putBoolean("s_weather_show", weatherShow)
            .putBoolean("s_weather_anim", weatherAnimated)
            .putBoolean("s_fahrenheit", fahrenheit)
            .putString("s_ui_scale", uiScale.name)
            .putBoolean("s_clock24", clock24)
            .putBoolean("s_greeting", showGreeting)
            .putString("s_user_name", userName)
            .putBoolean("s_hint", showHint)
            .putBoolean("s_recent", showRecent)
            .putBoolean("s_focus_sound", focusSound)
            .putString("s_idle", idle.name)
            .putBoolean("s_m_ram", showRam)
            .putBoolean("s_m_disk", showDisk)
            .putBoolean("s_m_temp", showTemp)
            .putBoolean("s_m_net", showNet)
            .putBoolean("s_m_uptime", showUptime)
            .apply()
    }

    fun update(block: LauncherSettings.() -> Unit) {
        block()
        persist()
    }

    companion object {
        fun reset(prefs: SharedPreferences): LauncherSettings {
            val ed = prefs.edit()
            prefs.all.keys.filter { it.startsWith("s_") }.forEach { ed.remove(it) }
            ed.apply()
            return LauncherSettings(prefs)
        }
    }
}

// ============================================================ приложения

data class InstalledApp(
    val label: String,
    val packageName: String,
    val icon: ImageBitmap,
    val banner: ImageBitmap?,
    val dominantColor: Color,
    val isSystemApp: Boolean
)

/** Приложения, которые по умолчанию идут первыми (если порядок ещё не сохранён). */
val defaultPriority = listOf(
    "com.google.android.youtube.tv", "org.xbmc.kodi", "com.netflix.ninja",
    "ru.yourok.torrserve", "com.v2ray.ang", "com.android.vending", "com.android.settings"
)

suspend fun scanDeviceApps(context: Context, fallbackAccent: Color): List<InstalledApp> =
    withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val map = LinkedHashMap<String, ResolveInfo>()

        fun collect(category: String) {
            val intent = Intent(Intent.ACTION_MAIN, null).addCategory(category)
            pm.queryIntentActivities(intent, 0).forEach { info ->
                val pkg = info.activityInfo.packageName
                if (pkg != context.packageName) map[pkg] = info
            }
        }
        // leanback-запись идёт второй и перекрывает обычную
        collect(Intent.CATEGORY_LAUNCHER)
        collect(Intent.CATEGORY_LEANBACK_LAUNCHER)

        val list = ArrayList<InstalledApp>()
        for ((pkg, info) in map) {
            try {
                val appInfo = info.activityInfo.applicationInfo
                val label = info.loadLabel(pm).toString()
                val icon = renderDrawable(info.loadIcon(pm), 192, 192) ?: continue
                val bannerDrawable = try { appInfo.loadBanner(pm) } catch (_: Exception) { null }
                val banner = bannerDrawable?.let { renderDrawable(it, 400, 225) }
                val color = pickVibrantColor(icon, fallbackAccent)
                val isSys = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                list.add(InstalledApp(label, pkg, icon.asImageBitmap(), banner?.asImageBitmap(), color, isSys))
            } catch (_: Exception) {
                // пропускаем «битое» приложение
            }
        }
        list.sortedBy { it.label.lowercase(Locale.getDefault()) }
    }

/** Рисует Drawable в Bitmap, сохраняя пропорции и вписывая в maxW x maxH. */
fun renderDrawable(d: Drawable, maxW: Int, maxH: Int): Bitmap? {
    return try {
        val iw = if (d.intrinsicWidth > 0) d.intrinsicWidth else maxW
        val ih = if (d.intrinsicHeight > 0) d.intrinsicHeight else maxH
        val scale = minOf(maxW.toFloat() / iw, maxH.toFloat() / ih)
        val w = (iw * scale).toInt().coerceAtLeast(1)
        val h = (ih * scale).toInt().coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        d.setBounds(0, 0, w, h)
        d.draw(canvas)
        bmp
    } catch (_: Exception) {
        null
    }
}

fun pickVibrantColor(bmp: Bitmap, fallback: Color): Color {
    return try {
        val p = Palette.from(bmp).generate()
        val rgb = p.getVibrantColor(p.getMutedColor(p.getDominantColor(fallback.toArgb())))
        Color(rgb).copy(alpha = 1f)
    } catch (_: Exception) {
        fallback
    }
}

fun launchPackage(context: Context, pkg: String) {
    val pm = context.packageManager
    val intent = pm.getLeanbackLaunchIntentForPackage(pkg) ?: pm.getLaunchIntentForPackage(pkg)
    if (intent != null) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try { context.startActivity(intent) } catch (_: Exception) {
            Toast.makeText(context, "Не удалось запустить приложение", Toast.LENGTH_SHORT).show()
        }
    } else {
        Toast.makeText(context, "У приложения нет экрана запуска", Toast.LENGTH_SHORT).show()
    }
}

fun openAppDetails(context: Context, pkg: String) {
    try {
        val i = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg"))
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(i)
    } catch (_: Exception) {
        Toast.makeText(context, "Не удалось открыть сведения о приложении", Toast.LENGTH_SHORT).show()
    }
}

fun openSystemSettings(context: Context) {
    try {
        context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) {
        Toast.makeText(context, "Настройки недоступны", Toast.LENGTH_SHORT).show()
    }
}

// ---------------- недавние

fun loadRecents(prefs: SharedPreferences): List<String> =
    prefs.getString("recent", "")?.split(",")?.filter { it.isNotBlank() } ?: emptyList()

fun pushRecent(prefs: SharedPreferences, pkg: String): List<String> {
    val list = (listOf(pkg) + loadRecents(prefs).filter { it != pkg }).take(8)
    prefs.edit().putString("recent", list.joinToString(",")).apply()
    return list
}

// ---------------- «главный лаунчер»

const val ADB_SET_HOME = "adb shell cmd package set-home-activity com.slimbox.pulselauncher/.MainActivity"

fun isDefaultHome(context: Context): Boolean {
    val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
    val ri = context.packageManager.resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY)
    return ri?.activityInfo?.packageName == context.packageName
}

/** Пытается открыть системный выбор домашнего приложения. false — на этой прошивке его нет. */
fun requestDefaultHome(context: Context): Boolean {
    return try {
        context.startActivity(Intent(Settings.ACTION_HOME_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: Exception) {
        false
    }
}

// ============================================================ системные показатели

fun readRamUsage(context: Context): String {
    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    val mi = ActivityManager.MemoryInfo()
    am.getMemoryInfo(mi)
    val totalGb = mi.totalMem / (1024.0 * 1024.0 * 1024.0)
    val usedGb = (mi.totalMem - mi.availMem) / (1024.0 * 1024.0 * 1024.0)
    return String.format(Locale.US, "%.1f / %.1f ГБ", usedGb, totalGb)
}

fun readFreeStorage(): String {
    return try {
        val stat = StatFs(Environment.getDataDirectory().path)
        val freeGb = stat.availableBytes / (1024.0 * 1024.0 * 1024.0)
        String.format(Locale.US, "%.1f ГБ свободно", freeGb)
    } catch (_: Exception) {
        "—"
    }
}

/** Температура процессора по thermal-зонам. null — прошивка не даёт читать /sys. */
fun readCpuTempC(): Int? {
    val zones = try {
        File("/sys/class/thermal").listFiles { f -> f.name.startsWith("thermal_zone") }
    } catch (_: Exception) {
        null
    } ?: return null

    fun readTemp(z: File): Int? {
        val raw = try { File(z, "temp").readText().trim().toIntOrNull() } catch (_: Exception) { null } ?: return null
        val c = if (raw > 1000) raw / 1000 else raw
        return if (c in 1..150) c else null
    }

    val sorted = zones.sortedBy { it.name }
    // сначала зоны с подходящим типом, потом любая читаемая
    for (z in sorted) {
        val type = try { File(z, "type").readText().trim().lowercase(Locale.ROOT) } catch (_: Exception) { "" }
        if (type.contains("cpu") || type.contains("soc") || type.contains("cluster")) {
            val t = readTemp(z)
            if (t != null) return t
        }
    }
    for (z in sorted) {
        val t = readTemp(z)
        if (t != null) return t
    }
    return null
}

fun readNetworkLabel(context: Context): String {
    return try {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val net = cm.activeNetwork ?: return "Нет сети"
        val caps = cm.getNetworkCapabilities(net) ?: return "Нет сети"
        when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> {
                val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
                @Suppress("DEPRECATION")
                val speed = wm.connectionInfo?.linkSpeed ?: 0
                if (speed > 0) "Wi‑Fi · $speed Мбит/с" else "Wi‑Fi"
            }
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
            else -> "Сеть"
        }
    } catch (_: Exception) {
        "—"
    }
}

fun readUptime(): String {
    val totalMin = SystemClock.elapsedRealtime() / 60_000L
    val d = totalMin / (60 * 24)
    val h = (totalMin / 60) % 24
    val m = totalMin % 60
    return when {
        d > 0 -> "${d}д ${h}ч"
        h > 0 -> "${h}ч ${m}м"
        else -> "${m}м"
    }
}

/**
 * Реально закрывает фоновые процессы пользовательских приложений и возвращает прирост
 * свободной памяти в МБ по данным системы (может быть 0 или отрицательным).
 * VPN-клиенты (приложения с VpnService) не трогаем, чтобы не оборвать туннель.
 */
suspend fun cleanBackgroundApps(context: Context, apps: List<InstalledApp>): Long =
    withContext(Dispatchers.IO) {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val vpnPackages = context.packageManager
            .queryIntentServices(Intent(VpnService.SERVICE_INTERFACE), 0)
            .mapNotNull { it.serviceInfo?.packageName }
            .toSet()

        fun avail(): Long {
            val mi = ActivityManager.MemoryInfo()
            am.getMemoryInfo(mi)
            return mi.availMem
        }

        val before = avail()
        apps.forEach { app ->
            if (!app.isSystemApp && app.packageName !in vpnPackages && app.packageName != context.packageName) {
                try { am.killBackgroundProcesses(app.packageName) } catch (_: Exception) { }
            }
        }
        delay(1200)
        (avail() - before) / (1024L * 1024L)
    }

/**
 * Сдвигает пакет на шаг [step] в полном списке порядка, перепрыгивая скрытые приложения,
 * чтобы позиции скрытых не менялись.
 */
fun moveInOrder(full: List<String>, hidden: Set<String>, pkg: String, step: Int): List<String> {
    val from = full.indexOf(pkg)
    if (from == -1) return full
    var to = from + step
    while (to in full.indices && full[to] in hidden) to += step
    if (to !in full.indices) return full
    val list = full.toMutableList()
    Collections.swap(list, from, to)
    return list
}
