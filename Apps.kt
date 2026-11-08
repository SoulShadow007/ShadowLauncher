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
import android.os.SystemClock
import android.provider.Settings
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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

const val APP_VERSION = "2.4.1"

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

/** Ленты превью на фоне. «Недосмотренное» собирается локально из того, что показывали при запуске. */
enum class PreviewCat(val label: String) {
    TRENDING("Сейчас смотрят"),
    POPULAR("Популярное"),
    NEW("Новинки"),
    CONTINUE("Недосмотренное")
}

// ============================================================ оболочки (скины)

enum class Shell(val label: String, val blurb: String) {
    GRAPHITE("Графит", "Строгий минимализм"),
    TERMINAL("Терминал", "Фосфор и моноширинный шрифт"),
    PAPER("Бумага", "Светлая, типографская"),
    DECO("Арт-деко", "Латунь на чёрном"),
    POP("Поп", "Плоская, яркая, с контуром"),
    PLAYSTATION("Стиль PlayStation", "Квадратные плитки, синий"),
    XBOX("Стиль Xbox", "Сетка в два ряда, зелёный"),
    TVOS("Стиль Apple TV", "Крупные постеры, мягкие тени"),
    METRO("Метро", "Цветные плоские плитки")
}

enum class TileKind { WIDE, SQUARE }
enum class LabelMode { BELOW, FOCUSED_ONLY, INSIDE }
enum class HomeArrangement { ROW, GRID2 }

/** Как выглядит выбранный элемент. */
enum class FocusStyle { UNDERLINE, TERMINAL, HARD_SHADOW, FRAME, RING, SHADOW_LIFT, FRAME_THICK }

/** Как выглядят кнопки «Главная / Приложения / Настройки». */
enum class NavStyle { UNDERLINE, BRACKETS, BLOCK, SPACED, CHUNKY, GLASS }

enum class ShapeKind { ROUND, SQUARE, CUT }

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
    val arrangement: HomeArrangement = HomeArrangement.ROW,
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
    }

    fun label(s: String): String = if (upperLabels) s.uppercase() else s
    fun title(s: String): String = (if (upperHeading) s.uppercase() else s).let { if (prompt) "> $it" else it }
}

