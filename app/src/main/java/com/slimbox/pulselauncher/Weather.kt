package com.slimbox.pulselauncher

import android.content.SharedPreferences
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.Date
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

// ---------------------------------------------------------------- данные

data class CityPick(val name: String, val lat: Double, val lon: Double, val subtitle: String = "")

data class WeatherDay(val label: String, val code: Int, val max: Int, val min: Int)

data class WeatherData(
    val city: String,
    val temp: Int,
    val feels: Int,
    val code: Int,
    val isDay: Boolean,
    val windMs: Int,
    val days: List<WeatherDay>
) {
    fun toJson(): String {
        val arr = JSONArray()
        days.forEach {
            arr.put(JSONObject().put("l", it.label).put("c", it.code).put("max", it.max).put("min", it.min))
        }
        return JSONObject()
            .put("city", city).put("temp", temp).put("feels", feels).put("code", code)
            .put("day", isDay).put("wind", windMs).put("days", arr)
            .toString()
    }

    companion object {
        fun fromJson(s: String): WeatherData? = try {
            val o = JSONObject(s)
            val arr = o.getJSONArray("days")
            val days = (0 until arr.length()).map { i ->
                val d = arr.getJSONObject(i)
                WeatherDay(d.getString("l"), d.getInt("c"), d.getInt("max"), d.getInt("min"))
            }
            WeatherData(
                o.getString("city"), o.getInt("temp"), o.getInt("feels"), o.getInt("code"),
                o.getBoolean("day"), o.getInt("wind"), days
            )
        } catch (_: Exception) {
            null
        }
    }
}

enum class WeatherKind { CLEAR, PARTLY, CLOUDY, FOG, RAIN, SNOW, STORM }

fun fmtTemp(c: Int, fahrenheit: Boolean): String =
    if (fahrenheit) "${(c * 9f / 5f + 32f).roundToInt()}°" else "$c°"

fun weatherKind(code: Int): WeatherKind = when (code) {
    0 -> WeatherKind.CLEAR
    1, 2 -> WeatherKind.PARTLY
    3 -> WeatherKind.CLOUDY
    45, 48 -> WeatherKind.FOG
    in 51..67 -> WeatherKind.RAIN
    in 71..77 -> WeatherKind.SNOW
    in 80..82 -> WeatherKind.RAIN
    85, 86 -> WeatherKind.SNOW
    in 95..99 -> WeatherKind.STORM
    else -> WeatherKind.CLOUDY
}

fun weatherText(code: Int): String = when (code) {
    0 -> "Ясно"
    1 -> "Преимущественно ясно"
    2 -> "Переменная облачность"
    3 -> "Пасмурно"
    45, 48 -> "Туман"
    51, 53, 55 -> "Морось"
    56, 57 -> "Ледяная морось"
    61 -> "Слабый дождь"
    63 -> "Дождь"
    65 -> "Сильный дождь"
    66, 67 -> "Ледяной дождь"
    71 -> "Слабый снег"
    73 -> "Снег"
    75 -> "Сильный снег"
    77 -> "Снежная крупа"
    80, 81, 82 -> "Ливень"
    85, 86 -> "Снегопад"
    95 -> "Гроза"
    96, 99 -> "Гроза с градом"
    else -> "—"
}

val popularCities = listOf(
    CityPick("Москва", 55.7558, 37.6173),
    CityPick("Санкт-Петербург", 59.9343, 30.3351),
    CityPick("Новосибирск", 55.0084, 82.9357),
    CityPick("Екатеринбург", 56.8389, 60.6057),
    CityPick("Казань", 55.7887, 49.1221),
    CityPick("Нижний Новгород", 56.2965, 43.9361),
    CityPick("Самара", 53.1959, 50.1002),
    CityPick("Краснодар", 45.0355, 38.9753),
    CityPick("Ростов-на-Дону", 47.2357, 39.7015),
    CityPick("Владивосток", 43.1155, 131.8855),
    CityPick("Минск", 53.9006, 27.5590),
    CityPick("Алматы", 43.2220, 76.8512)
)

// ---------------------------------------------------------------- сеть (Open-Meteo, без ключа)

