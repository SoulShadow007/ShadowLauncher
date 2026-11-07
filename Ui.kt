package com.slimbox.pulselauncher

import android.net.Uri
import android.view.KeyEvent
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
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

// ============================================================ фон и темы

@Composable
fun ThemeBackground(
    theme: LauncherTheme,
    accent: Color,
    speed: Float,
    animated: Boolean,
    dim: Float,
    gifUri: String,
    gifLoader: ImageLoader,
    weather: WeatherData?
) {
    Box(Modifier.fillMaxSize()) {
        when (theme) {
            LauncherTheme.AURORA -> BlobBackground(Color(0xFF04070B), accent, Color(0xFF3B82F6), speed, animated)
            LauncherTheme.DUSK -> BlobBackground(Color(0xFF120B1E), Color(0xFFE11D48), Color(0xFF7C3AED), speed, animated)
            LauncherTheme.OCEAN -> BlobBackground(Color(0xFF06151F), Color(0xFF0EA5E9), Color(0xFF14B8A6), speed, animated)
            LauncherTheme.MIDNIGHT -> BlobBackground(Color.Black, Color(0xFF1F2937), Color(0xFF111827), speed, false)
            LauncherTheme.WEATHER -> WeatherBackground(weather, speed, animated)
            LauncherTheme.CUSTOM_GIF -> {
                if (gifUri.isNotBlank()) {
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
                } else {
                    BlobBackground(Color(0xFF04070B), accent, Color(0xFF3B82F6), speed, animated)
                }
            }
        }
        // мягкая подложка внизу — плитки и подписи всегда читаются
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(0.40f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.65f))
            )
        )
        if (dim > 0f) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = dim)))
    }
}

// Два больших мягких пятна света медленно «дышат». Значения читаются только в draw-фазе.
@Composable
private fun BlobBackground(base: Color, c1: Color, c2: Color, speed: Float, animated: Boolean) {
    val a1 by animateColorAsState(c1, tween(900), label = "Blob1")
    val a2 by animateColorAsState(c2, tween(900), label = "Blob2")
    val k: State<Float> = if (animated) {
        // полный проход туда-обратно ≈ 2 минуты при скорости 1.0
        rememberInfiniteTransition(label = "Blobs").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                tween((60000 / speed).toInt(), easing = FastOutSlowInEasing),
                RepeatMode.Reverse
            ),
            label = "BlobK"
        )
    } else {
        remember { mutableStateOf(0.5f) }
    }
    Canvas(Modifier.fillMaxSize()) {
        drawRect(base)
        val w = size.width
        val h = size.height
        val kk = k.value
        val p1 = Offset(w * (0.15f + 0.45f * kk), h * (0.25f + 0.10f * kk))
        val p2 = Offset(w * (0.85f - 0.45f * kk), h * (0.78f - 0.08f * kk))
        drawCircle(
            brush = Brush.radialGradient(listOf(a1.copy(alpha = 0.38f), Color.Transparent), center = p1, radius = w * 0.55f),
            radius = w * 0.55f,
            center = p1
        )
        drawCircle(
            brush = Brush.radialGradient(listOf(a2.copy(alpha = 0.26f), Color.Transparent), center = p2, radius = w * 0.6f),
            radius = w * 0.6f,
            center = p2
        )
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

// Фон по текущей погоде: градиент неба и неспешные капли или снежинки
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
            .background(Color.Black.copy(alpha = 0.82f))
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
            Text(timeStr, color = Color.White, fontSize = 110.sp, fontWeight = FontWeight.ExtraLight)
            Text(dateStr, color = Color.White.copy(alpha = 0.7f), fontSize = 22.sp)
            if (weatherLine.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(weatherLine, color = accent, fontSize = 20.sp, fontWeight = FontWeight.Medium)
            }
            Spacer(Modifier.height(28.dp))
            Text("Нажмите любую кнопку", color = Color.White.copy(alpha = 0.3f), fontSize = 13.sp)
        }
    }
}

