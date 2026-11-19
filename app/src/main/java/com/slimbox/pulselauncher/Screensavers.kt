package com.slimbox.pulselauncher

import android.net.Uri
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Scale
import kotlinx.coroutines.delay
import java.util.Calendar
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

private const val TWO_PI_S = 6.2831855f

/**
 * Заставка. Любая клавиша пульта возвращает на главную.
 * Все варианты медленно двигаются, чтобы не выжигать экран.
 */
@Composable
fun ScreensaverScreen(
    mode: ScreensaverMode,
    timeStr: String,
    dateStr: String,
    weather: WeatherData?,
    fahrenheit: Boolean,
    accent: Color,
    skin: Skin,
    speed: Float,
    bgSources: List<String>,
    targetW: Int,
    targetH: Int,
    loader: ImageLoader,
    onExit: () -> Unit
) {
    val focusRequester = remember { FocusRequester() }
    // Без фокусируемого элемента пульт не доставляет клавиши — выйти можно было бы только Back
    LaunchedEffect(Unit) {
        delay(80)
        try { focusRequester.requestFocus() } catch (_: Exception) { }
    }
    val effective = if (mode == ScreensaverMode.PHOTOS && bgSources.isEmpty()) ScreensaverMode.SPACE else mode
    val weatherLine = weather?.let { "${fmtTemp(it.temp, fahrenheit)} · ${weatherText(it.code)} · ${it.city}" } ?: ""

    Box(
        modifier = Modifier
            .fillMaxSize()
            .focusRequester(focusRequester)
            .focusable()
            .onKeyEvent { e ->
                if (e.type == KeyEventType.KeyDown) { onExit(); true } else false
            }
    ) {
        when (effective) {
            ScreensaverMode.DRIFT -> {
                Box(Modifier.fillMaxSize().background(skin.bg.copy(alpha = 0.92f)))
                DriftClock(timeStr, dateStr, weatherLine, accent, skin)
            }
            ScreensaverMode.SHELL -> {
                SkinBackdrop(skin, true, speed)
                DriftClock(timeStr, dateStr, weatherLine, accent, skin)
            }
            ScreensaverMode.SPACE -> SpaceSaver(timeStr, dateStr, accent, skin, speed)
            ScreensaverMode.ANALOG -> AnalogSaver(dateStr, weatherLine, accent, skin)
            ScreensaverMode.WEATHER -> WeatherSaver(timeStr, dateStr, weather, fahrenheit, skin, speed)
            ScreensaverMode.PHOTOS -> PhotoSaver(bgSources, targetW, targetH, loader, timeStr, dateStr, skin)
        }
    }
}

// Часы медленно «плавают» по экрану
@Composable
private fun DriftClock(timeStr: String, dateStr: String, weatherLine: String, accent: Color, skin: Skin) {
    val drift by rememberInfiniteTransition(label = "Drift").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(120000, easing = LinearEasing), RepeatMode.Restart),
        label = "DriftT"
    )
    Box(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .offset {
                    IntOffset(
                        (sin(drift * TWO_PI_S) * 90.dp.toPx()).toInt(),
                        (sin(drift * TWO_PI_S * 2f + 1f) * 50.dp.toPx()).toInt()
                    )
                },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(timeStr, color = skin.text, fontSize = (skin.clockSize * 1.8f).sp, fontFamily = skin.heading, fontWeight = skin.clockWeight)
            Text(dateStr, color = skin.dim, fontSize = 22.sp, letterSpacing = skin.tracking.sp)
            if (weatherLine.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(weatherLine, color = accent, fontSize = 20.sp, fontWeight = FontWeight.Medium)
            }
            Spacer(Modifier.height(28.dp))
            Text("Нажмите любую кнопку", color = skin.faint, fontSize = 13.sp)
        }
    }
}

// Полёт сквозь звёзды: звёзды медленно разлетаются от центра, в центре — маленькие часы
private data class SaverStar(
    val x: Float,
    val y: Float,
    val radius: Float,
    val speed: Float,
    val phase: Float
)