object WeatherRepo {

    private fun httpGet(urlStr: String): String {
        val conn = URL(urlStr).openConnection() as HttpURLConnection
        return try {
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            conn.requestMethod = "GET"
            conn.setRequestProperty("Accept", "application/json")
            if (conn.responseCode !in 200..299) throw IOException("HTTP ${conn.responseCode}")
            conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    suspend fun fetch(city: CityPick): WeatherData = withContext(Dispatchers.IO) {
        val url = "https://api.open-meteo.com/v1/forecast?latitude=${city.lat}&longitude=${city.lon}" +
            "&current=temperature_2m,apparent_temperature,weather_code,wind_speed_10m,is_day" +
            "&daily=weather_code,temperature_2m_max,temperature_2m_min" +
            "&wind_speed_unit=ms&timezone=auto&forecast_days=7"
        val root = JSONObject(httpGet(url))
        val cur = root.getJSONObject("current")
        val daily = root.getJSONObject("daily")
        val times = daily.getJSONArray("time")
        val codes = daily.getJSONArray("weather_code")
        val maxs = daily.getJSONArray("temperature_2m_max")
        val mins = daily.getJSONArray("temperature_2m_min")

        val inFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val outFmt = SimpleDateFormat("EEE", Locale("ru"))
        val days = (0 until times.length()).map { i ->
            val label = if (i == 0) "Сегодня" else try {
                outFmt.format(inFmt.parse(times.getString(i))!!).replaceFirstChar { it.uppercase() }
            } catch (_: Exception) {
                times.getString(i)
            }
            WeatherDay(label, codes.getInt(i), maxs.getDouble(i).roundToInt(), mins.getDouble(i).roundToInt())
        }
        WeatherData(
            city = city.name,
            temp = cur.getDouble("temperature_2m").roundToInt(),
            feels = cur.getDouble("apparent_temperature").roundToInt(),
            code = cur.getInt("weather_code"),
            isDay = cur.getInt("is_day") == 1,
            windMs = cur.getDouble("wind_speed_10m").roundToInt(),
            days = days
        )
    }

    suspend fun searchCity(query: String): List<CityPick> = withContext(Dispatchers.IO) {
        val q = URLEncoder.encode(query.trim(), "UTF-8")
        val root = JSONObject(
            httpGet("https://geocoding-api.open-meteo.com/v1/search?name=$q&count=8&language=ru&format=json")
        )
        val arr = root.optJSONArray("results") ?: return@withContext emptyList<CityPick>()
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val name = o.optString("name")
            val sub = listOf(o.optString("admin1"), o.optString("country"))
                .filter { it.isNotBlank() && it != name }
                .joinToString(", ")
            CityPick(name, o.getDouble("latitude"), o.getDouble("longitude"), sub)
        }
    }
}

fun loadCity(prefs: SharedPreferences): CityPick = CityPick(
    name = prefs.getString("w_city", null) ?: "Москва",
    lat = prefs.getString("w_lat", null)?.toDoubleOrNull() ?: 55.7558,
    lon = prefs.getString("w_lon", null)?.toDoubleOrNull() ?: 37.6173
)

fun saveCity(prefs: SharedPreferences, c: CityPick) {
    prefs.edit()
        .putString("w_city", c.name)
        .putString("w_lat", c.lat.toString())
        .putString("w_lon", c.lon.toString())
        .apply()
}

fun loadWeatherCache(prefs: SharedPreferences, city: CityPick): WeatherData? {
    val s = prefs.getString("w_cache", null) ?: return null
    val savedAt = prefs.getLong("w_cache_saved_at", 0L)
    val age = System.currentTimeMillis() - savedAt
    // Не показываем прогноз, который мог устареть после длительного отсутствия сети.
    if (savedAt <= 0L || age !in 0L..(12L * 60L * 60L * 1000L)) return null
    val w = WeatherData.fromJson(s) ?: return null
    return if (w.city == city.name) w else null
}

// ---------------------------------------------------------------- анимированная иконка

private const val TWO_PI = 6.2831855f
private val SunColor = Color(0xFFFBBF24)
private val MoonColor = Color(0xFFFDE68A)
private val CloudColor = Color(0xFFE5E7EB)
private val CloudDim = Color(0xFF9CA3AF)
private val CloudDark = Color(0xFF6B7280)
private val RainColor = Color(0xFF60A5FA)
private val BoltColor = Color(0xFFFACC15)

private class WxPal(val cloud: Color, val dim: Color, val dark: Color, val snow: Color)
private val PalDark = WxPal(CloudColor, CloudDim, CloudDark, Color.White)
private val PalLight = WxPal(Color(0xFF8E99A6), Color(0xFFB4BCC6), Color(0xFF55606D), Color(0xFF7FA6D1))

@Composable
fun WeatherIcon(
    kind: WeatherKind,
    isDay: Boolean,
    modifier: Modifier = Modifier,
    animated: Boolean = true,
    speed: Float = 1f,
    light: Boolean = false
) {
    val t: State<Float> = if (animated) {
        // один цикл — 9 секунд (при скорости 1.0): спокойное, не дёрганое движение
        rememberInfiniteTransition(label = "wx").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                tween((9000 / speed).toInt(), easing = LinearEasing),
                RepeatMode.Restart
            ),
            label = "wxT"
        )
    } else {
        remember { mutableStateOf(0f) }
    }
    // t читается только внутри draw-лямбды: перерисовывается иконка, а не весь экран
    Canvas(modifier) { drawWeather(kind, isDay, t.value, if (light) PalLight else PalDark) }
}