fun skinFor(shell: Shell): Skin = when (shell) {
    Shell.GRAPHITE -> Skin(
        shell = shell, isLight = false,
        bg = Color(0xFF0E0E10), surface = Color(0xFF18181B), text = Color(0xFFF1EFEA),
        line = Color(0x2EFFFFFF), accent = Color(0xFFFF5B2E), ink = Color(0xFF000000),
        heading = FontFamily.SansSerif, body = FontFamily.SansSerif,
        clockSize = 64, clockWeight = FontWeight.Light, headingWeight = FontWeight.Medium,
        upperLabels = true, upperHeading = false, prompt = false, tracking = 1.6f,
        shapeKind = ShapeKind.ROUND, corner = 6, focus = FocusStyle.UNDERLINE, nav = NavStyle.UNDERLINE, shadowDp = 0
    )
    Shell.TERMINAL -> Skin(
        shell = shell, isLight = false,
        bg = Color(0xFF040704), surface = Color(0xFF0A130A), text = Color(0xFF5CFF93),
        line = Color(0x665CFF93), accent = Color(0xFF9DFFBE), ink = Color(0xFF000000),
        heading = FontFamily.Monospace, body = FontFamily.Monospace,
        clockSize = 54, clockWeight = FontWeight.Normal, headingWeight = FontWeight.Bold,
        upperLabels = true, upperHeading = true, prompt = true, tracking = 1f,
        shapeKind = ShapeKind.SQUARE, corner = 0, focus = FocusStyle.TERMINAL, nav = NavStyle.BRACKETS, shadowDp = 0
    )
    Shell.PAPER -> Skin(
        shell = shell, isLight = true,
        bg = Color(0xFFF1EBDC), surface = Color(0xFFFFFBEF), text = Color(0xFF1A1A1A),
        line = Color(0xFF1A1A1A), accent = Color(0xFFE2452B), ink = Color(0xFF1A1A1A),
        heading = FontFamily.Serif, body = FontFamily.SansSerif,
        clockSize = 58, clockWeight = FontWeight.Bold, headingWeight = FontWeight.Bold,
        upperLabels = false, upperHeading = false, prompt = false, tracking = 0f,
        shapeKind = ShapeKind.ROUND, corner = 4, focus = FocusStyle.HARD_SHADOW, nav = NavStyle.BLOCK, shadowDp = 4
    )
    Shell.DECO -> Skin(
        shell = shell, isLight = false,
        bg = Color(0xFF0B0A09), surface = Color(0xFF15120E), text = Color(0xFFEDE3CC),
        line = Color(0x66C9A24B), accent = Color(0xFFC9A24B), ink = Color(0xFF000000),
        heading = FontFamily.Serif, body = FontFamily.Serif,
        clockSize = 60, clockWeight = FontWeight.Light, headingWeight = FontWeight.Normal,
        upperLabels = true, upperHeading = true, prompt = false, tracking = 3f,
        shapeKind = ShapeKind.CUT, corner = 12, focus = FocusStyle.FRAME, nav = NavStyle.SPACED, shadowDp = 0
    )
    Shell.POP -> Skin(
        shell = shell, isLight = true,
        bg = Color(0xFFFFD84D), surface = Color(0xFFFFFFFF), text = Color(0xFF111111),
        line = Color(0xFF111111), accent = Color(0xFFFF4F8B), ink = Color(0xFF111111),
        heading = FontFamily.SansSerif, body = FontFamily.SansSerif,
        clockSize = 62, clockWeight = FontWeight.Black, headingWeight = FontWeight.Black,
        upperLabels = false, upperHeading = false, prompt = false, tracking = 0f,
        shapeKind = ShapeKind.ROUND, corner = 22, focus = FocusStyle.HARD_SHADOW, nav = NavStyle.CHUNKY, shadowDp = 5
    )
    Shell.PLAYSTATION -> Skin(
        shell = shell, isLight = false,
        bg = Color(0xFF050B1F), surface = Color(0xFF14213F), text = Color(0xFFF5F8FF),
        line = Color(0x33FFFFFF), accent = Color(0xFF3A9BFF), ink = Color(0xFF000000),
        heading = FontFamily.SansSerif, body = FontFamily.SansSerif,
        clockSize = 40, clockWeight = FontWeight.Light, headingWeight = FontWeight.Light,
        upperLabels = false, upperHeading = false, prompt = false, tracking = 0f,
        shapeKind = ShapeKind.ROUND, corner = 16, focus = FocusStyle.RING, nav = NavStyle.UNDERLINE, shadowDp = 0,
        tileKind = TileKind.SQUARE, labelMode = LabelMode.FOCUSED_ONLY,
        bgTop = Color(0xFF0B2A78), bgBottom = Color(0xFF020512)
    )
    Shell.XBOX -> Skin(
        shell = shell, isLight = false,
        bg = Color(0xFF080808), surface = Color(0xFF1B1B1B), text = Color(0xFFF2F2F2),
        line = Color(0x33FFFFFF), accent = Color(0xFF5DC21E), ink = Color(0xFF000000),
        heading = FontFamily.SansSerif, body = FontFamily.SansSerif,
        clockSize = 44, clockWeight = FontWeight.Normal, headingWeight = FontWeight.SemiBold,
        upperLabels = false, upperHeading = false, prompt = false, tracking = 0f,
        shapeKind = ShapeKind.SQUARE, corner = 0, focus = FocusStyle.FRAME_THICK, nav = NavStyle.UNDERLINE, shadowDp = 0,
        tileKind = TileKind.WIDE, labelMode = LabelMode.INSIDE, arrangement = HomeArrangement.GRID2,
        bgTop = Color(0xFF123B17), bgBottom = Color(0xFF040404)
    )
    Shell.TVOS -> Skin(
        shell = shell, isLight = false,
        bg = Color(0xFF14161F), surface = Color(0xFF262A38), text = Color(0xFFFFFFFF),
        line = Color(0x26FFFFFF), accent = Color(0xFFFFFFFF), ink = Color(0xFF000000),
        heading = FontFamily.SansSerif, body = FontFamily.SansSerif,
        clockSize = 40, clockWeight = FontWeight.Medium, headingWeight = FontWeight.Medium,
        upperLabels = false, upperHeading = false, prompt = false, tracking = 0f,
        shapeKind = ShapeKind.ROUND, corner = 20, focus = FocusStyle.SHADOW_LIFT, nav = NavStyle.GLASS, shadowDp = 0,
        tileKind = TileKind.WIDE, labelMode = LabelMode.FOCUSED_ONLY,
        bgTop = Color(0xFF3A3F5C), bgBottom = Color(0xFF0C0E16)
    )
    Shell.METRO -> Skin(
        shell = shell, isLight = false,
        bg = Color(0xFF000000), surface = Color(0xFF1F1F1F), text = Color(0xFFFFFFFF),
        line = Color(0x44FFFFFF), accent = Color(0xFFFFFFFF), ink = Color(0xFF000000),
        heading = FontFamily.SansSerif, body = FontFamily.SansSerif,
        clockSize = 56, clockWeight = FontWeight.Light, headingWeight = FontWeight.Light,
        upperLabels = false, upperHeading = false, prompt = false, tracking = 0f,
        shapeKind = ShapeKind.SQUARE, corner = 0, focus = FocusStyle.FRAME_THICK, nav = NavStyle.UNDERLINE, shadowDp = 0,
        tileKind = TileKind.WIDE, labelMode = LabelMode.INSIDE, arrangement = HomeArrangement.GRID2, colorTiles = true
    )
}