// Спокойная ambient-заставка: звёзды дрейфуют, а не вылетают из центра.
// Координаты звёзд создаются один раз, в кадре меняется только их положение.
@Composable
private fun SpaceSaver(timeStr: String, dateStr: String, accent: Color, skin: Skin, speed: Float) {
    val stars = remember {
        List(112) { i ->
            SaverStar(
                x = (i * 0.618034f + 0.17f) % 1f,
                y = (i * 0.754877f + 0.31f) % 1f,
                radius = 0.55f + (i % 4) * 0.38f,
                speed = 0.0025f + (i % 5) * 0.0011f,
                phase = i * 0.713f
            )
        }
    }
    val phase = rememberInfiniteTransition(label = "AmbientStars").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            tween((150000 / speed).toInt(), easing = LinearEasing),
            RepeatMode.Restart
        ),
        label = "AmbientStarsPhase"
    )
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val cx = w * 0.5f
            val cy = h * 0.46f
            val p = phase.value
            drawRect(
                Brush.verticalGradient(
                    listOf(Color(0xFF080D1C), Color(0xFF070B17), Color(0xFF02040B))
                )
            )
            val glowRadius = maxOf(w, h) * 0.62f
            drawCircle(
                Brush.radialGradient(
                    listOf(accent.copy(alpha = 0.16f), Color(0x222D4C8A), Color.Transparent),
                    center = Offset(cx, cy),
                    radius = glowRadius
                ),
                radius = glowRadius,
                center = Offset(cx, cy)
            )
            for (ring in 0..2) {
                drawCircle(
                    Color.White.copy(alpha = 0.035f - ring * 0.007f),
                    radius = h * (0.24f + ring * 0.105f),
                    center = Offset(cx, cy),
                    style = Stroke(1.dp.toPx())
                )
            }
            stars.forEach { star ->
                val driftX = sin(p * TWO_PI_S + star.phase) * w * 0.0035f
                val x = (star.x * w + driftX).coerceIn(0f, w)
                val y = ((star.y + p * star.speed) % 1f) * h
                val twinkle = 0.28f + 0.42f * (0.5f + 0.5f * sin(p * TWO_PI_S * 2f + star.phase))
                drawCircle(
                    Color.White.copy(alpha = twinkle),
                    radius = star.radius.dp.toPx(),
                    center = Offset(x, y)
                )
            }
            drawCircle(accent.copy(alpha = 0.75f), radius = 2.dp.toPx(), center = Offset(cx, cy))
        }
        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                "SHADOW  /  PULSE",
                color = accent.copy(alpha = 0.82f),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 4.sp
            )
            Spacer(Modifier.height(18.dp))
            Text(
                timeStr,
                color = Color.White.copy(alpha = 0.96f),
                fontSize = 92.sp,
                fontFamily = skin.heading,
                fontWeight = FontWeight.Light
            )
            Spacer(Modifier.height(8.dp))
            Box(
                Modifier.size(width = 54.dp, height = 2.dp)
                    .background(Brush.horizontalGradient(listOf(Color.Transparent, accent, Color.Transparent)))
            )
            Spacer(Modifier.height(14.dp))
            Text(
                dateStr,
                color = Color.White.copy(alpha = 0.62f),
                fontSize = 19.sp,
                letterSpacing = 1.2.sp
            )
            Spacer(Modifier.height(30.dp))
            Text(
                "Нажмите любую кнопку",
                color = Color.White.copy(alpha = 0.36f),
                fontSize = 12.sp,
                letterSpacing = 0.6.sp
            )
        }
    }
}

