package com.slimbox.pulselauncher

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.Manifest
import android.os.Build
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
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import android.os.SystemClock
import android.provider.Settings
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.palette.graphics.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import org.json.JSONArray
import org.json.JSONObject
import androidx.core.content.ContextCompat
import java.util.Collections
import java.util.Locale

const val APP_VERSION = "2.8.1"

// ============================================================ настройки

enum class TileSize(val label: String, val widthDp: Int) {
    S("Малые", 168), M("Средние", 200), L("Крупные", 236)
}

enum class TileStyle(val label: String) { BANNER("Баннеры"), ICON("Иконки") }

enum class TileCorner(val label: String, val dp: Int) {
    AUTO("Как в оболочке", 0), SHARP("Острые", 4), SOFT("Мягкие", 14), ROUND("Круглые", 26)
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

/** Откуда берётся фон: рисунок оболочки, погода или свой GIF. */
enum class BgMode(val label: String) {
    SKIN("Рисунок оболочки"),
    WEATHER("По погоде"),
    CUSTOM("Свои картинки")
}

enum class SlideInterval(val label: String, val seconds: Int) {
    S30("30 секунд", 30), M1("1 минута", 60), M5("5 минут", 300),
    M15("15 минут", 900), M30("30 минут", 1800), H1("1 час", 3600)
}

// ============================================================ оболочки (скины)

enum class Shell(val label: String, val blurb: String) {
    REELO_CINEMA("Reelo Cinema", "Персональный онлайн-кинотеатр"),
    GRAPHITE("Графит", "Архитектурный минимализм"),
    DECO("Арт-деко", "Геометрия и тёплая латунь"),
    CINEMA("Кинозал", "Бархатная премьера"),
    OCEAN("Глубина", "Объёмный подводный мир"),
    PLAYSTATION("Стиль PlayStation", "Игровая медиа-витрина"),
    TVOS("Стиль Apple TV", "Постеры и кинематографичные слои")
}

enum class TileKind { WIDE, SQUARE, POSTER, CIRCLE }

/** Раскладка главного экрана: ряд плиток внизу или две строки (Xbox, Метро). */
enum class HomeLayout { ROW, GRID2 }

enum class LabelMode { BELOW, FOCUSED_ONLY, INSIDE }

/** Как выглядит выбранный элемент. */
enum class FocusStyle { UNDERLINE, HARD_SHADOW, FRAME, RING, SHADOW_LIFT, FRAME_THICK, MARQUEE, GLOW }

/** Как выглядят кнопки «Главная / Приложения / Настройки». */
enum class NavStyle { UNDERLINE, BLOCK, SPACED, GLASS, TICKET }

enum class ShapeKind { ROUND, SQUARE, CUT, CIRCLE }

/** Набор токенов оболочки: цвета, шрифты, формы, стиль фокуса и навигации. */
data class Skin(
    val shell: Shell,
    val isLight: Boolean,
    val bg: Color,
    val surface: Color,
    val text: Color,
    val line: Color,
    val accent: Color,
    val ink: Color,
    val heading: FontFamily,
    val body: FontFamily,
    val clockSize: Int,
    val clockWeight: FontWeight,
    val headingWeight: FontWeight,
    val upperLabels: Boolean,
    val upperHeading: Boolean,
    val prompt: Boolean,
    val tracking: Float,
    val shapeKind: ShapeKind,
    val corner: Int,
    val focus: FocusStyle,
    val nav: NavStyle,
    val shadowDp: Int,
    val tileKind: TileKind = TileKind.WIDE,
    val labelMode: LabelMode = LabelMode.BELOW,
    val home: HomeLayout = HomeLayout.ROW,
    val colorTiles: Boolean = false,
    val bgTop: Color? = null,
    val bgBottom: Color? = null
) {
    val dim: Color get() = text.copy(alpha = 0.70f)
    val faint: Color get() = text.copy(alpha = 0.48f)

    fun shape(r: Int = corner): Shape = when (shapeKind) {
        ShapeKind.ROUND -> RoundedCornerShape(r.dp)
        ShapeKind.SQUARE -> RectangleShape
        ShapeKind.CUT -> CutCornerShape(r.dp)
        ShapeKind.CIRCLE -> CircleShape
    }

    fun label(s: String): String = if (upperLabels) s.uppercase() else s
    fun title(s: String): String = (if (upperHeading) s.uppercase() else s).let { if (prompt) "> $it" else it }
}

fun skinFor(shell: Shell): Skin = when (shell) {
    Shell.GRAPHITE -> Skin(
        shell = shell, isLight = false,
        bg = Color(0xFF090B10), surface = Color(0xFF171B24), text = Color(0xFFF4F6FA),
        line = Color(0x35FFFFFF), accent = Color(0xFFFF765E), ink = Color(0xFF000000),
        heading = FontFamily.SansSerif, body = FontFamily.SansSerif,
        clockSize = 64, clockWeight = FontWeight.Light, headingWeight = FontWeight.Medium,
        upperLabels = true, upperHeading = false, prompt = false, tracking = 1.6f,
        shapeKind = ShapeKind.ROUND, corner = 14, focus = FocusStyle.GLOW, nav = NavStyle.GLASS, shadowDp = 2
    )
    Shell.DECO -> Skin(
        shell = shell, isLight = false,
        bg = Color(0xFF090807), surface = Color(0xFF19140F), text = Color(0xFFF5E8D1),
        line = Color(0x88D6AD62), accent = Color(0xFFE5B95F), ink = Color(0xFF000000),
        heading = FontFamily.Serif, body = FontFamily.Serif,
        clockSize = 60, clockWeight = FontWeight.Light, headingWeight = FontWeight.Normal,
        upperLabels = true, upperHeading = true, prompt = false, tracking = 3f,
        shapeKind = ShapeKind.CUT, corner = 16, focus = FocusStyle.FRAME_THICK, nav = NavStyle.TICKET, shadowDp = 1,
        tileKind = TileKind.SQUARE, labelMode = LabelMode.BELOW
    )
    Shell.CINEMA -> Skin(
        shell = shell, isLight = false,
        bg = Color(0xFF10050B), surface = Color(0xFF28101A), text = Color(0xFFFFF0DC),
        line = Color(0x77F0C16B), accent = Color(0xFFFFD078), ink = Color(0xFF000000),
        heading = FontFamily.Serif, body = FontFamily.Serif,
        clockSize = 60, clockWeight = FontWeight.Bold, headingWeight = FontWeight.Bold,
        upperLabels = true, upperHeading = false, prompt = false, tracking = 2f,
        shapeKind = ShapeKind.ROUND, corner = 18, focus = FocusStyle.GLOW, nav = NavStyle.TICKET, shadowDp = 2,
        tileKind = TileKind.WIDE, labelMode = LabelMode.BELOW,
        bgTop = Color(0xFF3A0A14), bgBottom = Color(0xFF0A0206)
    )
    Shell.REELO_CINEMA -> Skin(
        shell = shell, isLight = false,
        bg = Color(0xFF08090B), surface = Color(0xFF151517), text = Color(0xFFF5F4F7),
        line = Color(0x2EFFFFFF), accent = Color(0xFFFA238B), ink = Color(0xFF000000),
        heading = FontFamily.SansSerif, body = FontFamily.SansSerif,
        clockSize = 52, clockWeight = FontWeight.Medium, headingWeight = FontWeight.SemiBold,
        upperLabels = false, upperHeading = false, prompt = false, tracking = 0f,
        shapeKind = ShapeKind.ROUND, corner = 18, focus = FocusStyle.GLOW, nav = NavStyle.GLASS, shadowDp = 0,
        tileKind = TileKind.POSTER, labelMode = LabelMode.BELOW,
        bgTop = Color(0xFF151517), bgBottom = Color(0xFF08090B)
    )
    Shell.OCEAN -> Skin(
        shell = shell, isLight = false,
        bg = Color(0xFF031522), surface = Color(0xFF0B3044), text = Color(0xFFE9FAFF),
        line = Color(0x55A8F1FF), accent = Color(0xFF54E7D0), ink = Color(0xFF000000),
        heading = FontFamily.SansSerif, body = FontFamily.SansSerif,
        clockSize = 62, clockWeight = FontWeight.Light, headingWeight = FontWeight.Normal,
        upperLabels = false, upperHeading = false, prompt = false, tracking = 0f,
        shapeKind = ShapeKind.ROUND, corner = 22, focus = FocusStyle.GLOW, nav = NavStyle.GLASS, shadowDp = 3,
        tileKind = TileKind.CIRCLE, labelMode = LabelMode.BELOW,
        bgTop = Color(0xFF0B5C7A), bgBottom = Color(0xFF021520)
    )
    Shell.PLAYSTATION -> Skin(
        shell = shell, isLight = false,
        bg = Color(0xFF070A19), surface = Color(0xFF111A35), text = Color(0xFFF4F7FF),
        line = Color(0x44A8C7FF), accent = Color(0xFF68A8FF), ink = Color(0xFF000000),
        heading = FontFamily.SansSerif, body = FontFamily.SansSerif,
        clockSize = 40, clockWeight = FontWeight.Light, headingWeight = FontWeight.Light,
        upperLabels = false, upperHeading = false, prompt = false, tracking = 0f,
        shapeKind = ShapeKind.ROUND, corner = 20, focus = FocusStyle.RING, nav = NavStyle.GLASS, shadowDp = 2,
        tileKind = TileKind.WIDE, labelMode = LabelMode.FOCUSED_ONLY,
                bgTop = Color(0xFF0B2A78), bgBottom = Color(0xFF020512)
    )
    Shell.TVOS -> Skin(
        shell = shell, isLight = false,
        bg = Color(0xFF10131D), surface = Color(0xFF222A3A), text = Color(0xFFFFFFFF),
        line = Color(0x30FFFFFF), accent = Color(0xFFFFFFFF), ink = Color(0xFF000000),
        heading = FontFamily.SansSerif, body = FontFamily.SansSerif,
        clockSize = 40, clockWeight = FontWeight.Medium, headingWeight = FontWeight.Medium,
        upperLabels = false, upperHeading = false, prompt = false, tracking = 0f,
        shapeKind = ShapeKind.ROUND, corner = 24, focus = FocusStyle.SHADOW_LIFT, nav = NavStyle.GLASS, shadowDp = 4,
        tileKind = TileKind.POSTER, labelMode = LabelMode.BELOW,
                bgTop = Color(0xFF3A3F5C), bgBottom = Color(0xFF0C0E16)
    )
}

enum class DimLevel(val label: String, val alpha: Float) {
    NONE("Нет", 0f), LOW("Слабое", 0.15f), MID("Среднее", 0.3f), HIGH("Сильное", 0.45f)
}

enum class ScreensaverMode(val label: String) {
    SPACE("Полёт сквозь звёзды"),
    ANALOG("Аналоговые часы"),
    WEATHER("Погода как картина"),
    PHOTOS("Слайд-шоу из своих фото"),
    SHELL("Фон оболочки"),
    DRIFT("Плавающие часы")
}

enum class IdleMode(val label: String, val minutes: Int) {
    OFF("Выключена", 0), M5("5 мин", 5), M10("10 мин", 10), M30("30 мин", 30)
}

enum class Accent(val label: String, val color: Color?) {
    SKIN("Цвет оболочки", null),
    APP("По иконке приложения", null),
    VERMILION("Киноварь", Color(0xFFFF5B2E)),
    SKY("Небо", Color(0xFF38BDF8)),
    VIOLET("Фиолет", Color(0xFFA78BFA)),
    AMBER("Янтарь", Color(0xFFF59E0B)),
    GREEN("Зелень", Color(0xFF4ADE80))
}

fun resolveAccent(mode: Accent, skin: Skin, appColor: Color?): Color = when (mode) {
    Accent.SKIN -> skin.accent
    Accent.APP -> appColor ?: skin.accent
    else -> mode.color ?: skin.accent
}

inline fun <reified T : Enum<T>> T.next(): T {
    val all = enumValues<T>()
    return all[(ordinal + 1) % all.size]
}

/**
 * Шифрование токена обновлений ключом Android Keystore. Секрет не хранится
 * открытым текстом в SharedPreferences и не переносится через резервную копию.
 */
private object UpdateTokenVault {
    private const val KEY_ALIAS = "shadowdeck_update_token_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val IV_LENGTH = 12