enum class DimLevel(val label: String, val alpha: Float) {
    NONE("Нет", 0f), LOW("Слабое", 0.15f), MID("Среднее", 0.3f), HIGH("Сильное", 0.45f)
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
    var bgFolder by mutableStateOf(prefs.getString("s_bg_folder", "") ?: "")
    var slideInterval by mutableStateOf(load("s_slide_interval", SlideInterval.M5))
    var slideShuffle by mutableStateOf(prefs.getBoolean("s_slide_shuffle", false))

    // превью на фоне
    var previewEnabled by mutableStateOf(prefs.getBoolean("s_pv_enabled", true))
    var previewDefault by mutableStateOf(load("s_pv_default", PreviewCat.TRENDING))
    var tmdbKey by mutableStateOf(prefs.getString("s_tmdb_key", "") ?: "")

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
            .putString("s_shell", shell.name)
            .putString("s_bg_mode", bgMode.name)
            .putBoolean("s_animations", animations)
            .putString("s_anim_speed", animSpeed.name)
            .putString("s_dim", dim.name)
            .putString("gif_uri", gifUri)
            .putString("s_bg_folder", bgFolder)
            .putString("s_slide_interval", slideInterval.name)
            .putBoolean("s_slide_shuffle", slideShuffle)
            .putBoolean("s_pv_enabled", previewEnabled)
            .putString("s_pv_default", previewDefault.name)
            .putString("s_tmdb_key", tmdbKey)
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
    val isSystemApp: Boolean,
    val isMedia: Boolean,
    val bannerBg: Color
)

/** Приложения, которые по умолчанию идут первыми (если порядок ещё не сохранён). */
val defaultPriority = listOf(
    "com.google.android.youtube.tv", "org.xbmc.kodi", "com.netflix.ninja",
    "ru.yourok.torrserve", "com.v2ray.ang", "com.android.vending", "com.android.settings"
)

