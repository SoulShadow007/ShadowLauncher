package com.slimbox.pulselauncher

import android.net.Uri
import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import android.view.KeyEvent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Scale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private const val TWO_PI = 6.2831855f

// ============================================================ токены оболочки

val LocalSkin = compositionLocalOf { skinFor(Shell.GRAPHITE) }

/** Читаемый цвет текста поверх заливки [c]. */
fun onColorFor(c: Color): Color = if (c.luminance() > 0.5f) Color(0xFF0B0B0B) else Color(0xFFFFFBF2)

/** Ориентировочная ширина блока навигации (dp) — чтобы верхняя панель не теряла кнопки. */
fun navWidthEstimate(nav: NavStyle): Int = when (nav) {
    NavStyle.UNDERLINE -> 380
    NavStyle.BLOCK -> 420
    NavStyle.SPACED -> 460
    NavStyle.GLASS -> 420
    NavStyle.TICKET -> 450
}

/**
 * Поверхность элемента в стиле оболочки: фон, рамка, «жёсткая тень», кольцо и т.д.
 * [fill] — сплошная заливка (для нажатых кнопок), [opaque] — непрозрачный фон (для окон).
 */
fun Modifier.skinSurface(
    skin: Skin,
    active: Boolean,
    accent: Color,
    cornerDp: Int = skin.corner,
    fill: Color? = null,
    opaque: Boolean = false
): Modifier {
    val shape = skin.shape(cornerDp)
    val fillMod = if (fill != null) Modifier.background(fill, shape) else Modifier
    return when (skin.focus) {
        FocusStyle.UNDERLINE -> this
            .clip(shape)
            .background(
                if (opaque) skin.surface
                else if (active) skin.text.copy(alpha = 0.10f) else skin.text.copy(alpha = 0.04f)
            )
            .then(fillMod)
            .border(if (active) 1.5.dp else 1.dp, if (active) accent else skin.line, shape)

        FocusStyle.HARD_SHADOW -> this
            .drawBehind {
                val off = (if (active) skin.shadowDp * 2 else skin.shadowDp).dp.toPx()
                drawRoundRect(
                    color = if (active) accent else skin.ink,
                    topLeft = Offset(off, off),
                    size = size,
                    cornerRadius = CornerRadius(cornerDp.dp.toPx())
                )
            }
            .clip(shape)
            .background(skin.surface)
            .then(fillMod)
            .border(2.dp, skin.ink, shape)

        FocusStyle.FRAME -> this
            .clip(shape)
            .background(skin.surface)
            .then(fillMod)
            .border(if (active) 1.5.dp else 1.dp, if (active) accent else skin.line, shape)
            .drawWithContent {
                drawContent()
                if (active) {
                    val inset = 6.dp.toPx()
                    drawRect(
                        color = accent.copy(alpha = 0.55f),
                        topLeft = Offset(inset, inset),
                        size = Size(size.width - inset * 2, size.height - inset * 2),
                        style = Stroke(1.dp.toPx())
                    )
                }
            }

        FocusStyle.RING -> this
            .then(
                if (active) Modifier.shadow(6.dp, shape, ambientColor = accent.copy(alpha = 0.42f), spotColor = accent.copy(alpha = 0.32f)) else Modifier
            )
            .clip(shape)
            .background(skin.surface)
            .then(fillMod)
            .border(if (active) 3.dp else 1.dp, if (active) skin.text else skin.line, shape)

        FocusStyle.SHADOW_LIFT -> this
            .shadow(
                if (active) 8.dp else 3.dp,
                shape,
                ambientColor = Color.Black,
                spotColor = Color.Black
            )
            .clip(shape)
            // фон непрозрачный: сквозь полупрозрачный фон просвечивала тень прямоугольником
            .background(if (opaque) skin.surface else lerp(skin.surface, skin.text, if (active) 0.16f else 0.05f))
            .then(fillMod)

        FocusStyle.FRAME_THICK -> this
            .clip(shape)
            .background(skin.surface)
            .then(fillMod)
            .border(if (active) 4.dp else 1.dp, if (active) accent else skin.line, shape)

        FocusStyle.MARQUEE -> this
            .then(
                if (active) Modifier.shadow(6.dp, shape, ambientColor = accent.copy(alpha = 0.38f), spotColor = accent.copy(alpha = 0.28f)) else Modifier
            )
            .clip(shape)
            .background(skin.surface)
            .then(fillMod)
            .border(if (active) 2.dp else 1.dp, if (active) accent else skin.line, shape)

        FocusStyle.GLOW -> this
            .then(
                if (active) Modifier.shadow(7.dp, shape, ambientColor = accent.copy(alpha = 0.42f), spotColor = accent.copy(alpha = 0.30f)) else Modifier
            )
            .clip(shape)
            .background(skin.surface)
            .then(fillMod)
            .border(if (active) 2.5.dp else 1.dp, if (active) accent else skin.line, shape)
    }
}

// ============================================================ фон

@Composable
fun ThemeBackground(
    skin: Skin,
    bgMode: BgMode,
    speed: Float,
    animated: Boolean,
    dim: Float,
    bgSources: List<String>,
    slideMs: Long,
    targetW: Int,
    targetH: Int,
    gifLoader: ImageLoader,
    videoUri: String,
    weather: WeatherData?
) {
    Box(Modifier.fillMaxSize()) {
        val customEmpty = bgMode == BgMode.CUSTOM && bgSources.isEmpty() && videoUri.isBlank()
        if (bgMode == BgMode.SKIN || customEmpty) {
            Crossfade(
                targetState = skin.shell,
                animationSpec = tween(460, easing = FastOutSlowInEasing),
                label = "ThemeTransition"
            ) { shell ->
                SkinBackdrop(skinFor(shell), animated, speed)
            }
        } else {
            if (bgMode == BgMode.WEATHER) {
                WeatherBackground(weather, speed, animated)
            } else {
                if (videoUri.isNotBlank()) VideoBackground(videoUri) else CustomBackground(bgSources, slideMs, targetW, targetH, gifLoader)
            }
            // вуаль цвета оболочки: текст читается и на картинке, и на светлых оболочках
            Box(Modifier.fillMaxSize().background(skin.bg.copy(alpha = if (skin.isLight) 0.80f else 0.42f)))
        }
        if (dim > 0f) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = dim)))
    }
}

// Локальный видеофон на Media3: аппаратное декодирование, бесшумный loop и освобождение ресурсов.
@Composable
private fun VideoBackground(source: String) {
    val context = LocalContext.current
    var playbackFailed by remember(source) { mutableStateOf(false) }
    val player = remember(source) {
        ExoPlayer.Builder(context.applicationContext).build().apply {
            repeatMode = Player.REPEAT_MODE_ONE
            volume = 0f
            setMediaItem(MediaItem.fromUri(Uri.parse(source)))
            playWhenReady = true
            prepare()
        }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                playbackFailed = true
                Log.e("SlimBoxVideo", "Video background failed: $source", error)
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    if (playbackFailed) {
        // Не оставляем зависший PlayerView с чёрным кадром и освобождаем декодер.
        Box(Modifier.fillMaxSize().background(Color.Black))
    } else {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { viewContext ->
                PlayerView(viewContext).apply {
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                    this.player = player
                }
            },
            update = { view ->
                if (view.player !== player) view.player = player
            }
        )
    }
}