    private fun existingKey(): SecretKey? = runCatching {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        store.getKey(KEY_ALIAS, null) as? SecretKey
    }.getOrNull()

    private fun getOrCreateKey(): SecretKey {
        existingKey()?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    fun encrypt(value: String): String? = runCatching {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        val payload = cipher.iv + encrypted
        Base64.encodeToString(payload, Base64.NO_WRAP)
    }.getOrNull()

    fun decrypt(value: String): String? = runCatching {
        val payload = Base64.decode(value, Base64.NO_WRAP)
        require(payload.size > IV_LENGTH)
        val key = existingKey() ?: throw IllegalStateException("Keystore key is missing")
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, payload.copyOfRange(0, IV_LENGTH)))
        String(cipher.doFinal(payload.copyOfRange(IV_LENGTH, payload.size)), Charsets.UTF_8)
    }.getOrNull()
}

internal fun loadUpdateToken(prefs: SharedPreferences): String {
    val encrypted = prefs.getString("s_update_token_enc", null)
    if (!encrypted.isNullOrBlank()) return UpdateTokenVault.decrypt(encrypted).orEmpty()

    // Однократная миграция старого значения из открытого SharedPreferences.
    val legacy = prefs.getString("s_update_token", "").orEmpty()
    if (legacy.isNotBlank()) {
        UpdateTokenVault.encrypt(legacy)?.let { protected ->
            prefs.edit().putString("s_update_token_enc", protected).remove("s_update_token").apply()
        }
    }
    return legacy
}