// Аналоговые часы с плавной секундной стрелкой
@Composable
private fun AnalogSaver(dateStr: String, weatherLine: String, accent: Color, skin: Skin) {
    val nowMs = remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMs.longValue = System.currentTimeMillis()
            delay(100)
        }
    }
    val cal = remember { Calendar.getInstance() }
    val drift by rememberInfiniteTransition(label = "AnalogDrift").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(150000, easing = LinearEasing), RepeatMode.Restart),
        label = "AnalogDriftT"
    )
    Box(Modifier.fillMaxSize().background(skin.bg)) {
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .offset {
                    IntOffset(
                        (sin(drift * TWO_PI_S) * 50.dp.toPx()).toInt(),
                        (sin(drift * TWO_PI_S * 2f + 1f) * 30.dp.toPx()).toInt()
                    )
                },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Canvas(Modifier.size(320.dp)) {
                cal.timeInMillis = nowMs.longValue
                val s = cal.get(Calendar.SECOND) + cal.get(Calendar.MILLISECOND) / 1000f
                val m = cal.get(Calendar.MINUTE) + s / 60f
                val h = (cal.get(Calendar.HOUR) % 12) + m / 60f
                val c = Offset(size.width / 2, size.height / 2)
                val r = min(size.width, size.height) / 2 - 4.dp.toPx()
                drawCircle(skin.line, radius = r, center = c, style = Stroke(2.dp.toPx()))
                for (i in 0 until 60) {
                    val a = i * TWO_PI_S / 60f - TWO_PI_S / 4f
                    val big = i % 5 == 0
                    val len = if (big) r * 0.12f else r * 0.05f
                    drawLine(
                        skin.text.copy(alpha = if (big) 0.95f else 0.45f),
                        Offset(c.x + cos(a) * (r - len), c.y + sin(a) * (r - len)),
                        Offset(c.x + cos(a) * r * 0.97f, c.y + sin(a) * r * 0.97f),
                        strokeWidth = (if (big) 3f else 1.5f).dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
                fun hand(angle: Float, len: Float, width: Float, color: Color, tail: Float = 0f) {
                    val a = angle - TWO_PI_S / 4f
                    drawLine(
                        color,
                        Offset(c.x - cos(a) * tail, c.y - sin(a) * tail),
                        Offset(c.x + cos(a) * len, c.y + sin(a) * len),
                        strokeWidth = width.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
                hand(h / 12f * TWO_PI_S, r * 0.50f, 7f, skin.text)
                hand(m / 60f * TWO_PI_S, r * 0.78f, 4.5f, skin.text)
                hand(s / 60f * TWO_PI_S, r * 0.88f, 2f, accent, tail = r * 0.15f)
                drawCircle(accent, radius = 6.dp.toPx(), center = c)
            }
            Spacer(Modifier.height(18.dp))
            Text(dateStr, color = skin.dim, fontSize = 20.sp, letterSpacing = skin.tracking.sp)
            if (weatherLine.isNotBlank()) {
                Text(weatherLine, color = accent, fontSize = 18.sp)
            }
        }
    }
}

// Погода как картина: небо, осадки и крупная температура
@Composable
private fun WeatherSaver(timeStr: String, dateStr: String, weather: WeatherData?, fahrenheit: Boolean, skin: Skin, speed: Float) {
    val drift by rememberInfiniteTransition(label = "WxDrift").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(150000, easing = LinearEasing), RepeatMode.Restart),
        label = "WxDriftT"
    )
    Box(Modifier.fillMaxSize()) {
        WeatherBackground(weather, speed, true)
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.22f)))
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .offset {
                    IntOffset(
                        (sin(drift * TWO_PI_S) * 50.dp.toPx()).toInt(),
                        (sin(drift * TWO_PI_S * 2f + 1f) * 30.dp.toPx()).toInt()
                    )
                },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (weather != null) {
                WeatherIcon(
                    kind = weatherKind(weather.code),
                    isDay = weather.isDay,
                    modifier = Modifier.size(170.dp),
                    animated = true,
                    speed = speed
                )
                Text(fmtTemp(weather.temp, fahrenheit), color = Color.White, fontSize = 110.sp, fontWeight = FontWeight.Light)
                Text(weatherText(weather.code), color = Color.White.copy(alpha = 0.85f), fontSize = 26.sp)
                Text(weather.city, color = Color.White.copy(alpha = 0.6f), fontSize = 18.sp)
            } else {
                Text("Погода загружается…", color = Color.White.copy(alpha = 0.7f), fontSize = 22.sp)
            }
            Spacer(Modifier.height(24.dp))
            Text("$timeStr  ·  $dateStr", color = Color.White.copy(alpha = 0.7f), fontSize = 18.sp)
        }
    }
}

// Слайд-шоу из своих картинок: медленный наезд камеры (Ken Burns) и плавная смена кадров
@Composable
private fun PhotoSaver(
    sources: List<String>,
    targetW: Int,
    targetH: Int,
    loader: ImageLoader,
    timeStr: String,
    dateStr: String,
    skin: Skin
) {
    var idx by remember(sources) { mutableStateOf(0) }
    LaunchedEffect(sources) {
        if (sources.size > 1) {
            while (true) {
                delay(14000)
                idx = (idx + 1) % sources.size
            }
        }
    }
    val ctx = LocalContext.current
    val drift by rememberInfiniteTransition(label = "PhotoDrift").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(150000, easing = LinearEasing), RepeatMode.Restart),
        label = "PhotoDriftT"
    )
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Crossfade(targetState = sources.getOrNull(idx), animationSpec = tween(1600), label = "PhotoSwap") { src ->
            if (src != null) {
                val sc = rememberInfiniteTransition(label = "KenBurns").animateFloat(
                    initialValue = 1f,
                    targetValue = 1.14f,
                    animationSpec = infiniteRepeatable(tween(16000, easing = LinearEasing), RepeatMode.Reverse),
                    label = "KenBurnsT"
                )
                val request = remember(src, targetW, targetH) {
                    ImageRequest.Builder(ctx).data(Uri.parse(src)).size(targetW, targetH).scale(Scale.FILL).build()
                }
                AsyncImage(
                    model = request,
                    imageLoader = loader,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val scale = sc.value
                            scaleX = scale
                            scaleY = scale
                            translationX = (scale - 1f) * size.width * 0.25f
                        }
                )
            }
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.7f))
            )
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 64.dp, bottom = 56.dp)
                .offset {
                    IntOffset(
                        (sin(drift * TWO_PI_S) * 24.dp.toPx()).toInt(),
                        (sin(drift * TWO_PI_S * 2f + 1f) * 12.dp.toPx()).toInt()
                    )
                }
        ) {
            Text(timeStr, color = Color.White, fontSize = 72.sp, fontFamily = skin.heading, fontWeight = FontWeight.Light)
            Text(dateStr, color = Color.White.copy(alpha = 0.8f), fontSize = 20.sp, letterSpacing = skin.tracking.sp)
        }
    }
}