// ============================================================ плитки

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppTile(
    app: InstalledApp,
    st: LauncherSettings,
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

    val shape = RoundedCornerShape(st.tileCorner.dp.dp)
    val w = st.tileSize.widthDp.dp
    val h = w * 9 / 16

    Column(
        modifier = Modifier
            .width(w)
            // scale читается в слое, а не при композиции — без перекомпоновки на каждом кадре
            .graphicsLayer { scaleX = scale; scaleY = scale },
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
                .then(
                    if (isActive) Modifier.shadow(22.dp, shape, ambientColor = tileAccent, spotColor = tileAccent)
                    else Modifier
                )
                .clip(shape)
                .background(Brush.linearGradient(listOf(app.dominantColor.copy(alpha = 0.45f), Color(0xFF0F172A))))
                .border(
                    width = if (isActive) 3.dp else 1.dp,
                    color = if (isActive) tileAccent else Color.White.copy(alpha = 0.10f),
                    shape = shape
                )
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
            if (st.tileStyle == TileStyle.BANNER && banner != null) {
                val ratio = banner.width.toFloat() / banner.height.toFloat()
                // Баннер почти 16:9 — заполняем плитку; иначе вписываем целиком, ничего не обрезая
                val fill = abs(ratio - 16f / 9f) < 0.3f
                Image(
                    bitmap = banner,
                    contentDescription = app.label,
                    contentScale = if (fill) ContentScale.Crop else ContentScale.Fit,
                    modifier = if (fill) Modifier.fillMaxSize() else Modifier.fillMaxSize().padding(8.dp)
                )
            } else {
                Image(
                    bitmap = app.icon,
                    contentDescription = app.label,
                    modifier = Modifier.size(h * 0.56f)
                )
            }
        }
        if (st.tileLabels) {
            Spacer(Modifier.height(8.dp))
            Text(
                app.label,
                color = if (isActive) Color.White else Color.White.copy(alpha = 0.65f),
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** Компактная плитка для ряда «Недавние». */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MiniTile(app: InstalledApp, tileAccent: Color, onFocused: () -> Unit, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isActive = isFocused || isHovered
    LaunchedEffect(isActive) { if (isActive) onFocused() }
    val shape = RoundedCornerShape(16.dp)
    Column(modifier = Modifier.width(84.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(shape)
                .background(Brush.linearGradient(listOf(app.dominantColor.copy(alpha = 0.40f), Color(0xFF0F172A))))
                .border(
                    if (isActive) 2.5.dp else 1.dp,
                    if (isActive) tileAccent else Color.White.copy(alpha = 0.10f),
                    shape
                )
                .hoverable(interactionSource)
                .combinedClickable(interactionSource = interactionSource, indication = null, onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Image(bitmap = app.icon, contentDescription = app.label, modifier = Modifier.size(38.dp))
        }
        Spacer(Modifier.height(4.dp))
        Text(
            app.label,
            color = if (isActive) Color.White else Color.White.copy(alpha = 0.55f),
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

// ============================================================ пилюли, показатели

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GedyNavPill(title: String, isSelected: Boolean, accent: Color, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isActive = isFocused || isHovered
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(
                when {
                    isActive -> accent.copy(alpha = 0.92f)
                    isSelected -> Color.White.copy(alpha = 0.16f)
                    else -> Color.Transparent
                }
            )
            .hoverable(interactionSource)
            .combinedClickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            title,
            color = if (isActive) Color.Black else Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
fun StatusItem(label: String, value: String, accent: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(accent))
        Spacer(Modifier.width(8.dp))
        Text(label, color = Color.White.copy(alpha = 0.45f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.width(6.dp))
        Text(value, color = Color.White.copy(alpha = 0.88f), fontSize = 13.sp, maxLines = 1)
    }
}

// ============================================================ модальные окна

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ModalMenuButton(text: String, accent: Color, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isActive = isFocused || isHovered
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (isActive) accent else Color.White.copy(alpha = 0.08f))
            .hoverable(interactionSource)
            .combinedClickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(
            text,
            color = if (isActive) Color.Black else Color.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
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
    // Окно открывается, пока ОК ещё удерживается. Повторные нажатия попадали на первую кнопку
    // и окно тут же закрывалось. Пока не отпущена клавиша (или не прошло 2.5 с), глотаем ввод.
    var armed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(2500)
        armed = true
    }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .width(420.dp)
                .onPreviewKeyEvent { e ->
                    if (!armed) {
                        if (e.type == KeyEventType.KeyUp) armed = true
                        // Back пропускаем всегда, чтобы окно можно было закрыть
                        e.nativeKeyEvent.keyCode != KeyEvent.KEYCODE_BACK
                    } else {
                        false
                    }
                }
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xFF0D1520))
                .border(1.5.dp, accent, RoundedCornerShape(24.dp))
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(bitmap = app.icon, contentDescription = null, modifier = Modifier.size(40.dp))
                Spacer(Modifier.width(12.dp))
                Text(app.label, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(4.dp))
            ModalMenuButton("В начало списка", accent) { if (armed) onMoveToFront() }
            ModalMenuButton("Сдвинуть влево", accent) { if (armed) onMoveLeft() }
            ModalMenuButton("Сдвинуть вправо", accent) { if (armed) onMoveRight() }
            ModalMenuButton("Скрыть с главного экрана", accent) { if (armed) onHide() }
            ModalMenuButton("Сведения о приложении", accent) { if (armed) onDetails() }
            ModalMenuButton("Закрыть", accent, onDismiss)
        }
    }
}

@Composable
fun InfoDialog(title: String, text: String, accent: Color, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .width(520.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xFF0D1520))
                .border(1.5.dp, accent, RoundedCornerShape(24.dp))
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(text, color = Color.White.copy(alpha = 0.8f), fontSize = 14.sp)
            ModalMenuButton("Понятно", accent, onDismiss)
        }
    }
}