internal fun saveUpdateToken(prefs: SharedPreferences, token: String) {
    if (token.isBlank()) {
        prefs.edit().remove("s_update_token_enc").remove("s_update_token").apply()
    } else {
        UpdateTokenVault.encrypt(token)?.let {
            prefs.edit().putString("s_update_token_enc", it).remove("s_update_token").apply()
        }
    }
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
    var tileCorner by mutableStateOf(load("s_tile_corner", TileCorner.AUTO))
    var focusScale by mutableStateOf(load("s_focus_scale", FocusScale.LIGHT))
    var accent by mutableStateOf(load("s_accent", Accent.SKIN))

    // тема и анимации
    var shell by mutableStateOf(load("s_shell", Shell.GRAPHITE))
    var bgMode by mutableStateOf(load("s_bg_mode", BgMode.SKIN))
    var animations by mutableStateOf(prefs.getBoolean("s_animations", true))
    var animSpeed by mutableStateOf(load("s_anim_speed", AnimSpeed.NORMAL))
    var dim by mutableStateOf(load("s_dim", DimLevel.NONE))
    var gifUri by mutableStateOf(prefs.getString("gif_uri", "") ?: "")
    var videoUri by mutableStateOf(prefs.getString("s_video_uri", "") ?: "")
    var bgFolder by mutableStateOf(prefs.getString("s_bg_folder", "") ?: "")
    var slideInterval by mutableStateOf(load("s_slide_interval", SlideInterval.M5))
    var slideShuffle by mutableStateOf(prefs.getBoolean("s_slide_shuffle", false))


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
    var saver by mutableStateOf(load("s_saver", ScreensaverMode.SPACE))

    // показатели
    var showRam by mutableStateOf(prefs.getBoolean("s_m_ram", true))
    var showDisk by mutableStateOf(prefs.getBoolean("s_m_disk", true))
    var showTemp by mutableStateOf(prefs.getBoolean("s_m_temp", true))
    var showNet by mutableStateOf(prefs.getBoolean("s_m_net", true))
    var showUptime by mutableStateOf(prefs.getBoolean("s_m_uptime", false))
    var netWidget by mutableStateOf(prefs.getBoolean("s_net_widget", true))
    var updateToken by mutableStateOf(loadUpdateToken(prefs))

    fun persist() {
        val encryptedToken = if (updateToken.isBlank()) "" else UpdateTokenVault.encrypt(updateToken)
        val editor = prefs.edit()
            .putString("s_tile_size", tileSize.name)
            .putString("s_tile_style", tileStyle.name)
            .putBoolean("s_tile_labels", tileLabels)
            .putString("s_tile_corner", tileCorner.name)
            .putString("s_focus_scale", focusScale.name)
            .putString("s_accent", accent.name)
            .putString("s_shell", shell.name)
            .putString("s_bg_mode", bgMode.name)
            .putBoolean("s_animations", animations)
            .putString("s_anim_speed", animSpeed.name)
            .putString("s_dim", dim.name)
            .putString("gif_uri", gifUri)
            .putString("s_video_uri", videoUri)
            .putString("s_bg_folder", bgFolder)
            .putString("s_slide_interval", slideInterval.name)
            .putBoolean("s_slide_shuffle", slideShuffle)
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
            .putString("s_saver", saver.name)
            .putBoolean("s_net_widget", netWidget)
            .putBoolean("s_m_ram", showRam)
            .putBoolean("s_m_disk", showDisk)
            .putBoolean("s_m_temp", showTemp)
            .putBoolean("s_m_net", showNet)
            .putBoolean("s_m_uptime", showUptime)
        if (updateToken.isBlank()) {
            editor.remove("s_update_token_enc").remove("s_update_token")
        } else if (encryptedToken != null) {
            editor.putString("s_update_token_enc", encryptedToken).remove("s_update_token")
        }
        editor.apply()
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
    val isSystemApp: Boolean,
    val bannerBg: Color,
    val firstInstallTime: Long = 0L
)

private data class AppVisualCacheEntry(
    val lastUpdateTime: Long,
    val icon: ImageBitmap,
    var banner: ImageBitmap?,
    val dominantColor: Color,
    val bannerBg: Color,
    var bannerLoaded: Boolean
)

// Ограниченный LRU-кэш визуальных ресурсов. Баннеры загружаются только для
// отображаемой страницы, чтобы не держать десятки крупных Bitmap на слабых ТВ.
private val appVisualCache = object : LinkedHashMap<String, AppVisualCacheEntry>(32, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, AppVisualCacheEntry>?): Boolean =
        size > 32
}

