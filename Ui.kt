package com.slimbox.pulselauncher

import android.net.Uri
import android.view.KeyEvent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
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
import androidx.compose.foundation.focusable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private const val TWO_PI = 6.2831855f

// ============================================================ токены оболочки

val LocalSkin = compositionLocalOf { skinFor(Shell.GRAPHITE) }

/** Читаемый цвет текста поверх заливки [c]. */
fun onColorFor(c: Color): Color = if (c.luminance() > 0.5f) Color(0xFF0B0B0B) else Color(0xFFFFFBF2)

/**
 * Поверхность элемента в стиле оболочки: фон, рамка, «жёсткая тень» или рамка в рамке.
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

        FocusStyle.TERMINAL -> this
            .background(
                if (opaque) skin.bg else if (active) accent.copy(alpha = 0.16f) else skin.surface.copy(alpha = 0.6f),
                shape
            )
            .then(fillMod)
            .border(if (active) 2.dp else 1.dp, if (active) accent else skin.line, shape)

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
    gifUri: String,
    gifLoader: ImageLoader,
    weather: WeatherData?
) {
    Box(Modifier.fillMaxSize()) {
        val fallbackToSkin = bgMode == BgMode.CUSTOM_GIF && gifUri.isBlank()
        if (bgMode == BgMode.SKIN || fallbackToSkin) {
            SkinBackdrop(skin)
        } else {
            if (bgMode == BgMode.WEATHER) {
                WeatherBackground(weather, speed, animated)
            } else {
                val ctx = LocalContext.current
                // Ограничиваем размер декодирования: полноразмерный GIF душит слабый бокс
                val request = remember(gifUri) {
                    ImageRequest.Builder(ctx).data(Uri.parse(gifUri)).size(1280, 720).build()
                }
                AsyncImage(
                    model = request,
                    imageLoader = gifLoader,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            // вуаль цвета оболочки: текст читается и на картинке, и на светлых оболочках
            Box(Modifier.fillMaxSize().background(skin.bg.copy(alpha = if (skin.isLight) 0.80f else 0.42f)))
        }
        if (dim > 0f) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = dim)))
    }
}

// Статичный рисунок оболочки. Перерисовывается только при смене оболочки.
@Composable
private fun SkinBackdrop(skin: Skin) {
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        drawRect(skin.bg)
        when (skin.shell) {
            Shell.GRAPHITE -> {
                // чуть светлее сверху: «свет из окна», без цветных пятен
                drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.04f), Color.Transparent), endY = h * 0.55f))
            }
            Shell.TERMINAL -> {
                drawCircle(
                    brush = Brush.radialGradient(listOf(skin.text.copy(alpha = 0.07f), Color.Transparent), center = Offset(w / 2, h / 2), radius = w * 0.65f),
                    radius = w * 0.65f,
                    center = Offset(w / 2, h / 2)
                )
                // строки развёртки ЭЛТ-монитора
                val step = 3.dp.toPx()
                var y = 0f
                while (y < h) {
                    drawLine(Color.Black.copy(alpha = 0.28f), Offset(0f, y), Offset(w, y), strokeWidth = 1.dp.toPx())
                    y += step
                }
            }
            Shell.PAPER -> {
                // типографская точечная сетка
                val gap = 26.dp.toPx()
                val r = 1.1.dp.toPx()
                var yy = gap
                while (yy < h) {
                    var xx = gap
                    while (xx < w) {
                        drawCircle(skin.ink.copy(alpha = 0.11f), radius = r, center = Offset(xx, yy))
                        xx += gap
                    }
                    yy += gap
                }
            }
            Shell.DECO -> {
                // веер лучей и дуги, как на афишах 20-х
                val c = Offset(w / 2, h * 1.08f)
                for (i in 0..40) {
                    val a = Math.PI.toFloat() + i * (Math.PI.toFloat() / 40f)
                    drawLine(
                        skin.accent.copy(alpha = 0.10f),
                        c,
                        Offset(c.x + cos(a) * w, c.y + sin(a) * w),
                        strokeWidth = 1.dp.toPx()
                    )
                }
                for (k in 1..3) {
                    drawCircle(skin.accent.copy(alpha = 0.10f), radius = h * 0.28f * k, center = c, style = Stroke(1.dp.toPx()))
                }
            }
            Shell.POP -> {
                drawCircle(Color(0xFFFF4F8B), radius = w * 0.20f, center = Offset(w * 0.93f, h * 0.05f))
                drawCircle(Color(0xFF2EC4F1), radius = w * 0.12f, center = Offset(w * 0.03f, h * 0.60f))
                drawCircle(skin.ink, radius = w * 0.09f, center = Offset(w * 0.66f, h * 0.97f), style = Stroke(6.dp.toPx()))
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
private fun WeatherBackground(weather: WeatherData?, speed: Float, animated: Boolean) {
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

// ============================================================ заставка

@Composable
fun ZenScreen(timeStr: String, dateStr: String, weatherLine: String, accent: Color, onExit: () -> Unit) {
    val skin = LocalSkin.current
    val focusRequester = remember { FocusRequester() }
    // Без фокусируемого элемента пульт не доставляет клавиши — выйти можно было только Back
    LaunchedEffect(Unit) {
        delay(80)
        try { focusRequester.requestFocus() } catch (_: Exception) { }
    }
    // Часы медленно «плавают» по экрану — защита от выгорания
    val drift by rememberInfiniteTransition(label = "Zen").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(120000, easing = LinearEasing), RepeatMode.Restart),
        label = "ZenDrift"
    )
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(skin.bg.copy(alpha = 0.90f))
            .focusRequester(focusRequester)
            .focusable()
            .onKeyEvent { e ->
                if (e.type == KeyEventType.KeyDown) { onExit(); true } else false
            }
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .offset {
                    IntOffset(
                        (sin(drift * TWO_PI) * 90.dp.toPx()).toInt(),
                        (sin(drift * TWO_PI * 2f + 1f) * 50.dp.toPx()).toInt()
                    )
                },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                timeStr,
                color = skin.text,
                fontSize = (skin.clockSize * 1.8f).sp,
                fontFamily = skin.heading,
                fontWeight = skin.clockWeight
            )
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

// ============================================================ верхняя панель

@Composable
fun ClockBlock(timeStr: String, dateStr: String, greeting: String, skin: Skin, accent: Color) {
    Column {
        if (greeting.isNotBlank()) {
            Text(
                skin.label(if (skin.prompt) "> $greeting" else greeting),
                color = accent,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = skin.tracking.sp,
                maxLines = 1
            )
        }
        Text(
            timeStr,
            color = skin.text,
            fontSize = skin.clockSize.sp,
            fontFamily = skin.heading,
            fontWeight = skin.clockWeight,
            maxLines = 1
        )
        Text(skin.label(dateStr), color = skin.dim, fontSize = 14.sp, letterSpacing = skin.tracking.sp, maxLines = 1)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NavButton(text: String, selected: Boolean, skin: Skin, accent: Color, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isActive = isFocused || isHovered
    val onAcc = onColorFor(accent)
    val click = Modifier
        .hoverable(interactionSource)
        .combinedClickable(interactionSource = interactionSource, indication = null, onClick = onClick)

    when (skin.nav) {
        NavStyle.UNDERLINE -> Column(
            modifier = click.padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                skin.label(text),
                color = if (isActive) accent else if (selected) skin.text else skin.faint,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = skin.tracking.sp,
                maxLines = 1
            )
            Spacer(Modifier.height(5.dp))
            Box(
                Modifier
                    .height(if (isActive) 3.dp else 2.dp)
                    .width(if (selected || isActive) 28.dp else 0.dp)
                    .background(if (isActive) accent else skin.text)
            )
        }

        NavStyle.BRACKETS -> Box(
            modifier = click
                .background(if (isActive) accent else Color.Transparent)
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Text(
                skin.label(if (isActive || selected) "[ $text ]" else "  $text  "),
                color = if (isActive) onAcc else if (selected) skin.text else skin.faint,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = skin.tracking.sp,
                maxLines = 1
            )
        }

        NavStyle.BLOCK -> Box(
            modifier = click
                .drawBehind {
                    val off = 3.dp.toPx()
                    drawRect(skin.ink, Offset(off, off), size)
                }
                .background(if (isActive) accent else if (selected) skin.ink else skin.surface)
                .border(2.dp, skin.ink)
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Text(
                text,
                color = if (isActive) onAcc else if (selected) skin.surface else skin.text,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }

        NavStyle.SPACED -> Column(
            modifier = click.padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                skin.label(text),
                color = if (isActive) accent else if (selected) skin.text else skin.faint,
                fontSize = 13.sp,
                fontWeight = FontWeight.Normal,
                letterSpacing = skin.tracking.sp,
                maxLines = 1
            )
            Spacer(Modifier.height(5.dp))
            Box(
                Modifier
                    .height(1.dp)
                    .fillMaxWidth(if (selected || isActive) 1f else 0f)
                    .background(accent)
            )
        }

        NavStyle.CHUNKY -> {
            val pill = RoundedCornerShape(50)
            Box(
                modifier = click
                    .drawBehind {
                        val off = 4.dp.toPx()
                        drawRoundRect(skin.ink, Offset(off, off), size, CornerRadius(size.height / 2))
                    }
                    .clip(pill)
                    .background(if (isActive) accent else if (selected) skin.ink else skin.surface)
                    .border(3.dp, skin.ink, pill)
                    .padding(horizontal = 18.dp, vertical = 8.dp)
            ) {
                Text(
                    text,
                    color = if (isActive) onAcc else if (selected) skin.surface else skin.text,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun NavBar(skin: Skin, accent: Color, current: Screen, onHome: () -> Unit, onApps: () -> Unit, onSettings: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (skin.nav == NavStyle.BLOCK || skin.nav == NavStyle.CHUNKY) 12.dp else 4.dp)
    ) {
        NavButton("Главная", current == Screen.HOME, skin, accent, onHome)
        if (skin.nav == NavStyle.SPACED) Box(Modifier.width(1.dp).height(14.dp).background(skin.line))
        NavButton("Приложения", current == Screen.ALL_APPS, skin, accent, onApps)
        if (skin.nav == NavStyle.SPACED) Box(Modifier.width(1.dp).height(14.dp).background(skin.line))
        NavButton("Настройки", current == Screen.SETTINGS, skin, accent, onSettings)
    }
}

// ============================================================ плитки

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppTile(
    app: InstalledApp,
    st: LauncherSettings,
    skin: Skin,
    tileAccent: Color,
    onFocused: () -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isActive = isFocused || isHovered
    val longFired = remember { BooleanArray(1) }

    LaunchedEffect(isActive) { if (isActive) onFocused() }

    // Плавный ease вместо пружины: без «подпрыгивания»
    val scale by animateFloatAsState(
        targetValue = if (isActive) st.focusScale.value else 1f,
        animationSpec = tween(380, easing = FastOutSlowInEasing),
        label = "TileScale"
    )
    val underline = skin.focus == FocusStyle.UNDERLINE
    val dimAlpha by animateFloatAsState(
        targetValue = if (underline && !isActive) 0.62f else 1f,
        animationSpec = tween(300),
        label = "TileDim"
    )
    val barFrac by animateFloatAsState(
        targetValue = if (isActive) 1f else 0f,
        animationSpec = tween(300, easing = FastOutSlowInEasing),
        label = "TileBar"
    )

    // «Как в оболочке» — форма оболочки; иначе скругление, выбранное в настройках
    val tileSkin = remember(skin, st.tileCorner) {
        if (st.tileCorner == TileCorner.AUTO) skin
        else skin.copy(shapeKind = ShapeKind.ROUND, corner = st.tileCorner.dp)
    }
    val w = st.tileSize.widthDp.dp
    val h = w * 9 / 16
    val mono = skin.focus == FocusStyle.TERMINAL && !isActive
    val tint: ColorFilter? = if (mono) ColorFilter.tint(skin.text.copy(alpha = 0.9f), BlendMode.Modulate) else null

    Column(
        modifier = Modifier
            .width(w)
            // всё читается в слое, а не при композиции — без перекомпоновки на каждом кадре
            .graphicsLayer { scaleX = scale; scaleY = scale; alpha = dimAlpha },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(h)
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
                .skinSurface(tileSkin, isActive, tileAccent)
                .clip(tileSkin.shape())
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
            // слабый оттенок цвета приложения поверх плоского фона оболочки
            Box(Modifier.fillMaxSize().background(app.dominantColor.copy(alpha = 0.18f)))
            if (st.tileStyle == TileStyle.BANNER && banner != null) {
                val ratio = banner.width.toFloat() / banner.height.toFloat()
                // Баннер почти 16:9 — заполняем плитку; иначе вписываем целиком, ничего не обрезая
                val fill = abs(ratio - 16f / 9f) < 0.3f
                Image(
                    bitmap = banner,
                    contentDescription = app.label,
                    contentScale = if (fill) ContentScale.Crop else ContentScale.Fit,
                    colorFilter = tint,
                    modifier = if (fill) Modifier.fillMaxSize() else Modifier.fillMaxSize().padding(8.dp)
                )
            } else {
                Image(
                    bitmap = app.icon,
                    contentDescription = app.label,
                    colorFilter = tint,
                    modifier = Modifier.size(h * 0.56f)
                )
            }
        }
        if (st.tileLabels) {
            Spacer(Modifier.height(if (skin.focus == FocusStyle.HARD_SHADOW) 16.dp else 9.dp))
            val labelText = when (skin.focus) {
                FocusStyle.TERMINAL -> (if (isActive) "> " else "  ") + skin.label(app.label)
                else -> skin.label(app.label)
            }
            Text(
                labelText,
                color = if (isActive) skin.text else skin.dim,
                fontSize = if (skin.upperLabels) 12.sp else 14.sp,
                fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                letterSpacing = skin.tracking.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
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
fun MiniTile(app: InstalledApp, skin: Skin, tileAccent: Color, onFocused: () -> Unit, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isActive = isFocused || isHovered
    LaunchedEffect(isActive) { if (isActive) onFocused() }
    Column(modifier = Modifier.width(84.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .skinSurface(skin, isActive, tileAccent, cornerDp = minOf(skin.corner, 14))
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
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

// ============================================================ показатели

@Composable
fun StatusItem(label: String, value: String, skin: Skin) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(skin.label(label), color = skin.faint, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = skin.tracking.sp)
        Spacer(Modifier.width(8.dp))
        Text(value, color = skin.text, fontSize = 13.sp, maxLines = 1)
    }
}

@Composable
fun StatusDivider(skin: Skin) {
    Box(Modifier.padding(horizontal = 16.dp).width(1.dp).height(12.dp).background(skin.line))
}

// ============================================================ кнопки и окна

/** Кнопка в стиле оболочки; [selected] — отмеченная (раздел настроек), [onFocused] — реакция на фокус. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SkinButton(
    text: String,
    accent: Color,
    selected: Boolean = false,
    onFocused: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    val skin = LocalSkin.current
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isActive = isFocused || isHovered
    if (onFocused != null) LaunchedEffect(isActive) { if (isActive) onFocused() }
    val onAcc = onColorFor(accent)
    val fill = if (isActive) accent else if (selected) skin.text.copy(alpha = 0.14f) else null
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .skinSurface(skin, isActive, accent, cornerDp = minOf(skin.corner, 10), fill = fill)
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

@Composable
fun GedyCardOptionsModal(
    app: InstalledApp,
    accent: Color,
    onMoveToFront: () -> Unit,
    onMoveLeft: () -> Unit,
    onMoveRight: () -> Unit,
    onHide: () -> Unit,
    onDetails: () -> Unit,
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
            DialogPanel(width = 420, accent = accent) {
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
                SkinButton("В начало списка", accent) { if (armed) onMoveToFront() }
                SkinButton("Сдвинуть влево", accent) { if (armed) onMoveLeft() }
                SkinButton("Сдвинуть вправо", accent) { if (armed) onMoveRight() }
                SkinButton("Скрыть с главного экрана", accent) { if (armed) onHide() }
                SkinButton("Сведения о приложении", accent) { if (armed) onDetails() }
                SkinButton("Закрыть", accent, onClick = onDismiss)
            }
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
            SkinButton("Понятно", accent, onClick = onDismiss)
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
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ShellPreview(shell: Shell, selected: Boolean, accent: Color, onClick: () -> Unit) {
    val s = remember(shell) { skinFor(shell) }
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isActive = isFocused || isHovered
    val shape = RoundedCornerShape(10.dp)
    Column(modifier = Modifier.width(150.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(92.dp)
                .clip(shape)
                .background(s.bg)
                .border(if (isActive) 3.dp else if (selected) 2.dp else 1.dp, if (isActive) accent else if (selected) s.accent else Color.Gray.copy(alpha = 0.5f), shape)
                .hoverable(interactionSource)
                .combinedClickable(interactionSource = interactionSource, indication = null, onClick = onClick)
                .padding(10.dp)
        ) {
            Column {
                Text("20:45", color = s.text, fontSize = 18.sp, fontFamily = s.heading, fontWeight = s.clockWeight)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (i in 0 until 3) {
                        Box(
                            Modifier
                                .size(width = 32.dp, height = 20.dp)
                                .clip(s.shape(minOf(s.corner, 6)))
                                .background(if (i == 0) s.accent else s.surface)
                                .border(1.dp, if (s.focus == FocusStyle.HARD_SHADOW) s.ink else s.line, s.shape(minOf(s.corner, 6)))
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            shell.label,
            color = if (isActive || selected) LocalSkin.current.text else LocalSkin.current.dim,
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
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = skin.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            if (hint != null) {
                Text(hint, color = skin.faint, fontSize = 12.sp)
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
                .padding(horizontal = 14.dp, vertical = 6.dp)
        ) {
            Text(value, color = pillFg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

@Composable
private fun InfoLine(text: String) {
    Text(
        text,
        color = LocalSkin.current.faint,
        fontSize = 12.sp,
        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
    )
}

private fun onOff(v: Boolean) = if (v) "Вкл" else "Выкл"

@Composable
fun SettingsScreen(
    st: LauncherSettings,
    accent: Color,
    cityName: String,
    pxWidth: Int,
    pxHeight: Int,
    designWidthDp: Int,
    tempNow: String?,
    isDefaultHome: Boolean,
    cleaning: Boolean,
    onPickGif: () -> Unit,
    onPickCity: () -> Unit,
    onRefreshWeather: () -> Unit,
    onSetHome: () -> Unit,
    onCleanRam: () -> Unit,
    onOpenAndroidSettings: () -> Unit,
    onEditName: () -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier
) {
    var cat by remember { mutableStateOf(SettingsCategory.THEME) }
    var confirmReset by remember { mutableStateOf(false) }

    Row(modifier = modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
        Column(Modifier.width(240.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SettingsCategory.entries.forEach { c ->
                SkinButton(c.title, accent, selected = c == cat, onFocused = { cat = c; confirmReset = false }) {
                    cat = c
                    confirmReset = false
                }
            }
        }
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 6.dp, horizontal = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (cat) {
                SettingsCategory.THEME -> {
                    InfoLine("Оболочка меняет весь вид: цвета, шрифты, формы, рамки и навигацию")
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Shell.entries.forEach { sh ->
                            ShellPreview(sh, st.shell == sh, accent) { st.update { shell = sh } }
                        }
                    }
                    SettingRow("Фон", st.bgMode.label, accent, hint = "«По погоде» — небо и осадки как за окном") {
                        st.update { bgMode = bgMode.next() }
                    }
                    SettingRow("Анимации (погода, осадки)", onOff(st.animations), accent, on = st.animations) {
                        st.update { animations = !animations }
                    }
                    SettingRow("Скорость анимаций", st.animSpeed.label, accent) { st.update { animSpeed = animSpeed.next() } }
                    SettingRow("Затемнение фона", st.dim.label, accent) { st.update { dim = dim.next() } }
                    SettingRow(
                        "Свой GIF-фон",
                        if (st.gifUri.isBlank()) "Выбрать" else "Заменить",
                        accent,
                        hint = "Без файлового менеджера: папка Android/data/com.slimbox.pulselauncher/files/backgrounds"
                    ) { onPickGif() }
                }
                SettingsCategory.TILES -> {
                    SettingRow("Размер плиток", st.tileSize.label, accent) { st.update { tileSize = tileSize.next() } }
                    SettingRow("Стиль плиток", st.tileStyle.label, accent, hint = "Баннеры — картинка приложения; иконки — крупный значок") {
                        st.update { tileStyle = tileStyle.next() }
                    }
                    SettingRow("Подписи под плитками", onOff(st.tileLabels), accent, on = st.tileLabels) {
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
                    SettingRow("Обновить погоду", "Сейчас", accent) { onRefreshWeather() }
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
                    SettingRow("Сеть", onOff(st.showNet), accent, on = st.showNet) { st.update { showNet = !showNet } }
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