// Свои картинки: одна или целая папка с плавной сменой через заданный интервал
@Composable
private fun CustomBackground(sources: List<String>, intervalMs: Long, targetW: Int, targetH: Int, loader: ImageLoader) {
    var idx by remember(sources) { mutableStateOf(0) }
    LaunchedEffect(sources, intervalMs) {
        if (sources.size > 1) {
            while (true) {
                delay(intervalMs)
                idx = (idx + 1) % sources.size
            }
        }
    }
    val current = sources.getOrNull(idx)
    val ctx = LocalContext.current
    Crossfade(targetState = current, animationSpec = tween(1400), label = "CustomBg") { src ->
        if (src != null) {
            // Декодируем в реальном разрешении экрана (раньше было 1280×720 и картинка «мылилась» при растяжении).
            // Если файл больше экрана — уменьшаем до экрана, меньше — не растягиваем при декодировании.
            val request = remember(src, targetW, targetH) {
                ImageRequest.Builder(ctx)
                    .data(Uri.parse(src))
                    .size(targetW, targetH)
                    .scale(Scale.FILL)
                    .build()
            }
            AsyncImage(
                model = request,
                imageLoader = loader,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

// Рисунок оболочки. Движение — только у оболочек, где оно красиво; остальные рисуются один раз.
// Все циклы целочисленные, поэтому зацикливание бесшовное.
@Composable
internal fun SkinBackdrop(skin: Skin, animated: Boolean, speed: Float) {
    val dynamic = animated && when (skin.shell) {
        Shell.DECO, Shell.CINEMA, Shell.OCEAN, Shell.PLAYSTATION, Shell.TVOS -> true
        else -> false
    }
    val t: State<Float> = if (dynamic) {
        rememberInfiniteTransition(label = "Backdrop").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween((90000 / speed).toInt(), easing = LinearEasing), RepeatMode.Restart),
            label = "BackdropT"
        )
    } else {
        remember { mutableStateOf(0f) }
    }
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val tv = t.value
        val pi = Math.PI.toFloat()
        val top = skin.bgTop
        if (top != null) {
            drawRect(Brush.verticalGradient(listOf(top, skin.bgBottom ?: skin.bg)))
        } else {
            drawRect(skin.bg)
        }
        when (skin.shell) {
            Shell.GRAPHITE -> {
                // чуть светлее сверху: «свет из окна», без цветных пятен
                drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.04f), Color.Transparent), endY = h * 0.55f))
            }
            Shell.DECO -> {
                // веер лучей медленно «проворачивается», дуги мерцают
                val c = Offset(w / 2, h * 1.08f)
                for (i in -1..41) {
                    val a = pi + (i + tv) * (pi / 40f)
                    drawLine(
                        skin.accent.copy(alpha = 0.10f),
                        c,
                        Offset(c.x + cos(a) * w, c.y + sin(a) * w),
                        strokeWidth = 1.dp.toPx()
                    )
                }
                val shimmer = 0.08f + 0.05f * sin(tv * TWO_PI * 3f)
                for (k in 1..3) {
                    drawCircle(skin.accent.copy(alpha = shimmer), radius = h * 0.28f * k, center = c, style = Stroke(1.dp.toPx()))
                }
            }
            Shell.CINEMA -> {
                // складки бархатного занавеса
                val n = 36
                val sw = w / n
                for (i in 0 until n) {
                    val a = 0.20f * (0.5f + 0.5f * sin(i * 1.7f))
                    drawRect(Color.Black.copy(alpha = a), Offset(i * sw, 0f), Size(sw + 1f, h))
                }
                drawRect(Color.Black.copy(alpha = 0.45f), Offset(0f, 0f), Size(w, h * 0.06f))
                // луч проектора покачивается, в нём плавает пыль
                val sway = sin(tv * TWO_PI * 3f) * w * 0.04f
                val cone = androidx.compose.ui.graphics.Path().apply {
                    moveTo(w * 0.5f, -h * 0.05f)
                    lineTo(w * 0.5f - w * 0.34f + sway, h)
                    lineTo(w * 0.5f + w * 0.34f + sway, h)
                    close()
                }
                drawPath(cone, Brush.verticalGradient(listOf(skin.accent.copy(alpha = 0.11f), Color.Transparent), startY = 0f, endY = h))
                for (i in 0 until 18) {
                    val gx = (i * 0.618034f) % 1f
                    val k = 2 + (i % 3)
                    val ph = (tv * k + i * 0.173f) % 1f
                    val x = w * (0.28f + 0.44f * gx) + sin((tv * k + i) * TWO_PI) * w * 0.01f
                    val y = h * (1f - ph)
                    drawCircle(
                        skin.accent.copy(alpha = 0.35f * sin(ph * pi)),
                        radius = (1.2f + (i % 3) * 0.6f).dp.toPx(),
                        center = Offset(x, y)
                    )
                }
            }
            Shell.REELO_CINEMA -> {
                // Спокойные цветовые ореолы вместо постоянной анимации — экономим GPU на ТВ-приставке.
                drawRect(
                    Brush.radialGradient(
                        listOf(Color(0x553F2A75), Color.Transparent),
                        center = Offset(w * 0.78f, h * 0.12f),
                        radius = w * 0.72f
                    )
                )
                drawRect(
                    Brush.radialGradient(
                        listOf(Color(0x332B153A), Color.Transparent),
                        center = Offset(w * 0.08f, h * 0.88f),
                        radius = w * 0.62f
                    )
                )
                drawRect(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.22f)),
                        startY = h * 0.45f,
                        endY = h
                    )
                )
            }
            Shell.OCEAN -> {
                // солнечные лучи сквозь воду и всплывающие пузырьки
                for (k in 0..2) {
                    val x0 = w * (0.2f + 0.3f * k) + sin((tv * 2f + k * 0.3f) * TWO_PI) * w * 0.03f
                    val ray = androidx.compose.ui.graphics.Path().apply {
                        moveTo(x0, 0f)
                        lineTo(x0 + w * 0.07f, 0f)
                        lineTo(x0 + w * 0.22f, h)
                        lineTo(x0 - w * 0.06f, h)
                        close()
                    }
                    drawPath(ray, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.07f), Color.Transparent), startY = 0f, endY = h))
                }
                for (i in 0 until 28) {
                    val gx = (i * 0.618034f) % 1f
                    val k = 2 + (i % 3)
                    val ph = (tv * k + i * 0.137f) % 1f
                    val x = gx * w + sin((tv * k + i) * TWO_PI) * w * 0.008f
                    val y = h * (1.05f - ph * 1.1f)
                    val r = (2f + (i % 4) * 1.6f).dp.toPx()
                    drawCircle(Color.White.copy(alpha = 0.05f), radius = r, center = Offset(x, y))
                    drawCircle(Color.White.copy(alpha = 0.22f), radius = r, center = Offset(x, y), style = Stroke(1.dp.toPx()))
                }
            }
            Shell.PLAYSTATION -> {
                // расходящиеся «волны» снизу слева
                val c = Offset(w * 0.2f, h * 1.25f)
                for (k in 0 until 5) {
                    val f = ((k + tv * 5f) % 5f) / 5f
                    drawCircle(
                        Color.White.copy(alpha = 0.07f * (1f - f)),
                        radius = h * 0.25f + f * h * 1.5f,
                        center = c,
                        style = Stroke(2.dp.toPx())
                    )
                }
            }
            Shell.TVOS -> {
                val cx = w * (0.5f + 0.25f * sin(tv * TWO_PI * 2f))
                drawCircle(
                    brush = Brush.radialGradient(listOf(Color.White.copy(alpha = 0.08f), Color.Transparent), center = Offset(cx, 0f), radius = w * 0.7f),
                    radius = w * 0.7f,
                    center = Offset(cx, 0f)
                )
            }
        }
    }
}

private fun weatherGradient(kind: WeatherKind?, day: Boolean): Pair<Color, Color> = when {
    kind == null -> Color(0xFF0B1026) to Color(0xFF03060F)
    kind == WeatherKind.CLEAR || kind == WeatherKind.PARTLY ->
        if (day) Color(0xFF1E5AA8) to Color(0xFF0B2545) else Color(0xFF0B1026) to Color(0xFF03060F)
    kind == WeatherKind.CLOUDY -> Color(0xFF3A4452) to Color(0xFF161B22)
    kind == WeatherKind.RAIN -> Color(0xFF27323F) to Color(0xFF0D1218)
    kind == WeatherKind.SNOW -> Color(0xFF5B6B80) to Color(0xFF1D2733)
    kind == WeatherKind.STORM -> Color(0xFF1B1F2B) to Color(0xFF07090E)
    else -> Color(0xFF59626E) to Color(0xFF1B2026)
}

// Фон по текущей погоде: цвет неба и неспешные капли или снежинки
@Composable
internal fun WeatherBackground(weather: WeatherData?, speed: Float, animated: Boolean) {
    val kind = weather?.let { weatherKind(it.code) }
    val day = weather?.isDay ?: false
    val (top, bottom) = weatherGradient(kind, day)
    val particles = kind == WeatherKind.RAIN || kind == WeatherKind.STORM || kind == WeatherKind.SNOW
    val isSnow = kind == WeatherKind.SNOW
    val t: State<Float> = if (animated && particles) {
        val ms = ((if (isSnow) 12000 else 3500) / speed).toInt()
        rememberInfiniteTransition(label = "WeatherBg").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(ms, easing = LinearEasing), RepeatMode.Restart),
            label = "WeatherBgT"
        )
    } else {
        remember { mutableStateOf(0f) }
    }
    Canvas(Modifier.fillMaxSize()) {
        drawRect(Brush.verticalGradient(listOf(top, bottom)))
        if (particles) {
            val w = size.width
            val h = size.height
            val tv = t.value
            for (i in 0 until 40) {
                val gx = (i * 0.618034f) % 1f
                val ph = (tv + i * 0.137f) % 1f
                val y = ph * (h + 40f) - 20f
                if (isSnow) {
                    val x = gx * w + sin((ph + gx) * TWO_PI) * w * 0.012f
                    drawCircle(Color.White.copy(alpha = 0.55f), radius = w * 0.0022f + (i % 3) * w * 0.0008f, center = Offset(x, y))
                } else {
                    val x = gx * w
                    drawLine(
                        Color(0xFFBFD7FF).copy(alpha = 0.30f),
                        Offset(x, y),
                        Offset(x - w * 0.004f, y + h * 0.035f),
                        strokeWidth = w * 0.0015f
                    )
                }
            }
        }
    }
}

// ============================================================ верхняя панель