private fun DrawScope.drawCloud(c: Offset, w: Float, color: Color) {
    drawCircle(color, radius = w * 0.20f, center = Offset(c.x - w * 0.22f, c.y + w * 0.02f))
    drawCircle(color, radius = w * 0.27f, center = Offset(c.x, c.y - w * 0.10f))
    drawCircle(color, radius = w * 0.18f, center = Offset(c.x + w * 0.24f, c.y + w * 0.04f))
    drawRoundRect(
        color,
        topLeft = Offset(c.x - w * 0.42f, c.y + w * 0.02f),
        size = Size(w * 0.84f, w * 0.30f),
        cornerRadius = CornerRadius(w * 0.15f, w * 0.15f)
    )
}

private fun DrawScope.drawSun(c: Offset, r: Float, t: Float) {
    drawCircle(SunColor, radius = r, center = c)
    val rot = t * 45f // 8 лучей симметричны: поворот на 45° за цикл даёт бесшовную петлю
    for (i in 0 until 8) {
        val a = Math.toRadians((rot + i * 45f).toDouble()).toFloat()
        val dx = cos(a)
        val dy = sin(a)
        drawLine(
            SunColor,
            start = Offset(c.x + dx * r * 1.45f, c.y + dy * r * 1.45f),
            end = Offset(c.x + dx * r * 1.9f, c.y + dy * r * 1.9f),
            strokeWidth = r * 0.28f,
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawMoon(c: Offset, r: Float, t: Float) {
    val a = Path().apply { addOval(Rect(center = c, radius = r)) }
    val b = Path().apply { addOval(Rect(center = Offset(c.x + r * 0.55f, c.y - r * 0.35f), radius = r * 0.85f)) }
    drawPath(Path.combine(PathOperation.Difference, a, b), MoonColor)
    val tw = 0.5f + 0.5f * sin(t * TWO_PI)
    drawCircle(MoonColor.copy(alpha = 0.35f + 0.65f * tw), radius = r * 0.08f, center = Offset(c.x + r * 1.15f, c.y - r * 0.85f))
    drawCircle(MoonColor.copy(alpha = 1f - 0.65f * tw), radius = r * 0.06f, center = Offset(c.x + r * 0.9f, c.y + r * 0.7f))
}

private fun DrawScope.drawWeather(kind: WeatherKind, isDay: Boolean, t: Float, pal: WxPal) {
    val s = size.minDimension
    val drift = sin(t * TWO_PI) * s * 0.025f
    when (kind) {
        WeatherKind.CLEAR -> {
            if (isDay) drawSun(Offset(s * 0.5f, s * 0.5f), s * 0.2f, t)
            else drawMoon(Offset(s * 0.45f, s * 0.5f), s * 0.26f, t)
        }
        WeatherKind.PARTLY -> {
            if (isDay) drawSun(Offset(s * 0.36f, s * 0.36f), s * 0.15f, t)
            else drawMoon(Offset(s * 0.34f, s * 0.36f), s * 0.2f, t)
            drawCloud(Offset(s * 0.54f + drift, s * 0.6f), s * 0.72f, pal.cloud)
        }
        WeatherKind.CLOUDY -> {
            drawCloud(Offset(s * 0.62f - drift, s * 0.38f), s * 0.5f, pal.dim)
            drawCloud(Offset(s * 0.46f + drift, s * 0.58f), s * 0.72f, pal.cloud)
        }
        WeatherKind.FOG -> {
            drawCloud(Offset(s * 0.5f + drift, s * 0.34f), s * 0.7f, pal.dim)
            for (i in 0 until 3) {
                val off = sin((t + i * 0.33f) * TWO_PI) * s * 0.05f
                val y = s * (0.66f + i * 0.12f)
                drawLine(pal.cloud.copy(alpha = 0.8f), Offset(s * 0.2f + off, y), Offset(s * 0.8f + off, y), strokeWidth = s * 0.05f, cap = StrokeCap.Round)
            }
        }
        WeatherKind.RAIN -> {
            drawCloud(Offset(s * 0.5f + drift, s * 0.38f), s * 0.7f, pal.dark)
            for (i in 0 until 5) {
                val p = (t * 2f + i * 0.2f) % 1f
                val x = s * (0.3f + i * 0.1f) - p * s * 0.04f
                val y = s * 0.66f + p * s * 0.26f
                drawLine(RainColor.copy(alpha = 1f - p * 0.8f), Offset(x, y), Offset(x - s * 0.03f, y + s * 0.09f), strokeWidth = s * 0.04f, cap = StrokeCap.Round)
            }
        }
        WeatherKind.SNOW -> {
            drawCloud(Offset(s * 0.5f + drift, s * 0.38f), s * 0.7f, pal.dim)
            for (i in 0 until 5) {
                val p = (t + i * 0.2f) % 1f
                val x = s * (0.3f + i * 0.1f) + sin((t + i * 0.2f) * TWO_PI) * s * 0.02f
                val y = s * 0.68f + p * s * 0.26f
                drawCircle(pal.snow.copy(alpha = 1f - p * 0.7f), radius = s * 0.032f, center = Offset(x, y))
            }
        }
        WeatherKind.STORM -> {
            drawCloud(Offset(s * 0.5f + drift, s * 0.36f), s * 0.7f, pal.dark)
            val flash = if (t < 0.12f || (t > 0.22f && t < 0.30f)) 1f else 0.35f
            val bolt = Path().apply {
                moveTo(s * 0.54f, s * 0.58f)
                lineTo(s * 0.40f, s * 0.78f)
                lineTo(s * 0.49f, s * 0.78f)
                lineTo(s * 0.43f, s * 0.96f)
                lineTo(s * 0.62f, s * 0.70f)
                lineTo(s * 0.52f, s * 0.70f)
                lineTo(s * 0.60f, s * 0.58f)
                close()
            }
            drawPath(bolt, BoltColor.copy(alpha = flash))
        }
    }
}

// ---------------------------------------------------------------- виджет и диалоги

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WeatherWidget(
    weather: WeatherData?,
    failed: Boolean,
    cityName: String,
    accent: Color,
    fahrenheit: Boolean,
    animated: Boolean,
    speed: Float,
    compact: Boolean = false,
    onClick: () -> Unit
) {
    val skin = LocalSkin.current
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isActive = isFocused || isHovered
    val reeloCompact = compact && skin.shell == Shell.REELO_CINEMA

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .width(if (reeloCompact) 104.dp else if (compact) 150.dp else 240.dp)
            .then(
                if (reeloCompact) Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (isActive) Color.White.copy(alpha = 0.12f) else Color.Transparent)
                else Modifier.skinSurface(skin, isActive, accent, cornerDp = minOf(skin.corner, 14))
            )
            .hoverable(interactionSource)
            .combinedClickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .padding(horizontal = if (reeloCompact) 3.dp else 14.dp, vertical = if (reeloCompact) 4.dp else 10.dp)
    ) {
        if (weather != null) {
            WeatherIcon(
                kind = weatherKind(weather.code),
                isDay = weather.isDay,
                modifier = Modifier.size(if (reeloCompact) 30.dp else 52.dp),
                animated = animated,
                speed = speed,
                light = skin.isLight
            )
            Spacer(Modifier.width(if (reeloCompact) 6.dp else 10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    fmtTemp(weather.temp, fahrenheit),
                    color = skin.text,
                    fontSize = if (reeloCompact) 17.sp else 26.sp,
                    fontFamily = skin.heading,
                    fontWeight = skin.headingWeight
                )
                if (!compact) {
                    Text(weatherText(weather.code), color = skin.dim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(weather.city, color = skin.faint, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        } else {
            Column(modifier = Modifier.weight(1f)) {
                Text(skin.label("Погода"), color = skin.faint, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = skin.tracking.sp)
                Text(if (failed) "Нет данных" else "Загрузка…", color = skin.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                if (!reeloCompact) Text(cityName, color = skin.dim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
fun WeatherDialog(
    weather: WeatherData,
    accent: Color,
    fahrenheit: Boolean,
    animated: Boolean,
    speed: Float,
    onChangeCity: () -> Unit,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit,
    refreshing: Boolean = false,
    refreshError: String = "",
    lastUpdatedAt: Long = 0L
) {
    val skin = LocalSkin.current
    val updatedLabel = remember(lastUpdatedAt) {
        if (lastUpdatedAt > 0L) "Последнее обновление · " + SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(lastUpdatedAt))
        else "Данные ещё не обновлялись"
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            modifier = Modifier
                .width(760.dp)
                .skinSurface(skin, false, accent, cornerDp = minOf(skin.corner, 18), opaque = true)
                .padding(24.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                WeatherIcon(
                    kind = weatherKind(weather.code),
                    isDay = weather.isDay,
                    modifier = Modifier.size(96.dp),
                    animated = animated,
                    speed = speed,
                    light = skin.isLight
                )
                Spacer(Modifier.width(18.dp))
                Column {
                    Text(weather.city, color = skin.faint, fontSize = 14.sp)
                    Text(
                        fmtTemp(weather.temp, fahrenheit),
                        color = skin.text,
                        fontSize = 48.sp,
                        fontFamily = skin.heading,
                        fontWeight = skin.headingWeight
                    )
                    Text(weatherText(weather.code), color = accent, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text(
                        "Ощущается как ${fmtTemp(weather.feels, fahrenheit)} • Ветер ${weather.windMs} м/с",
                        color = skin.dim,
                        fontSize = 13.sp
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                weather.days.forEach { d ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(d.label, color = skin.dim, fontSize = 13.sp)
                        WeatherIcon(
                            kind = weatherKind(d.code),
                            isDay = true,
                            modifier = Modifier.size(40.dp),
                            animated = false,
                            light = skin.isLight
                        )
                        Text("${fmtTemp(d.max, fahrenheit)} / ${fmtTemp(d.min, fahrenheit)}", color = skin.text, fontSize = 13.sp)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Box(Modifier.size(7.dp).clip(RoundedCornerShape(50)).background(
                    when { refreshing -> accent; refreshError.isNotBlank() -> Color(0xFFFF7777); else -> Color(0xFF55C98A) }
                ))
                Spacer(Modifier.width(8.dp))
                Text(
                    when { refreshing -> "Обновляю прогноз…"; refreshError.isNotBlank() -> "Не удалось обновить: $refreshError"; else -> updatedLabel },
                    color = if (refreshError.isNotBlank()) Color(0xFFFF9292) else skin.dim,
                    fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.weight(1f)) { ModalMenuButton("Сменить город", accent, onChangeCity) }
                Box(Modifier.weight(1f)) { ModalMenuButton(if (refreshing) "Обновляю…" else "Обновить", accent) { if (!refreshing) onRefresh() } }
                Box(Modifier.weight(1f)) { ModalMenuButton("Закрыть", accent, onDismiss) }
            }
        }
    }
}


@Composable
fun WeatherUnavailableDialog(
    cityName: String,
    refreshing: Boolean,
    refreshError: String,
    onRefresh: () -> Unit,
    onChangeCity: () -> Unit,
    onDismiss: () -> Unit
) {
    val skin = LocalSkin.current
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            modifier = Modifier.width(560.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xF21A1F28))
                .border(1.dp, skin.line.copy(alpha = .8f), RoundedCornerShape(20.dp))
                .padding(24.dp)
        ) {
            Text("ПОГОДА", color = skin.accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp)
            Text(cityName, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
            Text(
                when {
                    refreshing -> "Загружаю прогноз…"
                    refreshError.isNotBlank() -> "Не удалось получить прогноз: $refreshError"
                    else -> "Данные о погоде пока недоступны"
                },
                color = if (refreshError.isNotBlank()) Color(0xFFFF9292) else Color(0xFFADB5C1),
                fontSize = 13.sp,
                modifier = Modifier.padding(top = 12.dp, bottom = 22.dp)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                WeatherUnavailableAction("ОБНОВИТЬ", skin.accent, !refreshing, onRefresh, Modifier.weight(1f))
                WeatherUnavailableAction("СМЕНИТЬ ГОРОД", skin.accent, true, onChangeCity, Modifier.weight(1f))
                WeatherUnavailableAction("ЗАКРЫТЬ", skin.accent, true, onDismiss, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun WeatherUnavailableAction(
    label: String,
    accent: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier.clip(RoundedCornerShape(10.dp))
            .background(if (enabled) accent.copy(alpha = .15f) else Color.White.copy(alpha = .04f))
            .border(1.dp, if (enabled) accent.copy(alpha = .48f) else Color.White.copy(alpha = .08f), RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .focusable(enabled = enabled)
            .padding(horizontal = 10.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = if (enabled) Color.White else Color(0xFF78818E), fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun CityPickerDialog(accent: Color, onPick: (CityPick) -> Unit, onDismiss: () -> Unit) {
    val skin = LocalSkin.current
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<CityPick>>(emptyList()) }
    var status by remember { mutableStateOf("") }

    LaunchedEffect(query) {
        if (query.trim().length < 2) {
            results = emptyList()
            status = ""
            return@LaunchedEffect
        }
        delay(600) // ждём, пока человек допечатает на экранной клавиатуре
        status = "Поиск…"
        try {
            val r = WeatherRepo.searchCity(query)
            results = r
            status = if (r.isEmpty()) "Ничего не найдено" else ""
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            results = emptyList()
            status = "Нет сети или сервис недоступен"
        }
    }

    val shown = if (query.trim().length < 2) popularCities else results

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            modifier = Modifier
                .width(520.dp)
                .skinSurface(skin, false, accent, cornerDp = minOf(skin.corner, 18), opaque = true)
                .padding(24.dp)
        ) {
            Text("Выбор города", color = skin.text, fontSize = 20.sp, fontFamily = skin.heading, fontWeight = skin.headingWeight)
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                placeholder = { Text("Начните вводить название…") },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = skin.text,
                    unfocusedTextColor = skin.text,
                    focusedBorderColor = accent,
                    unfocusedBorderColor = skin.line,
                    cursorColor = accent,
                    focusedPlaceholderColor = skin.faint,
                    unfocusedPlaceholderColor = skin.faint
                ),
                modifier = Modifier.fillMaxWidth()
            )
            if (status.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text(status, color = skin.faint, fontSize = 13.sp)
            }
            Spacer(Modifier.height(10.dp))
            LazyColumn(
                modifier = Modifier.heightIn(max = 260.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(vertical = 4.dp)
            ) {
                items(shown) { c ->
                    val title = if (c.subtitle.isBlank()) c.name else "${c.name} — ${c.subtitle}"
                    ModalMenuButton(title, accent) { onPick(c) }
                }
            }
            Spacer(Modifier.height(10.dp))
            ModalMenuButton("Закрыть", accent, onDismiss)
        }
    }
}