/** Приложения с видео — для них по умолчанию показываем превью. */
val mediaPackages = setOf(
    "com.netflix.ninja", "com.google.android.youtube.tv", "org.xbmc.kodi", "ru.kinopoisk",
    "ru.ivi.client", "ru.more.play", "ru.rt.video.app.tv", "ru.start.androidmobile",
    "com.amazon.amazonvideo.livingroom", "com.disney.disneyplus", "tv.twitch.android.app",
    "com.apple.atve.androidtv.appletv", "com.hbo.hbonow"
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
                val isMedia = pkg in mediaPackages ||
                    (Build.VERSION.SDK_INT >= 26 && appInfo.category == ApplicationInfo.CATEGORY_VIDEO)
                val bannerBg = if (banner != null) edgeColor(banner, color) else color
                list.add(InstalledApp(label, pkg, icon.asImageBitmap(), banner?.asImageBitmap(), color, isSys, isMedia, bannerBg))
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

// ---------------- превью: выбор ленты для приложения

/** Значения: нет записи — «Авто», "OFF" — выключено, иначе имя [PreviewCat]. */
fun loadAppPreview(prefs: SharedPreferences): Map<String, String> {
    val raw = prefs.getString("app_preview", "") ?: ""
    val out = LinkedHashMap<String, String>()
    raw.split("\n").forEach { line ->
        val k = line.substringBefore("=", "")
        val v = line.substringAfter("=", "")
        if (k.isNotBlank() && v.isNotBlank()) out[k] = v
    }
    return out
}

fun saveAppPreview(prefs: SharedPreferences, map: Map<String, String>) {
    prefs.edit().putString("app_preview", map.entries.joinToString("\n") { "${it.key}=${it.value}" }).apply()
}

/** Авто -> Сейчас смотрят -> Популярное -> Новинки -> Недосмотренное -> Выкл -> Авто. */
fun nextPreviewMode(cur: String?): String? = when (cur) {
    null -> PreviewCat.TRENDING.name
    PreviewCat.TRENDING.name -> PreviewCat.POPULAR.name
    PreviewCat.POPULAR.name -> PreviewCat.NEW.name
    PreviewCat.NEW.name -> PreviewCat.CONTINUE.name
    PreviewCat.CONTINUE.name -> "OFF"
    else -> null
}

fun previewModeLabel(mode: String?): String = when (mode) {
    null -> "Авто"
    "OFF" -> "Выкл"
    else -> PreviewCat.entries.firstOrNull { it.name == mode }?.label ?: "Авто"
}

// ---------------- превью: данные TMDB (нужен бесплатный ключ пользователя)

data class PreviewItem(val title: String, val meta: String, val backdrop: String)

private fun httpGetText(urlStr: String, bearer: String? = null): String {
    val conn = URL(urlStr).openConnection() as HttpURLConnection
    return try {
        conn.connectTimeout = 8000
        conn.readTimeout = 8000
        conn.requestMethod = "GET"
        conn.setRequestProperty("Accept", "application/json")
        if (bearer != null) conn.setRequestProperty("Authorization", "Bearer $bearer")
        if (conn.responseCode !in 200..299) throw IOException("HTTP ${conn.responseCode}")
        conn.inputStream.bufferedReader().use { it.readText() }
    } finally {
        conn.disconnect()
    }
}

object TmdbRepo {
    /** Ключ v3 (короткий) или токен v4 (длинный, начинается с eyJ). */
    suspend fun fetch(cat: PreviewCat, key: String): List<PreviewItem> = withContext(Dispatchers.IO) {
        val path = when (cat) {
            PreviewCat.TRENDING -> "trending/all/day"
            PreviewCat.POPULAR -> "movie/popular"
            PreviewCat.NEW -> "movie/now_playing"
            PreviewCat.CONTINUE -> return@withContext emptyList<PreviewItem>()
        }
        val isToken = key.length > 60
        val region = if (cat == PreviewCat.NEW) "&region=RU" else ""
        val auth = if (isToken) "" else "&api_key=" + URLEncoder.encode(key, "UTF-8")
        val url = "https://api.themoviedb.org/3/$path?language=ru-RU$region$auth"
        val root = JSONObject(httpGetText(url, if (isToken) key else null))
        val arr = root.optJSONArray("results") ?: return@withContext emptyList<PreviewItem>()
        val out = ArrayList<PreviewItem>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val back = o.optString("backdrop_path", "")
            if (back.isBlank() || back == "null") continue
            val title = o.optString("title", "").ifBlank { o.optString("name", "") }
            if (title.isBlank()) continue
            val date = o.optString("release_date", "").ifBlank { o.optString("first_air_date", "") }
            val year = if (date.length >= 4) date.substring(0, 4) else ""
            val rating = o.optDouble("vote_average", 0.0)
            val meta = listOf(year, if (rating > 0) "★ " + String.format(Locale.US, "%.1f", rating) else "")
                .filter { it.isNotBlank() }.joinToString("  ·  ")
            out.add(PreviewItem(title, meta, "https://image.tmdb.org/t/p/w1280$back"))
            if (out.size >= 15) break
        }
        out
    }
}

fun loadContinue(prefs: SharedPreferences, pkg: String): List<PreviewItem> {
    val raw = prefs.getString("cont_$pkg", null) ?: return emptyList()
    return try {
        val arr = JSONArray(raw)
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            PreviewItem(o.getString("t"), o.optString("m", ""), o.getString("b"))
        }
    } catch (_: Exception) {
        emptyList()
    }
}

fun pushContinue(prefs: SharedPreferences, pkg: String, item: PreviewItem) {
    val list = (listOf(item) + loadContinue(prefs, pkg).filter { it.backdrop != item.backdrop }).take(10)
    val arr = JSONArray()
    list.forEach { arr.put(JSONObject().put("t", it.title).put("m", it.meta).put("b", it.backdrop)) }
    prefs.edit().putString("cont_$pkg", arr.toString()).apply()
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