@Composable
fun ClockBlock(
    timeStr: String,
    dateStr: String,
    greeting: String,
    skin: Skin,
    accent: Color,
    animated: Boolean,
    centered: Boolean = false
) {
    // двоеточие в часах мягко «дышит» раз в секунду
    var colonOn by remember { mutableStateOf(true) }
    LaunchedEffect(animated) {
        colonOn = true
        if (animated) {
            while (true) {
                delay(1000)
                colonOn = !colonOn
            }
        }
    }
    val timeText = remember(timeStr, colonOn, skin.text) {
        buildAnnotatedString {
            timeStr.forEach { ch ->
                if (ch == ':' && !colonOn) {
                    withStyle(SpanStyle(color = skin.text.copy(alpha = 0.25f))) { append(ch) }
                } else {
                    append(ch)
                }
            }
        }
    }
    Column(horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start) {
        if (greeting.isNotBlank()) {
            Text(
                skin.label(if (skin.prompt) "> $greeting" else greeting),
                color = accent,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = skin.tracking.sp,
                maxLines = 1
            )
        }
        Text(
            timeText,
            color = skin.text,
            fontSize = skin.clockSize.sp,
            fontFamily = skin.heading,
            fontWeight = skin.clockWeight,
            maxLines = 1
        )
        Text(skin.label(dateStr), color = skin.dim, fontSize = 16.sp, letterSpacing = skin.tracking.sp, maxLines = 1)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NavButton(text: String, selected: Boolean, skin: Skin, accent: Color, onClick: () -> Unit, focusRequester: FocusRequester? = null, downFocusRequester: FocusRequester? = null, onFocused: () -> Unit = {}) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isActive = isFocused
    val onAcc = onColorFor(accent)
    val activeProgress by animateFloatAsState(
        targetValue = if (selected || isActive) 1f else 0f,
        animationSpec = tween(260, easing = FastOutSlowInEasing),
        label = "NavActive"
    )
    val blockColor by animateColorAsState(
        targetValue = if (isActive) accent else if (selected) skin.ink else skin.surface,
        animationSpec = tween(240),
        label = "NavBlockColor"
    )
    val glassColor by animateColorAsState(
        targetValue = if (isActive) skin.text else if (selected) skin.text.copy(alpha = 0.22f) else Color.Transparent,
        animationSpec = tween(240),
        label = "NavGlassColor"
    )
    val click = Modifier
        .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
        .then(if (downFocusRequester != null) Modifier.focusProperties { down = downFocusRequester } else Modifier)
        .onFocusChanged { if (it.isFocused) onFocused() }
        .graphicsLayer {
            val scale = 1f + activeProgress * 0.025f
            scaleX = scale
            scaleY = scale
        }
        .hoverable(interactionSource)
        .combinedClickable(interactionSource = interactionSource, indication = null, onClick = onClick)

    when (skin.nav) {
        NavStyle.UNDERLINE -> Column(
            modifier = click.padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                skin.label(text),
                color = if (isActive) accent else if (selected) skin.text else skin.faint,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = skin.tracking.sp,
                maxLines = 1,
                softWrap = false
            )
            Spacer(Modifier.height(5.dp))
            Box(
                Modifier
                    .height(2.dp + 1.dp * activeProgress)
                    .width(28.dp * activeProgress)
                    .background(if (isActive) accent else skin.text)
            )
        }

        NavStyle.BLOCK -> Box(
            modifier = click
                .drawBehind {
                    val off = 3.dp.toPx()
                    drawRect(skin.ink, Offset(off, off), size)
                }
                .background(blockColor)
                .border(2.dp, skin.ink)
                .padding(horizontal = 14.dp, vertical = 7.dp)
        ) {
            Text(
                text,
                color = if (isActive) onAcc else if (selected) skin.surface else skin.text,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false
            )
        }

        NavStyle.SPACED -> Column(
            // ширина по тексту: иначе линия-подчёркивание занимает всё место и выталкивает соседние кнопки
            modifier = click.padding(horizontal = 12.dp, vertical = 6.dp).width(IntrinsicSize.Max),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                skin.label(text),
                color = if (isActive) accent else if (selected) skin.text else skin.faint,
                fontSize = 13.sp,
                fontWeight = FontWeight.Normal,
                letterSpacing = skin.tracking.sp,
                maxLines = 1,
                softWrap = false
            )
            Spacer(Modifier.height(5.dp))
            Box(
                Modifier
                    .height(1.dp)
                    .fillMaxWidth(if (selected || isActive) 1f else 0f)
                    .background(accent)
            )
        }

        NavStyle.TICKET -> {
            val ticket = RoundedCornerShape(4.dp)
            Box(
                modifier = click
                    .clip(ticket)
                    .background(if (isActive) accent else if (selected) skin.accent.copy(alpha = 0.22f) else skin.surface)
                    .border(1.5.dp, if (isActive || selected) accent else skin.line, ticket)
                    .drawWithContent {
                        drawContent()
                        // вырезы по бокам, как у билета
                        val rr = 5.dp.toPx()
                        drawCircle(skin.bg, rr, Offset(0f, size.height / 2))
                        drawCircle(skin.bg, rr, Offset(size.width, size.height / 2))
                    }
                    .padding(horizontal = 18.dp, vertical = 7.dp)
            ) {
                Text(
                    skin.label(text),
                    color = if (isActive) onAcc else skin.text,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = skin.tracking.sp,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        NavStyle.GLASS -> {
            val pill = RoundedCornerShape(50)
            Box(
                modifier = click
                    .clip(pill)
                    .background(glassColor)
                    .padding(horizontal = 16.dp, vertical = 7.dp)
            ) {
                Text(
                    text,
                    color = if (isActive) onColorFor(skin.text) else skin.text,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
fun NavBar(skin: Skin, accent: Color, current: Screen, onHome: () -> Unit, onApps: () -> Unit, onSettings: () -> Unit, homeFocus: FocusRequester? = null, homeDownFocus: FocusRequester? = null, contentFocus: FocusRequester? = null, onNavigationFocused: () -> Unit = {}) {
    val glass = skin.nav == NavStyle.GLASS
    val container = if (glass) {
        Modifier.clip(RoundedCornerShape(50)).background(skin.text.copy(alpha = 0.10f)).padding(4.dp)
    } else {
        Modifier
    }
    Row(
        modifier = container,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (skin.nav == NavStyle.BLOCK || skin.nav == NavStyle.TICKET) 12.dp else 4.dp)
    ) {
        NavButton("Главная", current == Screen.HOME, skin, accent, onHome, focusRequester = homeFocus, downFocusRequester = homeDownFocus ?: contentFocus, onFocused = onNavigationFocused)
        if (skin.nav == NavStyle.SPACED) Box(Modifier.width(1.dp).height(14.dp).background(skin.line))
        NavButton("Приложения", current == Screen.ALL_APPS, skin, accent, onApps, downFocusRequester = contentFocus, onFocused = onNavigationFocused)
        if (skin.nav == NavStyle.SPACED) Box(Modifier.width(1.dp).height(14.dp).background(skin.line))
        NavButton("Настройки", current == Screen.SETTINGS, skin, accent, onSettings, downFocusRequester = contentFocus, onFocused = onNavigationFocused)
    }
}

// ============================================================ плитки

/** Удержание ОК (или MENU) на пульте = долгое нажатие; отпускание после него не считается кликом. */
fun Modifier.remoteLongPress(longFired: BooleanArray, onLongClick: () -> Unit): Modifier =
    this.onPreviewKeyEvent { e ->
        val code = e.nativeKeyEvent.keyCode
        val repeat = e.nativeKeyEvent.repeatCount
        val isCenter = code == KeyEvent.KEYCODE_DPAD_CENTER ||
            code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_NUMPAD_ENTER
        val isMenu = code == KeyEvent.KEYCODE_MENU || code == KeyEvent.KEYCODE_BUTTON_Y
        when {
            e.type == KeyEventType.KeyDown && isMenu && repeat == 0 -> { onLongClick(); true }
            e.type == KeyEventType.KeyDown && isCenter && repeat == 0 -> { longFired[0] = false; false }
            e.type == KeyEventType.KeyDown && isCenter && repeat > 0 -> {
                if (!longFired[0]) { longFired[0] = true; onLongClick() }
                true
            }
            e.type == KeyEventType.KeyUp && isCenter && longFired[0] -> { longFired[0] = false; true }
            else -> false
        }
    }

/** Размеры плитки (ширина, высота) по её типу и настройке «Размер плиток». */
fun tileDims(st: LauncherSettings, kind: TileKind): Pair<Dp, Dp> {
    val base = st.tileSize.widthDp.toFloat()
    return when (kind) {
        TileKind.WIDE -> Pair(base.dp, (base * 9f / 16f).dp)
        TileKind.SQUARE -> Pair((base * 0.5f).dp, (base * 0.5f).dp)
        TileKind.POSTER -> Pair((base * 0.62f).dp, (base * 0.93f).dp)
        TileKind.CIRCLE -> Pair((base * 0.62f).dp, (base * 0.62f).dp)
    }
}

/** Лампочки по периметру плитки; [phase] сдвигает «бегущий» огонь на один шаг. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawBulbs(color: Color, phase: Int) {
    val inset = 5.dp.toPx()
    val step = 15.dp.toPx()
    val r = 1.8.dp.toPx()
    val w = size.width - inset * 2
    val h = size.height - inset * 2
    val per = 2 * (w + h)
    val n = (per / step).toInt().coerceAtLeast(4)
    val st = per / n
    for (k in 0 until n) {
        val d = k * st
        val pt = when {
            d < w -> Offset(inset + d, inset)
            d < w + h -> Offset(inset + w, inset + (d - w))
            d < 2 * w + h -> Offset(inset + w - (d - w - h), inset + h)
            else -> Offset(inset, inset + h - (d - 2 * w - h))
        }
        val on = ((k + phase) % 3) == 0
        drawCircle(color.copy(alpha = if (on) 1f else 0.30f), radius = if (on) r * 1.25f else r, center = pt)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppTile(
    app: InstalledApp,
    st: LauncherSettings,
    skin: Skin,
    tileAccent: Color,
    kind: TileKind = skin.tileKind,
    sizeOverride: Pair<Dp, Dp>? = null,
    bob: State<Float>? = null,
    bobIndex: Int = 0,
    liveFlip: Boolean = false,
    pinned: Boolean = false,
    focusRequester: FocusRequester? = null,
    onFocused: () -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    bringIntoViewOnFocus: Boolean = true,
    autoBringIntoView: Boolean = true,
    bringIntoViewMargin: Dp = 48.dp,
    upFocusRequester: FocusRequester? = null,
    downFocusRequester: FocusRequester? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val isHovered by interactionSource.collectIsHoveredAsState()
    // Пульт — основной ввод: визуальное состояние и превью привязаны только к D-pad focus.
    val isActive = isFocused
    val longFired = remember { BooleanArray(1) }

    val boost = when (skin.focus) {
        FocusStyle.RING -> 1.035f
        FocusStyle.SHADOW_LIFT -> 1.025f
        FocusStyle.GLOW -> 1.025f
        FocusStyle.MARQUEE -> 1.02f
        else -> 1f
    }
    // Плавный ease вместо пружины: без «подпрыгивания»
    val scale by animateFloatAsState(
        targetValue = if (isActive && bringIntoViewOnFocus) (if (st.focusScale == FocusScale.NONE) 1f else st.focusScale.value * boost) else 1f,
        animationSpec = tween(380, easing = FastOutSlowInEasing),
        label = "TileScale"
    )
    val underline = skin.focus == FocusStyle.UNDERLINE
    val marquee = skin.focus == FocusStyle.MARQUEE
    // у «Графита» и «Кинозала» невыбранные плитки чуть притушены — выбранная как будто в луче света
    val dimOthers = underline || marquee
    val dimOverlay by animateFloatAsState(
        targetValue = if (dimOthers && !isActive) 0.18f else 0f,
        animationSpec = tween(300),
        label = "TileDim"
    )
    val barFrac by animateFloatAsState(
        targetValue = if (isActive) 1f else 0f,
        animationSpec = tween(300, easing = FastOutSlowInEasing),
        label = "TileBar"
    )
    val labelAlpha by animateFloatAsState(
        targetValue = if (isActive) 1f else 0f,
        animationSpec = tween(300),
        label = "TileLabel"
    )

    // «Как в оболочке» — форма оболочки; иначе скругление, выбранное в настройках
    val tileSkin = remember(skin, st.tileCorner, kind) {
        when {
            kind == TileKind.CIRCLE -> skin.copy(shapeKind = ShapeKind.CIRCLE)
            st.tileCorner == TileCorner.AUTO -> skin
            else -> skin.copy(shapeKind = ShapeKind.ROUND, corner = st.tileCorner.dp)
        }
    }
    val dims = sizeOverride ?: tileDims(st, kind)
    val w = dims.first
    val h = dims.second
    val insideLabel = st.tileLabels && (kind == TileKind.POSTER || skin.labelMode == LabelMode.INSIDE)
    val belowLabel = st.tileLabels && kind != TileKind.POSTER && skin.labelMode == LabelMode.BELOW
    val focusLabel = st.tileLabels && kind != TileKind.POSTER && skin.labelMode == LabelMode.FOCUSED_ONLY
    // «живая» плитка переворачивается и показывает название
    val flipRot by animateFloatAsState(
        targetValue = if (liveFlip) 180f else 0f,
        animationSpec = tween(900, easing = FastOutSlowInEasing),
        label = "LiveFlip"
    )
    val tint: ColorFilter? = null
    // бегущие огни «Кинозала» вокруг выбранной плитки
    val bulbT: State<Float> = if (marquee && isActive) {
        rememberInfiniteTransition(label = "Bulbs").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(9000, easing = LinearEasing), RepeatMode.Restart),
            label = "BulbT"
        )
    } else {
        remember { mutableStateOf(0f) }
    }

    // В сетке «Приложения» ячейка шире плитки, и обычный width() растягивался до ширины ячейки
    // при прежней высоте: плитки становились вытянутыми, баннеры обрезались. wrapContentWidth это снимает.
    val bringRequester = remember { BringIntoViewRequester() }
    var tileBox by remember { mutableStateOf(IntSize.Zero) }
    val marginPx = with(LocalDensity.current) { bringIntoViewMargin.toPx() }

    // Пульт: при фокусе докручиваем список так, чтобы вокруг плитки оставался запас
    // (увеличение, тень и подпись не упирались в край экрана и не обрезались)
    LaunchedEffect(isFocused) {
        if (isFocused) {
            onFocused()
            if (autoBringIntoView && bringIntoViewOnFocus && tileBox.width > 0) {
                try {
                    // На горизонтальной полке оставляем дополнительный запас для масштаба и тени.
                    // LazyVerticalGrid самостоятельно прокручивает сфокусированную ячейку.
                    bringRequester.bringIntoView(
                        Rect(-marginPx, -marginPx, tileBox.width + marginPx, tileBox.height + marginPx)
                    )
                } catch (_: Exception) { }
            }
        }
    }

    Column(
        modifier = Modifier
            .wrapContentWidth(Alignment.CenterHorizontally)
            .width(w)
            .then(
                if (autoBringIntoView) Modifier
                    .bringIntoViewRequester(bringRequester)
                    .onSizeChanged { tileBox = it }
                else Modifier
            )
            // всё читается в слое, а не при композиции — без перекомпоновки на каждом кадре
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                if (bob != null) translationY = sin(bob.value * TWO_PI * 3f + bobIndex * 0.9f) * 7.dp.toPx()
            },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(h)
                .graphicsLayer {
                    rotationX = flipRot
                    cameraDistance = 14f * density
                }
                .onPreviewKeyEvent { e ->
                    val code = e.nativeKeyEvent.keyCode
                    val repeat = e.nativeKeyEvent.repeatCount
                    val isCenter = code == KeyEvent.KEYCODE_DPAD_CENTER ||
                        code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_NUMPAD_ENTER
                    val isMenu = code == KeyEvent.KEYCODE_MENU || code == KeyEvent.KEYCODE_BUTTON_Y
                    when {
                        e.type == KeyEventType.KeyDown && isMenu && repeat == 0 -> { onLongClick(); true }
                        // свежее нажатие ОК — сбрасываем флаг (KeyUp мог уйти в диалог)
                        e.type == KeyEventType.KeyDown && isCenter && repeat == 0 -> { longFired[0] = false; false }
                        // удержание ОК: повторные KeyDown -> долгое нажатие
                        e.type == KeyEventType.KeyDown && isCenter && repeat > 0 -> {
                            if (!longFired[0]) { longFired[0] = true; onLongClick() }
                            true
                        }
                        // отпускание после долгого — гасим, чтобы не сработал обычный клик
                        e.type == KeyEventType.KeyUp && isCenter && longFired[0] -> { longFired[0] = false; true }
                        else -> false
                    }
                }
                .skinSurface(tileSkin, if (underline) false else isActive, tileAccent)
                .clip(tileSkin.shape())
                .then(
                    if (underline) Modifier.border(
                        width = if (isActive) 2.dp else 1.dp,
                        color = if (isActive) tileAccent else skin.line.copy(alpha = 0.42f),
                        shape = tileSkin.shape()
                    ) else Modifier
                )
                .drawWithContent {
                    drawContent()
                    if (marquee && isActive) drawBulbs(tileAccent, (bulbT.value * 12f).toInt())
                }
                .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                .then(if (upFocusRequester != null || downFocusRequester != null) Modifier.focusProperties {
                    if (upFocusRequester != null) up = upFocusRequester
                    if (downFocusRequester != null) down = downFocusRequester
                } else Modifier)
                .hoverable(interactionSource)
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick,
                    onLongClick = onLongClick
                ),
            contentAlignment = Alignment.Center
        ) {
            val banner = app.banner
            val showBanner = kind == TileKind.WIDE && st.tileStyle == TileStyle.BANNER && banner != null
            // Каждая оболочка получает собственную материальность плитки,
            // а не один и тот же градиент с перекрашенным акцентом.
            val shellTileBase = when (skin.shell) {
                Shell.GRAPHITE -> skin.surface
                Shell.DECO -> Color(0xFF17130D)
                Shell.CINEMA -> Color(0xFF2B0913)
                Shell.REELO_CINEMA -> Color(0xFF171925)
                Shell.OCEAN -> Color(0xFF07334A)
                Shell.PLAYSTATION -> Color(0xFF101B3A)
                Shell.TVOS -> Color(0xFF252B3B)
            }
            Box(Modifier.fillMaxSize().background(shellTileBase))
            val shellWash = when (skin.shell) {
                Shell.GRAPHITE -> Brush.linearGradient(listOf(app.dominantColor.copy(alpha = 0.17f), Color.Transparent, Color.Black.copy(alpha = 0.12f)))
                Shell.DECO -> Brush.linearGradient(listOf(Color(0x44D7B56D), Color.Transparent, Color(0x332F2415)))
                Shell.CINEMA -> Brush.verticalGradient(listOf(Color(0x44FF5B70), Color.Transparent, Color(0x66070008)))
                Shell.REELO_CINEMA -> Brush.verticalGradient(listOf(Color(0x44A78BFA), Color.Transparent, Color(0x44060810)))
                Shell.OCEAN -> Brush.linearGradient(listOf(Color(0x445FE3D3), Color.Transparent, Color(0x66001525)))
                Shell.PLAYSTATION -> Brush.radialGradient(listOf(Color(0x553A9BFF), Color.Transparent), radius = 520f)
                Shell.TVOS -> Brush.verticalGradient(listOf(Color(0x55AAB8FF), Color.Transparent, Color(0x66060914)))
            }
            if (!showBanner && kind != TileKind.POSTER) {
                Box(Modifier.fillMaxSize().background(shellWash))
            }
            if (showBanner && banner != null) {
                val ratio = banner.width.toFloat() / banner.height.toFloat()
                // Баннер почти 16:9 — заполняем плитку; иначе вписываем целиком на подложке его цвета
                val fill = abs(ratio - 16f / 9f) < 0.12f
                Image(
                    bitmap = banner,
                    contentDescription = app.label,
                    contentScale = if (fill) ContentScale.Crop else ContentScale.Fit,
                    colorFilter = tint,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                val iconSize = when (kind) {
                    TileKind.POSTER -> w * 0.52f
                    TileKind.SQUARE, TileKind.CIRCLE -> h * 0.62f
                    TileKind.WIDE -> h * 0.56f
                }
                if (!skin.colorTiles && kind != TileKind.CIRCLE) {
                    val plateShape = when (skin.shell) {
                        Shell.DECO -> skin.shape(12)
                        Shell.CINEMA -> RoundedCornerShape(4.dp)
                        Shell.REELO_CINEMA -> RoundedCornerShape(16.dp)
                        Shell.OCEAN -> RoundedCornerShape(28.dp)
                        Shell.PLAYSTATION -> RoundedCornerShape(50)
                        Shell.TVOS -> RoundedCornerShape(24.dp)
                        Shell.GRAPHITE -> RoundedCornerShape(18.dp)
                    }
                    val plateFill = when (skin.shell) {
                        Shell.DECO -> Color(0xFF241D12)
                        Shell.CINEMA -> Color(0xFF3B111D)
                        Shell.REELO_CINEMA -> Color(0xFF202334)
                        Shell.OCEAN -> Color(0xFF0D4961)
                        Shell.PLAYSTATION -> Color(0xFF182B56)
                        Shell.TVOS -> Color(0xFF343B50)
                        Shell.GRAPHITE -> Color.White.copy(alpha = 0.055f)
                    }
                    val plateLine = skin.line
                    Box(
                        modifier = Modifier
                            .size(iconSize * 1.42f)
                            .clip(plateShape)
                            .background(plateFill)
                            .border(1.dp, plateLine.copy(alpha = 0.65f), plateShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            bitmap = app.icon,
                            contentDescription = app.label,
                            colorFilter = tint,
                            modifier = Modifier.size(iconSize)
                        )
                    }
                } else {
                    Image(
                        bitmap = app.icon,
                        contentDescription = app.label,
                        colorFilter = tint,
                        modifier = Modifier.size(iconSize)
                    )
                }
            }
            when (skin.shell) {
                Shell.DECO -> Box(
                    Modifier.align(Alignment.TopStart).fillMaxWidth().height(2.dp)
                        .background(Brush.horizontalGradient(listOf(Color.Transparent, skin.accent, Color.Transparent)))
                )
                Shell.CINEMA -> Box(
                    Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp)
                        .background(Brush.horizontalGradient(listOf(Color.Transparent, skin.accent, Color.Transparent)))
                )
                Shell.OCEAN -> Box(
                    Modifier.align(Alignment.BottomStart).fillMaxWidth().height(2.dp)
                        .background(Brush.horizontalGradient(listOf(Color.Transparent, skin.accent.copy(alpha = 0.85f), Color.Transparent)))
                )
                else -> Unit
            }
            if (dimOverlay > 0f) {
                Box(Modifier.fillMaxSize().graphicsLayer { alpha = dimOverlay }.background(Color.Black))
            }
            if (insideLabel) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.55f))
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                ) {
                    Text(app.label, color = Color.White, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (flipRot >= 90f) {
                // обратная сторона «живой» плитки
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { rotationX = 180f }
                        .background(app.dominantColor),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        app.label,
                        color = onColorFor(app.dominantColor),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Light,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
            if (pinned) {
                // галочка: приложение уже добавлено на главную
                Canvas(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(7.dp)
                        .size(20.dp)
                ) {
                    drawCircle(tileAccent)
                    val c = onColorFor(tileAccent)
                    val sw = 2.2.dp.toPx()
                    drawLine(c, Offset(size.width * 0.27f, size.height * 0.52f), Offset(size.width * 0.44f, size.height * 0.69f), strokeWidth = sw, cap = StrokeCap.Round)
                    drawLine(c, Offset(size.width * 0.44f, size.height * 0.69f), Offset(size.width * 0.75f, size.height * 0.33f), strokeWidth = sw, cap = StrokeCap.Round)
                }
            }
        }
        if (belowLabel) {
            Spacer(Modifier.height(if (skin.focus == FocusStyle.HARD_SHADOW) 16.dp else 9.dp))
            val labelText = skin.label(app.label)
            Text(
                labelText,
                color = if (isActive) skin.text else skin.dim,
                fontSize = if (skin.upperLabels) 14.sp else 16.sp,
                fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                letterSpacing = skin.tracking.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (focusLabel) {
            Spacer(Modifier.height(12.dp))
            Text(
                app.label,
                color = skin.text,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.graphicsLayer { alpha = labelAlpha }
            )
        }
        if (underline) {
            Spacer(Modifier.height(6.dp))
            Box(Modifier.height(3.dp).fillMaxWidth(barFrac).background(tileAccent))
        }
    }
}

/** Компактная плитка для ряда «Недавние». */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MiniTile(
    app: InstalledApp,
    skin: Skin,
    tileAccent: Color,
    focusRequester: FocusRequester? = null,
    upFocusRequester: FocusRequester? = null,
    downFocusRequester: FocusRequester? = null,
    onFocused: () -> Unit,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isActive = isFocused || isHovered
    LaunchedEffect(isFocused) { if (isFocused) onFocused() }
    Column(modifier = Modifier.width(84.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .skinSurface(skin, isActive, tileAccent, cornerDp = minOf(skin.corner, 14))
                .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                .then(if (upFocusRequester != null || downFocusRequester != null) Modifier.focusProperties {
                    if (upFocusRequester != null) up = upFocusRequester
                    if (downFocusRequester != null) down = downFocusRequester
                } else Modifier)
                .hoverable(interactionSource)
                .combinedClickable(interactionSource = interactionSource, indication = null, onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Image(bitmap = app.icon, contentDescription = app.label, modifier = Modifier.size(38.dp))
        }
        Spacer(Modifier.height(if (skin.focus == FocusStyle.HARD_SHADOW) 10.dp else 5.dp))
        Text(
            app.label,
            color = if (isActive) skin.text else skin.dim,
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

// ============================================================ показатели

@Composable
fun StatusItem(label: String, value: String, skin: Skin) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(skin.label(label), color = skin.faint, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = skin.tracking.sp)
        Spacer(Modifier.width(8.dp))
        Text(value, color = skin.text, fontSize = 15.sp, maxLines = 1)
    }
}

@Composable
fun StatusDivider(skin: Skin) {
    Box(Modifier.padding(horizontal = 16.dp).width(1.dp).height(12.dp).background(skin.line))
}

// ============================================================ кнопки и окна

/**
 * Кнопка в стиле оболочки. [selected] — отмеченная (раздел настроек), [onFocused] — реакция на фокус пульта,
 * [autoFocus]/[focusRequester] — чтобы пульт сразу работал в открывшемся окне.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SkinButton(
    text: String,
    accent: Color,
    selected: Boolean = false,
    autoFocus: Boolean = false,
    focusRequester: FocusRequester? = null,
    onFocused: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    val skin = LocalSkin.current
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isActive = isFocused || isHovered
    val fr = focusRequester ?: remember { FocusRequester() }
    if (autoFocus) {
        LaunchedEffect(Unit) {
            delay(60)
            try { fr.requestFocus() } catch (_: Exception) { }
        }
    }
    if (onFocused != null) LaunchedEffect(isFocused) { if (isFocused) onFocused() }
    val onAcc = onColorFor(accent)
    val fill = if (isActive) accent else if (selected) skin.text.copy(alpha = 0.14f) else null
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .skinSurface(skin, isActive, accent, cornerDp = minOf(skin.corner, 10), fill = fill)
            .focusRequester(fr)
            .hoverable(interactionSource)
            .combinedClickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(
            skin.label(text),
            color = if (isActive) onAcc else skin.text,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = skin.tracking.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun ModalMenuButton(text: String, accent: Color, onClick: () -> Unit) = SkinButton(text, accent, onClick = onClick)

@Composable
private fun DialogPanel(width: Int, accent: Color, content: @Composable () -> Unit) {
    val skin = LocalSkin.current
    Column(
        modifier = Modifier
            .width(width.dp)
            .skinSurface(skin, false, accent, cornerDp = minOf(skin.corner, 18), opaque = true)
            .padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) { content() }
}

/** Меню приложения (удержание ОК): главная, порядок, сведения, удаление. */
@Composable
fun AppOptionsModal(
    app: InstalledApp,
    accent: Color,
    pinned: Boolean,
    onHome: Boolean,
    onTogglePin: () -> Unit,
    onMoveToFront: () -> Unit,
    onMoveLeft: () -> Unit,
    onMoveRight: () -> Unit,
    onDetails: () -> Unit,
    onUninstall: () -> Unit,
    onPreviewSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    val skin = LocalSkin.current
    // Окно открывается, пока ОК ещё удерживается. Повторные нажатия попадали на первую кнопку
    // и окно тут же закрывалось. Пока не отпущена клавиша (или не прошло 2.5 с), глотаем ввод.
    var armed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(2500)
        armed = true
    }
    Dialog(onDismissRequest = onDismiss) {
        Box(
            modifier = Modifier.onPreviewKeyEvent { e ->
                if (!armed) {
                    if (e.type == KeyEventType.KeyUp) armed = true
                    // Back пропускаем всегда, чтобы окно можно было закрыть
                    e.nativeKeyEvent.keyCode != KeyEvent.KEYCODE_BACK
                } else {
                    false
                }
            }
        ) {
            DialogPanel(width = 440, accent = accent) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(bitmap = app.icon, contentDescription = null, modifier = Modifier.size(40.dp))
                    Spacer(Modifier.width(12.dp))
                    Text(
                        app.label,
                        color = skin.text,
                        fontSize = 18.sp,
                        fontFamily = skin.heading,
                        fontWeight = skin.headingWeight,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                SkinButton(if (pinned) "Убрать с главной" else "Добавить на главную", accent, autoFocus = true) {
                    if (armed) onTogglePin()
                }
                SkinButton("Настроить превью", accent) { if (armed) onPreviewSettings() }
                if (onHome) {
                    SkinButton("В начало списка", accent) { if (armed) onMoveToFront() }
                    SkinButton("Сдвинуть влево", accent) { if (armed) onMoveLeft() }
                    SkinButton("Сдвинуть вправо", accent) { if (armed) onMoveRight() }
                }
                SkinButton("Сведения о приложении", accent) { if (armed) onDetails() }
                if (!app.isSystemApp) {
                    SkinButton("Удалить приложение", accent) { if (armed) onUninstall() }
                }
                SkinButton("Закрыть", accent, onClick = onDismiss)
            }
        }
    }
}


/** Источник контента под плиткой избранного приложения. */
@Composable
fun AppPreviewSettingsModal(
    app: InstalledApp,
    accent: Color,
    selected: PreviewMode,
    permissionGranted: Boolean,
    supported: Boolean,
    onRequestPermission: () -> Unit,
    onSelect: (PreviewMode) -> Unit,
    onDismiss: () -> Unit
) {
    val skin = LocalSkin.current
    Dialog(onDismissRequest = onDismiss) {
        DialogPanel(width = 480, accent = accent) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(bitmap = app.icon, contentDescription = null, modifier = Modifier.size(38.dp))
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("Превью приложения", color = skin.text, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                    Text(app.label, color = skin.faint, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Text(
                "Выбери, какие карточки показывать под приложением на главном экране.",
                color = skin.dim,
                fontSize = 13.sp
            )
            PreviewMode.values().forEach { mode ->
                SkinButton(
                    text = mode.label,
                    accent = accent,
                    selected = selected == mode,
                    onClick = { onSelect(mode) }
                )
            }
            if (!supported) {
                Text("Рекомендации Android TV доступны начиная с Android 8.0.", color = skin.faint, fontSize = 12.sp)
            } else if (!permissionGranted) {
                Text(
                    "Для чтения карточек других приложений нужен доступ к рекомендациям Android TV.",
                    color = skin.faint,
                    fontSize = 12.sp
                )
                SkinButton("Разрешить доступ", accent, onClick = onRequestPermission)
            } else {
                Text("Доступ к рекомендациям разрешён.", color = skin.faint, fontSize = 12.sp)
            }
            SkinButton("Закрыть", accent, onClick = onDismiss)
        }
    }
}

@Composable
fun InfoDialog(title: String, text: String, accent: Color, onDismiss: () -> Unit) {
    val skin = LocalSkin.current
    Dialog(onDismissRequest = onDismiss) {
        DialogPanel(width = 520, accent = accent) {
            Text(title, color = skin.text, fontSize = 20.sp, fontFamily = skin.heading, fontWeight = skin.headingWeight)
            Text(text, color = skin.dim, fontSize = 14.sp)
            SkinButton("Понятно", accent, autoFocus = true, onClick = onDismiss)
        }
    }
}

@Composable
fun TextInputDialog(title: String, initial: String, accent: Color, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    val skin = LocalSkin.current
    var text by remember { mutableStateOf(initial) }
    Dialog(onDismissRequest = onDismiss) {
        DialogPanel(width = 440, accent = accent) {
            Text(title, color = skin.text, fontSize = 20.sp, fontFamily = skin.heading, fontWeight = skin.headingWeight)
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = skin.text,
                    unfocusedTextColor = skin.text,
                    focusedBorderColor = accent,
                    unfocusedBorderColor = skin.line,
                    cursorColor = accent
                ),
                modifier = Modifier.fillMaxWidth()
            )
            SkinButton("Сохранить", accent) { onConfirm(text.trim()) }
            SkinButton("Отмена", accent, onClick = onDismiss)
        }
    }
}

/** Окно обновления лаунчера: проверка, загрузка с процентами, запрос разрешения, ошибки. */
@Composable
fun UpdateDialog(
    state: UpdateUi,
    versionLabel: String,
    accent: Color,
    onInstall: (UpdateInfo) -> Unit,
    onCheck: () -> Unit,
    onOpenPermission: () -> Unit,
    onCancel: () -> Unit,
    onDismiss: () -> Unit
) {
    val skin = LocalSkin.current
    Dialog(onDismissRequest = { if (state is UpdateUi.Downloading) onCancel() else onDismiss() }) {
        DialogPanel(width = 540, accent = accent) {
            Text("Обновление лаунчера", color = skin.text, fontSize = 20.sp, fontFamily = skin.heading, fontWeight = skin.headingWeight)
            when (state) {
                is UpdateUi.Hidden -> { }
                is UpdateUi.Checking -> {
                    Text("Проверяю обновления…", color = skin.dim, fontSize = 15.sp)
                    SkinButton("Закрыть", accent, autoFocus = true, onClick = onDismiss)
                }
                is UpdateUi.UpToDate -> {
                    Text("Установлена последняя версия: $versionLabel.", color = skin.dim, fontSize = 15.sp)
                    SkinButton("Проверить ещё раз", accent, autoFocus = true, onClick = onCheck)
                    SkinButton("Закрыть", accent, onClick = onDismiss)
                }
                is UpdateUi.Available -> {
                    Text("Доступна новая сборка ${state.info.build}: ${state.info.title}", color = skin.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    if (state.info.notes.isNotBlank()) {
                        Text(state.info.notes.trim(), color = skin.dim, fontSize = 13.sp, maxLines = 8, overflow = TextOverflow.Ellipsis)
                    }
                    Text("Сейчас установлено: $versionLabel", color = skin.faint, fontSize = 13.sp)
                    SkinButton("Скачать и установить", accent, autoFocus = true) { onInstall(state.info) }
                    SkinButton("Закрыть", accent, onClick = onDismiss)
                }
                is UpdateUi.Downloading -> {
                    Text("Загрузка… ${state.percent}%", color = skin.text, fontSize = 15.sp)
                    Box(Modifier.fillMaxWidth().height(8.dp).background(skin.line)) {
                        Box(Modifier.fillMaxWidth(state.percent / 100f).fillMaxHeight().background(accent))
                    }
                    SkinButton("Отмена", accent, autoFocus = true, onClick = onCancel)
                }
                is UpdateUi.Installing -> {
                    Text(
                        "Подтвердите установку в системном окне. После установки лаунчер перезапустится.",
                        color = skin.dim,
                        fontSize = 15.sp
                    )
                    SkinButton("Закрыть", accent, autoFocus = true, onClick = onDismiss)
                }
                is UpdateUi.NeedPermission -> {
                    Text(
                        "Разрешите установку неизвестных приложений для SlimBox Pulse. После возврата сюда нажмите «Продолжить установку». " +
                            "Если системный экран недоступен, выполните по ADB:\nadb shell appops set com.slimbox.pulselauncher REQUEST_INSTALL_PACKAGES allow",
                        color = skin.dim,
                        fontSize = 14.sp
                    )
                    SkinButton("Открыть настройки разрешения", accent, autoFocus = true, onClick = onOpenPermission)
                    SkinButton("Продолжить установку", accent) { onInstall(state.info) }
                    SkinButton("Закрыть", accent, onClick = onDismiss)
                }
                is UpdateUi.Error -> {
                    Text(state.message, color = skin.dim, fontSize = 15.sp)
                    SkinButton("Повторить", accent, autoFocus = true, onClick = onCheck)
                    SkinButton("Закрыть", accent, onClick = onDismiss)
                }
            }
        }
    }
}

/**
 * Выбор фона пультом: накопители → папки → картинки.
 * Системный файловый менеджер на приставках часто не управляется пультом, поэтому свой.
 */
private fun isVideoBackgroundFile(file: File): Boolean {
    val ext = file.extension.lowercase(Locale.ROOT)
    return ext in setOf("mp4", "mkv", "webm", "mov", "m4v", "3gp", "ts")
}

@Composable
fun FilePickerDialog(
    accent: Color,
    roots: List<Pair<String, File>>,
    onPickFile: (File) -> Unit,
    onPickFolder: (File) -> Unit,
    onDismiss: () -> Unit,
    videoOnly: Boolean = false
) {
    val skin = LocalSkin.current
    var dir by remember { mutableStateOf<File?>(null) }   // null — список накопителей
    var entries by remember { mutableStateOf<List<File>>(emptyList()) }
    var status by remember { mutableStateOf("") }
    val listFocus = remember { FocusRequester() }

    LaunchedEffect(dir) {
        val d = dir
        if (d == null) {
            entries = emptyList()
            status = ""
        } else {
            val res = withContext(Dispatchers.IO) {
                try {
                    d.listFiles()
                        ?.filter { !it.name.startsWith(".") && (it.isDirectory || if (videoOnly) isVideoBackgroundFile(it) else isImageFile(it)) }
                        ?.sortedWith(compareBy<File>({ !it.isDirectory }, { it.name.lowercase(Locale.ROOT) }))
                } catch (_: Exception) {
                    null
                }
            }
            if (res == null) {
                entries = emptyList()
                status = "Нет доступа к папке"
            } else {
                entries = res
                status = if (res.isEmpty()) if (videoOnly) "В этой папке нет видеофайлов" else "Здесь нет папок и картинок" else ""
            }
        }
        // фокус на первую строку списка — пульт сразу работает
        delay(120)
        try { listFocus.requestFocus() } catch (_: Exception) { }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            modifier = Modifier
                .width(640.dp)
                .skinSurface(skin, false, accent, cornerDp = minOf(skin.corner, 18), opaque = true)
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(if (videoOnly) "Выбор видеофона" else "Выбор фона", color = skin.text, fontSize = 20.sp, fontFamily = skin.heading, fontWeight = skin.headingWeight)
            Text(
                dir?.absolutePath ?: "Выберите накопитель",
                color = skin.faint,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val d = dir
            if (d != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (!videoOnly) {
                        Box(Modifier.weight(1f)) { SkinButton("Эта папка — слайдшоу", accent) { onPickFolder(d) } }
                    }
                    Box(Modifier.weight(1f)) {
                        SkinButton("Вверх", accent) {
                            val parent = d.parentFile
                            // выше корня накопителя — возвращаемся к списку накопителей
                            dir = if (parent != null && roots.none { it.second == d }) parent else null
                        }
                    }
                }
            }
            if (status.isNotEmpty()) Text(status, color = skin.faint, fontSize = 13.sp)
            LazyColumn(
                modifier = Modifier.heightIn(max = 300.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 4.dp)
            ) {
                if (d == null) {
                    itemsIndexed(roots) { i, r ->
                        SkinButton(r.first, accent, focusRequester = if (i == 0) listFocus else null) { dir = r.second }
                    }
                } else {
                    itemsIndexed(entries) { i, f ->
                        SkinButton(
                            if (f.isDirectory) "[папка]  ${f.name}" else f.name,
                            accent,
                            focusRequester = if (i == 0) listFocus else null
                        ) {
                            if (f.isDirectory) dir = f else onPickFile(f)
                        }
                    }
                }
            }
            SkinButton("Закрыть", accent, onClick = onDismiss)
        }
    }
}

// ============================================================ экран настроек

enum class SettingsCategory(val title: String) {
    THEME("Оболочка и фон"),
    TILES("Плитки"),
    WEATHER("Погода"),
    INTERFACE("Интерфейс"),
    METRICS("Показатели"),
    SYSTEM("Система")
}

/** Карточка-превью оболочки: рисуется её же цветами и шрифтом. */
@Composable
private fun SettingsCategoryIcon(category: SettingsCategory, tint: Color) {
    Canvas(Modifier.size(27.dp)) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = 2.1.dp.toPx())
        val cx = w * 0.5f
        val cy = h * 0.5f
        when (category) {
            SettingsCategory.THEME -> {
                drawCircle(tint, radius = w * 0.34f, center = Offset(cx, cy), style = stroke)
                drawCircle(tint, radius = w * 0.065f, center = Offset(w * 0.34f, h * 0.40f))
                drawCircle(tint, radius = w * 0.065f, center = Offset(w * 0.58f, h * 0.29f))
                drawCircle(tint, radius = w * 0.065f, center = Offset(w * 0.68f, h * 0.56f))
            }
            SettingsCategory.TILES -> {
                val cell = w * 0.29f
                val gap = w * 0.10f
                for (row in 0..1) for (col in 0..1) {
                    drawRoundRect(
                        tint,
                        topLeft = Offset(w * 0.16f + col * (cell + gap), h * 0.16f + row * (cell + gap)),
                        size = Size(cell, cell),
                        cornerRadius = CornerRadius(w * 0.06f),
                        style = stroke
                    )
                }
            }
            SettingsCategory.WEATHER -> {
                drawCircle(tint, radius = w * 0.20f, center = Offset(cx, cy), style = stroke)
                for (i in 0 until 8) {
                    val angle = i * (Math.PI / 4.0)
                    val inner = w * 0.31f
                    val outer = w * 0.43f
                    drawLine(
                        tint,
                        Offset(cx + kotlin.math.cos(angle).toFloat() * inner, cy + kotlin.math.sin(angle).toFloat() * inner),
                        Offset(cx + kotlin.math.cos(angle).toFloat() * outer, cy + kotlin.math.sin(angle).toFloat() * outer),
                        strokeWidth = stroke.width,
                        cap = StrokeCap.Round
                    )
                }
            }
            SettingsCategory.INTERFACE -> {
                for (i in 0..2) {
                    val y = h * (0.25f + i * 0.25f)
                    drawLine(tint.copy(alpha = 0.72f), Offset(w * 0.13f, y), Offset(w * 0.87f, y), stroke.width, cap = StrokeCap.Round)
                    val knobX = when (i) { 0 -> 0.36f; 1 -> 0.68f; else -> 0.48f }
                    drawCircle(tint, radius = w * 0.085f, center = Offset(w * knobX, y))
                }
            }
            SettingsCategory.METRICS -> {
                drawCircle(tint, radius = w * 0.37f, center = Offset(cx, cy), style = stroke)
                drawLine(tint, Offset(cx, cy), Offset(w * 0.69f, h * 0.30f), stroke.width * 1.25f, cap = StrokeCap.Round)
                drawCircle(tint, radius = w * 0.055f, center = Offset(cx, cy))
            }
            SettingsCategory.SYSTEM -> {
                drawCircle(tint, radius = w * 0.22f, center = Offset(cx, cy), style = stroke)
                drawCircle(tint, radius = w * 0.075f, center = Offset(cx, cy))
                for (i in 0 until 8) {
                    val angle = i * (Math.PI / 4.0)
                    drawLine(
                        tint,
                        Offset(cx + kotlin.math.cos(angle).toFloat() * w * 0.29f, cy + kotlin.math.sin(angle).toFloat() * w * 0.29f),
                        Offset(cx + kotlin.math.cos(angle).toFloat() * w * 0.43f, cy + kotlin.math.sin(angle).toFloat() * w * 0.43f),
                        strokeWidth = stroke.width,
                        cap = StrokeCap.Round
                    )
                }
            }
        }
    }
}

private fun settingsCategoryShortTitle(category: SettingsCategory): String = when (category) {
    SettingsCategory.THEME -> "ТЕМА"
    SettingsCategory.TILES -> "ПЛИТКИ"
    SettingsCategory.WEATHER -> "ПОГОДА"
    SettingsCategory.INTERFACE -> "ЭКРАН"
    SettingsCategory.METRICS -> "ДАННЫЕ"
    SettingsCategory.SYSTEM -> "СИСТЕМА"
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ShellPreview(shell: Shell, selected: Boolean, accent: Color, onClick: () -> Unit) {
    val s = remember(shell) { skinFor(shell) }
    val cur = LocalSkin.current
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isActive = isFocused || isHovered
    val shape = RoundedCornerShape(10.dp)
    val top = s.bgTop
    val bgMod = if (top != null) {
        Modifier.background(Brush.verticalGradient(listOf(top, s.bgBottom ?: s.bg)), shape)
    } else {
        Modifier.background(s.bg, shape)
    }
    Column(modifier = Modifier.width(150.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(92.dp)
                .clip(shape)
                .then(bgMod)
                .border(
                    if (isActive) 3.dp else if (selected) 2.dp else 1.dp,
                    if (isActive) accent else if (selected) s.accent else Color.Gray.copy(alpha = 0.5f),
                    shape
                )
                .hoverable(interactionSource)
                .combinedClickable(interactionSource = interactionSource, indication = null, onClick = onClick)
                .padding(10.dp)
        ) {
            Column {
                Text("20:45", color = s.text, fontSize = 18.sp, fontFamily = s.heading, fontWeight = s.clockWeight)
                Spacer(Modifier.height(8.dp))
                val tileShape = s.shape(minOf(s.corner, 6))
                if (s.home == HomeLayout.GRID2) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        repeat(2) { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                repeat(3) { col ->
                                    val i = row * 3 + col
                                    Box(
                                        Modifier.size(width = 19.dp, height = 11.dp)
                                            .clip(tileShape)
                                            .background(
                                                if (s.colorTiles) listOf(Color(0xFF1689D8), Color(0xFF16A05A), Color(0xFFB52D39), Color(0xFF9B55C8), Color(0xFFCC8C24), Color(0xFF247A91))[i]
                                                else if (i == 0) s.accent else s.surface
                                            )
                                            .border(1.dp, if (s.focus == FocusStyle.HARD_SHADOW) s.ink else s.line, tileShape)
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        repeat(3) { i ->
                            val tileWidth = when (s.tileKind) {
                                TileKind.WIDE -> 32.dp
                                TileKind.SQUARE -> 20.dp
                                TileKind.POSTER -> 14.dp
                                TileKind.CIRCLE -> 20.dp
                            }
                            val tileHeight = when (s.tileKind) {
                                TileKind.POSTER -> 25.dp
                                else -> 20.dp
                            }
                            Box(
                                Modifier.size(width = tileWidth, height = tileHeight)
                                    .clip(tileShape)
                                    .background(if (i == 0) s.accent else s.surface)
                                    .border(1.dp, if (s.focus == FocusStyle.HARD_SHADOW) s.ink else s.line, tileShape)
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            shell.label,
            color = if (isActive || selected) cur.text else cur.dim,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            textAlign = TextAlign.Center,
            maxLines = 1
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SettingRow(
    title: String,
    value: String,
    accent: Color,
    on: Boolean? = null,
    hint: String? = null,
    onClick: () -> Unit
) {
    val skin = LocalSkin.current
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isActive = isFocused || isHovered
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .skinSurface(skin, isActive, accent, cornerDp = minOf(skin.corner, 12))
            .hoverable(interactionSource)
            .combinedClickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = skin.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            if (hint != null) {
                Text(hint, color = skin.faint, fontSize = 9.sp)
            }
        }
        Spacer(Modifier.width(12.dp))
        val pillShape = skin.shape(minOf(skin.corner, 10))
        val pillBg = if (on == true) accent else Color.Transparent
        val pillFg = if (on == true) onColorFor(accent) else skin.text
        Box(
            modifier = Modifier
                .clip(pillShape)
                .background(pillBg)
                .border(1.dp, if (on == true) accent else skin.line, pillShape)
                .padding(horizontal = 11.dp, vertical = 5.dp)
        ) {
            Text(value, color = pillFg, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

@Composable
private fun InfoLine(text: String) {
    Text(
        text,
        color = LocalSkin.current.faint,
        fontSize = 14.sp,
        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
    )
}

private fun onOff(v: Boolean) = if (v) "Вкл" else "Выкл"

@Composable
@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
fun SettingsScreen(
    st: LauncherSettings,
    accent: Color,
    cityName: String,
    bgSummary: String,
    pxWidth: Int,
    pxHeight: Int,
    designWidthDp: Int,
    tempNow: String?,
    isDefaultHome: Boolean,
    cleaning: Boolean,
    weatherStatus: String,
    weatherBusy: Boolean,
    updateStatus: String,
    updateAvailable: Boolean,
    versionLabel: String,
    updateTokenSet: Boolean,
    firstFocus: FocusRequester,
    onPickBackground: () -> Unit,
    onPickVideo: () -> Unit,
    onClearBackground: () -> Unit,
    onPickCity: () -> Unit,
    onRefreshWeather: () -> Unit,
    onSetHome: () -> Unit,
    onShowSaver: () -> Unit,
    onCheckUpdate: () -> Unit,
    onEditUpdateToken: () -> Unit,
    onCleanRam: () -> Unit,
    onOpenAndroidSettings: () -> Unit,
    onEditName: () -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    var cat by remember { mutableStateOf(SettingsCategory.THEME) }
    var confirmReset by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize().focusGroup().focusProperties { exit = { FocusRequester.Cancel } }, contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.48f)))
        Row(
            modifier = Modifier.width(780.dp).fillMaxHeight(0.84f).padding(10.dp).focusGroup()
                .clip(RoundedCornerShape(22.dp))
                .background(LocalSkin.current.surface.copy(alpha = 0.98f))
                .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(22.dp))
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
        // Compact icon rail: categories remain one D-pad step away without a wide text sidebar.
        Column(
            Modifier.width(76.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(vertical = 2.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            SettingsCategory.entries.forEachIndexed { i, c ->
                val interaction = remember(c) { MutableInteractionSource() }
                val focused by interaction.collectIsFocusedAsState()
                val skin = LocalSkin.current
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier.size(54.dp)
                            .skinSurface(skin, focused, accent, cornerDp = 13)
                            .then(if (i == 0) Modifier.focusRequester(firstFocus) else Modifier)
                            .hoverable(interaction)
                            .clickable(interactionSource = interaction, indication = null) {
                                cat = c
                                confirmReset = false
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        SettingsCategoryIcon(c, if (focused) onColorFor(accent) else if (c == cat) accent else skin.text)
                    }
                    Text(
                        settingsCategoryShortTitle(c),
                        color = if (c == cat || focused) accent else skin.faint,
                        fontSize = 8.sp,
                        fontWeight = if (c == cat || focused) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1
                    )
                }
                LaunchedEffect(focused) {
                    if (focused) {
                        cat = c
                        confirmReset = false
                    }
                }
            }
        }
        Column(
            modifier = Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(vertical = 4.dp, horizontal = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    cat.title.uppercase(),
                    color = accent,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.8.sp
                )
                Spacer(Modifier.weight(1f))
            }
            when (cat) {
                SettingsCategory.THEME -> {
                    InfoLine("Оболочка меняет весь вид: цвета, шрифты, формы плиток, рамки и навигацию")
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Shell.entries.forEach { sh ->
                            ShellPreview(sh, st.shell == sh, accent) { st.update { shell = sh } }
                        }
                    }
                    SettingRow("Фон", st.bgMode.label, accent, hint = "«По погоде» — небо и осадки как за окном") {
                        st.update { bgMode = bgMode.next() }
                    }
                    SettingRow(
                        "Свои картинки",
                        bgSummary,
                        accent,
                        hint = "Фото или GIF-файл; можно выбрать целую папку"
                    ) { onPickBackground() }
                    SettingRow("Видеофон", if (st.videoUri.isBlank()) "Не выбран" else "Выбран", accent, hint = "Локальное видео на фоне, без звука и по кругу") { onPickVideo() }
                    SettingRow("Смена картинок", st.slideInterval.label, accent, hint = "Если выбрана папка") {
                        st.update { slideInterval = slideInterval.next() }
                    }
                    SettingRow("Порядок картинок", if (st.slideShuffle) "Случайно" else "По порядку", accent) {
                        st.update { slideShuffle = !slideShuffle }
                    }
                    SettingRow("Убрать свои картинки", "Очистить", accent) { onClearBackground() }
                    SettingRow("Анимации (фон оболочки, погода)", onOff(st.animations), accent, on = st.animations) {
                        st.update { animations = !animations }
                    }
                    SettingRow("Скорость анимаций", st.animSpeed.label, accent) { st.update { animSpeed = animSpeed.next() } }
                    SettingRow("Затемнение фона", st.dim.label, accent) { st.update { dim = dim.next() } }
                }
                SettingsCategory.TILES -> {
                    SettingRow("Размер плиток", st.tileSize.label, accent) { st.update { tileSize = tileSize.next() } }
                    SettingRow("Стиль плиток", st.tileStyle.label, accent, hint = "Баннеры — картинка приложения; иконки — крупный значок") {
                        st.update { tileStyle = tileStyle.next() }
                    }
                    SettingRow("Подписи на плитках", onOff(st.tileLabels), accent, on = st.tileLabels) {
                        st.update { tileLabels = !tileLabels }
                    }
                    SettingRow("Углы плиток", st.tileCorner.label, accent) { st.update { tileCorner = tileCorner.next() } }
                    SettingRow("Увеличение при фокусе", st.focusScale.label, accent) { st.update { focusScale = focusScale.next() } }
                    SettingRow("Цвет выделения", st.accent.label, accent) { st.update { this.accent = this.accent.next() } }
                }
                SettingsCategory.WEATHER -> {
                    SettingRow("Виджет погоды", onOff(st.weatherShow), accent, on = st.weatherShow) {
                        st.update { weatherShow = !weatherShow }
                    }
                    SettingRow("Анимированная иконка", onOff(st.weatherAnimated), accent, on = st.weatherAnimated) {
                        st.update { weatherAnimated = !weatherAnimated }
                    }
                    SettingRow("Единицы", if (st.fahrenheit) "°F" else "°C", accent) { st.update { fahrenheit = !fahrenheit } }
                    SettingRow("Город", cityName, accent) { onPickCity() }
                    SettingRow(
                        "Обновить погоду",
                        weatherStatus,
                        accent,
                        on = if (weatherBusy) true else null,
                        hint = "Нажмите, чтобы обновить сейчас"
                    ) { onRefreshWeather() }
                }
                SettingsCategory.INTERFACE -> {
                    SettingRow(
                        "Разрешение интерфейса",
                        st.uiScale.label,
                        accent,
                        hint = "Если всё слишком крупное или мелкое — переключай. Для 4K 55″ подходит «4K 55″»"
                    ) { st.update { uiScale = uiScale.next() } }
                    InfoLine("Экран: $pxWidth×$pxHeight px  →  интерфейс: $designWidthDp dp в ширину")
                    SettingRow("Формат часов", if (st.clock24) "24 ч" else "12 ч", accent) { st.update { clock24 = !clock24 } }
                    SettingRow("Приветствие", onOff(st.showGreeting), accent, on = st.showGreeting) {
                        st.update { showGreeting = !showGreeting }
                    }
                    SettingRow("Имя в приветствии", if (st.userName.isBlank()) "Не задано" else st.userName, accent) { onEditName() }
                    SettingRow("Подсказки по кнопкам", onOff(st.showHint), accent, on = st.showHint) {
                        st.update { showHint = !showHint }
                    }
                    SettingRow("Ряд «Недавние»", onOff(st.showRecent), accent, on = st.showRecent) {
                        st.update { showRecent = !showRecent }
                    }
                    SettingRow("Звук при перемещении", onOff(st.focusSound), accent, on = st.focusSound) {
                        st.update { focusSound = !focusSound }
                    }
                    SettingRow("Заставка при бездействии", st.idle.label, accent) { st.update { idle = idle.next() } }
                    SettingRow("Вид заставки", st.saver.label, accent, hint = "«Слайд-шоу» берёт картинки из «Своих картинок»") {
                        st.update { saver = saver.next() }
                    }
                    SettingRow("Показать заставку сейчас", "Запустить", accent) { onShowSaver() }
                }
                SettingsCategory.METRICS -> {
                    SettingRow("Память (ОЗУ)", onOff(st.showRam), accent, on = st.showRam) { st.update { showRam = !showRam } }
                    SettingRow("Свободное место", onOff(st.showDisk), accent, on = st.showDisk) { st.update { showDisk = !showDisk } }
                    SettingRow(
                        "Температура приставки",
                        if (tempNow == null) "Недоступна" else if (st.showTemp) "Вкл · $tempNow" else "Выкл",
                        accent,
                        on = if (tempNow == null) null else st.showTemp,
                        hint = if (tempNow == null) "Эта прошивка не отдаёт данные датчика" else null
                    ) { st.update { showTemp = !showTemp } }
                    SettingRow("Сеть", onOff(st.showNet), accent, on = st.showNet, hint = "Тип подключения и значок замка, пока включён VPN") {
                        st.update { showNet = !showNet }
                    }
                    SettingRow(
                        "Скорость сети сейчас",
                        onOff(st.netWidget),
                        accent,
                        on = st.netWidget,
                        hint = "Показывает скачивание и отдачу в Мбит/с рядом с пунктом «Сеть»"
                    ) { st.update { netWidget = !netWidget } }
                    SettingRow("Время работы", onOff(st.showUptime), accent, on = st.showUptime) {
                        st.update { showUptime = !showUptime }
                    }
                }
                SettingsCategory.SYSTEM -> {
                    SettingRow(
                        "Главный лаунчер",
                        if (isDefaultHome) "Да" else "Нет",
                        accent,
                        on = isDefaultHome,
                        hint = if (isDefaultHome) "Кнопка Home открывает этот лаунчер" else "Нажмите, чтобы выбрать его кнопкой Home"
                    ) { onSetHome() }
                    SettingRow(
                        "Обновление лаунчера",
                        updateStatus,
                        accent,
                        on = if (updateAvailable) true else null,
                        hint = "Установлено $versionLabel. Скачивает новую сборку из репозитория и ставит поверх"
                    ) { onCheckUpdate() }
                    SettingRow(
                        "Токен GitHub для обновлений",
                        if (updateTokenSet) "Задан" else "Не задан",
                        accent,
                        on = if (updateTokenSet) true else null,
                        hint = "Нужен, пока репозиторий закрытый. Токен только на чтение: Contents → Read-only"
                    ) { onEditUpdateToken() }
                    SettingRow("Очистить ОЗУ", if (cleaning) "Очистка…" else "Очистить", accent, hint = "Закрывает фоновые приложения, кроме VPN") {
                        onCleanRam()
                    }
                    SettingRow("Настройки Android", "Открыть", accent) { onOpenAndroidSettings() }
                    SettingRow(
                        "Сбросить настройки лаунчера",
                        if (confirmReset) "Нажмите ещё раз" else "Сбросить",
                        accent,
                        on = if (confirmReset) true else null
                    ) {
                        if (confirmReset) {
                            confirmReset = false
                            onReset()
                        } else {
                            confirmReset = true
                        }
                    }
                    InfoLine("SlimBox Pulse Launcher $APP_VERSION")
                }
            }
        }
        }
    }
}