// Ограничиваем параллельное декодирование баннеров, чтобы не создавать пик нагрузки на ТВ-приставках.
private val appBannerLoadSemaphore = Semaphore(permits = 3)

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
                val isSys = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                // lastUpdateTime находится в PackageInfo, а не ApplicationInfo.
                val packageInfo = pm.getPackageInfo(pkg, 0)
                val packageUpdateTime = packageInfo.lastUpdateTime
                val firstInstallTime = packageInfo.firstInstallTime
                val cached = synchronized(appVisualCache) {
                    appVisualCache[pkg]?.takeIf { it.lastUpdateTime == packageUpdateTime }
                }
                if (cached != null) {
                    list.add(InstalledApp(label, pkg, cached.icon, cached.banner, cached.dominantColor, isSys, cached.bannerBg, firstInstallTime))
                } else {
                    // Иконка компактная: фактический размер плитки существенно меньше 128 dp.
                    // Баннер не декодируем во время общего сканирования — он нужен только
                    // для текущей страницы главного экрана или библиотеки.
                    val iconBitmap = renderDrawable(info.loadIcon(pm), 128, 128) ?: continue
                    val color = pickVibrantColor(iconBitmap, fallbackAccent)
                    val icon = iconBitmap.asImageBitmap()
                    val visual = AppVisualCacheEntry(packageUpdateTime, icon, null, color, color, false)
                    synchronized(appVisualCache) { appVisualCache[pkg] = visual }
                    list.add(InstalledApp(label, pkg, icon, null, color, isSys, color, firstInstallTime))
                }
            } catch (_: Exception) {
                // пропускаем «битое» приложение
            }
        }
        list.sortedBy { it.label.lowercase(Locale.getDefault()) }
    }