@Composable
fun TextInputDialog(title: String, initial: String, accent: Color, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(initial) }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .width(440.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xFF0D1520))
                .border(1.5.dp, accent, RoundedCornerShape(24.dp))
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            ModalMenuButton("Сохранить", accent) { onConfirm(text.trim()) }
            ModalMenuButton("Отмена", accent, onDismiss)
        }
    }
}

// ============================================================ экран настроек

enum class SettingsCategory(val title: String) {
    TILES("Плитки"),
    THEME("Тема и анимации"),
    WEATHER("Погода"),
    INTERFACE("Интерфейс"),
    METRICS("Показатели"),
    SYSTEM("Система")
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SettingsCategoryItem(title: String, selected: Boolean, accent: Color, onFocused: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isActive = isFocused || isHovered
    LaunchedEffect(isActive) { if (isActive) onFocused() }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(
                when {
                    isActive -> accent.copy(alpha = 0.92f)
                    selected -> Color.White.copy(alpha = 0.14f)
                    else -> Color.Transparent
                }
            )
            .hoverable(interactionSource)
            .combinedClickable(interactionSource = interactionSource, indication = null, onClick = onFocused)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Text(
            title,
            color = if (isActive) Color.Black else Color.White,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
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
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isActive = isFocused || isHovered
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (isActive) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.05f))
            .border(if (isActive) 2.dp else 1.dp, if (isActive) accent else Color.White.copy(alpha = 0.08f), shape)
            .hoverable(interactionSource)
            .combinedClickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            if (hint != null) {
                Text(hint, color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp)
            }
        }
        Spacer(Modifier.width(12.dp))
        val pillBg = when (on) {
            true -> accent
            false -> Color.White.copy(alpha = 0.10f)
            null -> Color.White.copy(alpha = 0.10f)
        }
        val pillFg = if (on == true) Color.Black else Color.White
        Box(
            modifier = Modifier.clip(RoundedCornerShape(50)).background(pillBg).padding(horizontal = 14.dp, vertical = 6.dp)
        ) {
            Text(value, color = pillFg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

@Composable
private fun InfoLine(text: String) {
    Text(
        text,
        color = Color.White.copy(alpha = 0.45f),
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
    var cat by remember { mutableStateOf(SettingsCategory.TILES) }
    var confirmReset by remember { mutableStateOf(false) }

    Row(modifier = modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
        Column(Modifier.width(240.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SettingsCategory.entries.forEach { c ->
                SettingsCategoryItem(c.title, c == cat, accent) { cat = c; confirmReset = false }
            }
        }
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            when (cat) {
                SettingsCategory.TILES -> {
                    SettingRow("Размер плиток", st.tileSize.label, accent) { st.update { tileSize = tileSize.next() } }
                    SettingRow("Стиль плиток", st.tileStyle.label, accent, hint = "Баннеры — картинка приложения; иконки — крупный значок") {
                        st.update { tileStyle = tileStyle.next() }
                    }
                    SettingRow("Подписи под плитками", onOff(st.tileLabels), accent, on = st.tileLabels) {
                        st.update { tileLabels = !tileLabels }
                    }
                    SettingRow("Скругление углов", st.tileCorner.label, accent) { st.update { tileCorner = tileCorner.next() } }
                    SettingRow("Увеличение при фокусе", st.focusScale.label, accent) { st.update { focusScale = focusScale.next() } }
                    SettingRow("Цвет подсветки", st.accent.label, accent) { st.update { this.accent = this.accent.next() } }
                }
                SettingsCategory.THEME -> {
                    SettingRow("Тема", st.theme.label, accent, hint = "«По погоде» — фон меняется вслед за погодой в городе") {
                        st.update { theme = theme.next() }
                    }
                    SettingRow("Анимации фона и погоды", onOff(st.animations), accent, on = st.animations) {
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