/**
 * Загружает баннер только по запросу видимой плитки. Отсутствие баннера тоже
 * кэшируется, чтобы не обращаться к PackageManager при каждой перерисовке.
 */
suspend fun loadAppBanner(context: Context, app: InstalledApp): ImageBitmap? =
    withContext(Dispatchers.IO) {
        appBannerLoadSemaphore.withPermit {
            val pm = context.packageManager
            val packageInfo = try { pm.getPackageInfo(app.packageName, 0) } catch (_: Exception) { return@withPermit null }
            val updateTime = packageInfo.lastUpdateTime
            val cached = synchronized(appVisualCache) {
                appVisualCache[app.packageName]?.takeIf { it.lastUpdateTime == updateTime }
            }
            if (cached?.bannerLoaded == true) return@withPermit cached.banner

            val banner = try {
                val appInfo = pm.getApplicationInfo(app.packageName, 0)
                appInfo.loadBanner(pm)?.let { drawable ->
                    renderDrawable(drawable, 320, 180)?.asImageBitmap()
                }
            } catch (_: Exception) {
                null
            }
            synchronized(appVisualCache) {
                appVisualCache[app.packageName]?.takeIf { it.lastUpdateTime == updateTime }?.let {
                    it.banner = banner
                    it.bannerLoaded = true
                }
            }
            banner
        }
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

/** Цвет по краям баннера: им заливаем поля, если баннер не 16:9 — без «коробки в коробке». */
fun edgeColor(bmp: Bitmap, fallback: Color): Color = try {
    val pts = listOf(
        1 to 1, bmp.width - 2 to 1, 1 to bmp.height - 2, bmp.width - 2 to bmp.height - 2
    )
    var a = 0
    var r = 0
    var g = 0
    var b = 0
    pts.forEach { (x, y) ->
        val p = bmp.getPixel(x.coerceIn(0, bmp.width - 1), y.coerceIn(0, bmp.height - 1))
        a += p ushr 24
        r += (p shr 16) and 0xFF
        g += (p shr 8) and 0xFF
        b += p and 0xFF
    }
    if (a / 4 < 200) fallback else Color(r / 4, g / 4, b / 4)
} catch (_: Exception) {
    fallback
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

fun uninstallApp(context: Context, pkg: String) {
    try {
        val i = Intent(Intent.ACTION_DELETE, Uri.parse("package:$pkg"))
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(i)
    } catch (_: Exception) {
        Toast.makeText(context, "Не удалось запустить удаление", Toast.LENGTH_SHORT).show()
    }
}

fun openSystemSettings(context: Context) {
    try {
        context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) {
        Toast.makeText(context, "Настройки недоступны", Toast.LENGTH_SHORT).show()
    }
}

// ---------------- главная: закреплённые приложения

fun loadPinned(prefs: SharedPreferences): List<String> =
    prefs.getString("pinned", "")?.split(",")?.filter { it.isNotBlank() } ?: emptyList()

fun savePinned(prefs: SharedPreferences, list: List<String>) {
    prefs.edit().putString("pinned", list.joinToString(",")).apply()
}

// ---------------- свои фоновые картинки: файлы и папки

val IMAGE_EXT = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp")

fun isImageFile(f: File): Boolean = f.isFile && f.extension.lowercase(Locale.ROOT) in IMAGE_EXT

fun listImages(path: String): List<File> = try {
    File(path).listFiles()?.filter { isImageFile(it) }?.sortedBy { it.name.lowercase(Locale.ROOT) } ?: emptyList()
} catch (_: Exception) {
    emptyList()
}

fun storageRoots(context: Context): List<Pair<String, File>> {
    val out = ArrayList<Pair<String, File>>()
    @Suppress("DEPRECATION")
    out.add("Память приставки" to Environment.getExternalStorageDirectory())
    try {
        File("/storage").listFiles()?.forEach { f ->
            if (f.isDirectory && f.name != "emulated" && f.name != "self" && f.canRead()) {
                out.add("Накопитель ${f.name}" to f)
            }
        }
    } catch (_: Exception) { }
    context.getExternalFilesDir("backgrounds")?.let { out.add("Папка лаунчера" to it) }
    return out
}

fun mediaPermission(): String =
    if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_IMAGES else Manifest.permission.READ_EXTERNAL_STORAGE

fun hasMediaPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, mediaPermission()) == PackageManager.PERMISSION_GRANTED

// ---------------- недавние

fun loadRecents(prefs: SharedPreferences): List<String> =
    prefs.getString("recent", "")?.split(",")?.filter { it.isNotBlank() } ?: emptyList()

fun pushRecent(prefs: SharedPreferences, pkg: String): List<String> {
    val list = (listOf(pkg) + loadRecents(prefs).filter { it != pkg }).take(8)
    prefs.edit().putString("recent", list.joinToString(",")).apply()
    return list
}

// ---------------- «главный лаунчер»

fun adbSetHomeCommand(context: Context): String = "adb shell cmd package set-home-activity ${context.packageName}/${MainActivity::class.java.name}"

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

/**
 * Пытается назначить приложение главным (HOME): ROLE_HOME на Android 10+, иначе — системный выбор.
 * true — запрос отправлен (система покажет своё окно); итог проверять через isDefaultHome().
 */
fun setDefaultHome(context: Context): Boolean {
    if (isDefaultHome(context)) return true
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val roles = context.getSystemService(android.app.role.RoleManager::class.java)
        if (roles != null &&
            roles.isRoleAvailable(android.app.role.RoleManager.ROLE_HOME) &&
            !roles.isRoleHeld(android.app.role.RoleManager.ROLE_HOME)
        ) {
            val intent = roles.createRequestRoleIntent(android.app.role.RoleManager.ROLE_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { context.startActivity(intent) }.isSuccess) return true
        }
    }
    return requestDefaultHome(context)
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
 * Best-effort очистка фоновых процессов на версиях Android, где система её разрешает.
 * Начиная с Android 14 сторонние приложения не могут надёжно завершать чужие процессы,
 * поэтому здесь не обещаем фиктивную очистку и возвращаем 0.
 * VPN-клиенты (приложения с VpnService) не трогаем, чтобы не оборвать туннель.
 */
suspend fun cleanBackgroundApps(context: Context, apps: List<InstalledApp>): Long =
    withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT >= 34) return@withContext 0L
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
