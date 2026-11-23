package com.slimbox.pulselauncher

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import androidx.compose.ui.platform.LocalContext

const val REELO_NATIVE_PACKAGE = "ru.reelo.androidtv.compose"

/**
 * Отдельная главная Reelo Cinema. Каталог не подменяется выдуманными карточками:
 * показываем реальные рекомендации, опубликованные Reelo Native для Android TV.
 */
@Composable
fun ReeloCinemaHome(c: HomeCtx) {
    val bg = Color(0xFF07080B)
    val white = Color(0xFFF7F6FA)
    val muted = Color(0xFFB8B7C1)
    val accent = Color(0xFFFF3B91)
    val reeloItems = remember(c.previewItems) {
        c.previewItems.filter { it.packageName == REELO_NATIVE_PACKAGE }
    }
    val heroItem = c.selectedPreview?.takeIf { it.packageName == REELO_NATIVE_PACKAGE } ?: reeloItems.firstOrNull()
    val context = LocalContext.current
    val headerAppsFocusRequester = c.focusCoordinator.reeloHeaderApps
    val secondaryFocusRequester = c.focusCoordinator.reeloSecondaryAction
    val sectionFocusRequester = c.focusCoordinator.reeloSectionPicker
    val heroImageRequest = remember(heroItem?.posterUri) {
        heroItem?.posterUri?.takeIf { it.isNotBlank() }?.let {
            ImageRequest.Builder(context).data(it).size(1280, 720).crossfade(false).build()
        }
    }

    Box(Modifier.fillMaxSize().background(bg)) {
        if (heroItem != null && !heroItem.posterUri.isNullOrBlank()) {
            AsyncImage(
                model = heroImageRequest,
                contentDescription = heroItem.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                Modifier.fillMaxSize().background(
                    Brush.linearGradient(
                        listOf(Color(0xFF24102D), Color(0xFF111A2B), bg)
                    )
                )
            )
        }

        // Кинематографичное затемнение без blur и тяжёлых постоянно работающих эффектов.
        Box(
            Modifier.fillMaxSize().background(
                Brush.horizontalGradient(
                    0f to Color(0xF807080B),
                    0.34f to Color(0xE807080B),
                    0.62f to Color(0x9A07080B),
                    1f to Color(0x2407080B)
                )
            )
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Color(0x7007080B),
                    0.34f to Color.Transparent,
                    0.62f to Color(0x3507080B),
                    1f to Color(0xF507080B)
                )
            )
        )

        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 64.dp, vertical = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Верхняя панель — сдержанная, чтобы не спорить с постером.
            Row(modifier = Modifier.fillMaxWidth().focusGroup(), verticalAlignment = Alignment.CenterVertically) {
                Text("REELO", color = white, fontSize = 25.sp, fontWeight = FontWeight.Black, letterSpacing = 2.4.sp)
                Spacer(Modifier.width(18.dp))
                Box(Modifier.width(1.dp).height(22.dp).background(Color.White.copy(alpha = 0.28f)))
                Spacer(Modifier.width(18.dp))
                Text("КИНО И СЕРИАЛЫ", color = muted, fontSize = 11.sp,
                    fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                if (c.st.showGreeting && c.greeting.isNotBlank()) {
                    Spacer(Modifier.width(14.dp))
                    Text(c.greeting, color = muted.copy(alpha = 0.82f), fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier.clip(RoundedCornerShape(50))
                        .background(Color.Black.copy(alpha = 0.34f))
                        .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(50))
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.size(7.dp).clip(RoundedCornerShape(50))
                            .background(if (c.reeloNativeInstalled) Color(0xFF43D9B2) else muted))
                        Text(
                            if (c.reeloNativeInstalled) "REELO NATIVE" else "REELO WEB",
                            color = white.copy(alpha = 0.88f), fontSize = 10.sp,
                            fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp
                        )
                    }
                }
                Spacer(Modifier.width(16.dp))
                ReeloHeaderButton(
                    label = "ПРИЛОЖЕНИЯ",
                    focusRequester = headerAppsFocusRequester,
                    downFocusRequester = c.contentFocus,
                    onClick = c.openApps
                )
                Spacer(Modifier.width(22.dp))
                if (c.st.weatherShow) c.weatherSlot()
                Column(horizontalAlignment = Alignment.Start) {
                    Text(c.timeStr, color = white, fontSize = 25.sp, fontWeight = FontWeight.Light)
                    Text(c.dateStr, color = muted, fontSize = 10.sp, letterSpacing = 1.sp)
                }
                Spacer(Modifier.width(14.dp))
                ReeloSettingsButton(onClick = c.onOpenSettings)
            }

            // Главный материал занимает всё свободное пространство над полкой.
            Column(
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                Column(Modifier.fillMaxWidth(0.56f)) {
                    Text(
                        if (heroItem != null) "ВЫБРАНО ДЛЯ ВАС" else "ВАШ ДОМАШНИЙ КИНОТЕАТР",
                        color = accent, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 2.4.sp
                    )
                    Spacer(Modifier.height(16.dp))
                    Text(
                        heroItem?.title ?: "Всё ваше кино —\nв одном месте",
                        color = white, fontSize = 43.sp, lineHeight = 49.sp,
                        fontWeight = FontWeight.ExtraBold, maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        if (heroItem != null) heroItem.description?.takeIf { it.isNotBlank() }
                            ?: "Подборка из Reelo. Выберите фильм, чтобы перейти к просмотру."
                        else if (c.reeloNativeInstalled)
                            "Откройте Reelo Native и продолжайте смотреть на большом экране."
                        else
                            "Откройте Reelo в браузере или установите приложение для телевизора.",
                        color = muted, fontSize = 15.sp, lineHeight = 23.sp,
                        maxLines = 3, overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(24.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        ReeloLaunchButton(
                            label = if (heroItem != null) "СМОТРЕТЬ  ›"
                                else if (c.reeloNativeInstalled) "ОТКРЫТЬ REELO  ›"
                                else "ОТКРЫТЬ REELO.ONE  ›",
                            focusRequester = c.contentFocus,
                            upFocusRequester = headerAppsFocusRequester,
                            downFocusRequester = secondaryFocusRequester,
                            onClick = if (heroItem != null) ({ c.onPreviewClick(heroItem) }) else c.onOpenReelo
                        )
                        ReeloSecondaryButton(
                            label = if (c.reeloNativeInstalled) "ОТКРЫТЬ ПРИЛОЖЕНИЕ" else "ОТКРЫТЬ REELO.ONE",
                            focusRequester = secondaryFocusRequester,
                            sectionFocusRequester = sectionFocusRequester,
                            upFocusRequester = c.contentFocus,
                            onClick = c.onOpenReelo
                        )
                    }
                }
            }

            ReeloContentShelf(c, reeloItems, accent, Color(0xFF9C5CFF), secondaryFocusRequester, sectionFocusRequester)
            c.statusRow()
        }
    }
}

@Composable
private fun ReeloLaunchButton(label: String, focusRequester: FocusRequester, upFocusRequester: FocusRequester, downFocusRequester: FocusRequester, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = Modifier.width(300.dp).height(62.dp)
            .focusRequester(focusRequester)
            .focusProperties { up = upFocusRequester; down = downFocusRequester }
            .clip(shape)
            .background(Brush.horizontalGradient(listOf(Color(0xFFFA238B), Color(0xFFB72CFF))))
            .border(if (focused) 3.dp else 1.dp, Color.White.copy(alpha = if (focused) 0.95f else 0.25f), shape)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Text(label, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.7.sp)
    }
}

@Composable
private fun ReeloHeaderButton(label: String, focusRequester: FocusRequester, downFocusRequester: FocusRequester, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    Box(
        Modifier.focusRequester(focusRequester)
            .focusProperties { down = downFocusRequester }
            .clip(RoundedCornerShape(11.dp))
            .background(if (focused) Color.White.copy(alpha = 0.18f) else Color.Black.copy(alpha = 0.30f))
            .border(if (focused) 2.dp else 1.dp, Color.White.copy(alpha = if (focused) 0.85f else 0.25f), RoundedCornerShape(11.dp))
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 15.dp, vertical = 11.dp),
        contentAlignment = Alignment.Center
    ) { Text(label, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp) }
}

@Composable
private fun ReeloSettingsButton(onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier.size(44.dp).onFocusChanged { focused = it.isFocused }
            .clip(RoundedCornerShape(13.dp))
            .background(if (focused) Color(0xFFFA238B).copy(alpha = 0.30f) else Color.Black.copy(alpha = 0.34f))
            .border(if (focused) 3.dp else 1.dp, if (focused) Color(0xFFFF65B0) else Color.White.copy(alpha = 0.25f), RoundedCornerShape(13.dp))
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Text("⚙", color = Color.White, fontSize = 23.sp) }
}

@Composable
private fun ReeloSecondaryButton(label: String, focusRequester: FocusRequester, sectionFocusRequester: FocusRequester, upFocusRequester: FocusRequester, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier.height(62.dp)
            .focusRequester(focusRequester)
            .focusProperties { up = upFocusRequester; down = sectionFocusRequester }
            .clip(shape)
            .background(if (focused) Color.White.copy(alpha = 0.18f) else Color.Black.copy(alpha = 0.34f))
            .border(if (focused) 3.dp else 1.dp, Color.White.copy(alpha = if (focused) 0.95f else 0.42f), shape)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) { Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp) }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
private fun ReeloContentShelf(c: HomeCtx, items: List<AppPreviewItem>, pink: Color, purple: Color, secondaryFocusRequester: FocusRequester, sectionFocusRequester: FocusRequester) {
    var selectedSection by remember { mutableStateOf("Все предложения") }
    var menuExpanded by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val sections = remember(items) { items.map { it.section }.filter { it.isNotBlank() }.distinct() }
    LaunchedEffect(sections) {
        if (selectedSection != "Все предложения" && selectedSection !in sections) {
            selectedSection = "Все предложения"
        }
    }
    val visibleItems = remember(items, selectedSection) {
        if (selectedSection == "Все предложения") items else items.filter { it.section == selectedSection }
    }
    val shelfState = rememberLazyListState()
    val visibleKeys = remember(visibleItems) {
        visibleItems.mapIndexed { index, item -> "${previewItemStableKey(item)}#$index" }
    }
    // Requester принадлежит конкретной карточке и не переносится между элементами списка.
    val cardFocusRequesters = remember(visibleKeys) { visibleKeys.map { FocusRequester() } }
    val entryFocusRequester = cardFocusRequesters.getOrNull(shelfState.firstVisibleItemIndex)
        ?: cardFocusRequesters.firstOrNull() ?: FocusRequester.Default
    LaunchedEffect(selectedSection, items.size) { shelfState.scrollToItem(0) }
    Column(Modifier.fillMaxWidth().height(198.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().height(42.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("ИЗ REELO", color = Color(0xFFF5F4F7), fontSize = 13.sp,
                fontWeight = FontWeight.Bold, letterSpacing = 1.8.sp)
            Spacer(Modifier.width(10.dp))
            Text(selectedSection.uppercase(), color = Color(0xFFAAA8B1),
                fontSize = 10.sp, letterSpacing = 1.sp)
            Spacer(Modifier.weight(1f))
            if (c.previewLoading) CircularProgressIndicator(Modifier.size(15.dp), color = pink, strokeWidth = 1.5.dp)
            Box {
                val interaction = remember { MutableInteractionSource() }
                val focused by interaction.collectIsFocusedAsState()
                Row(
                    Modifier.focusRequester(sectionFocusRequester)
                        .focusProperties {
                            up = secondaryFocusRequester
                            down = if (items.isNotEmpty()) entryFocusRequester else FocusRequester.Cancel
                        }
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (focused) Color(0xFFFA238B).copy(alpha = 0.25f) else Color.White.copy(alpha = 0.07f))
                        .border(1.dp, if (focused) Color(0xFFFF65B0) else Color.White.copy(alpha = 0.20f), RoundedCornerShape(10.dp))
                        .clickable(interactionSource = interaction, indication = null) { menuExpanded = true }
                        .padding(horizontal = 13.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("РАЗДЕЛЫ  ▾", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
                }
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    DropdownMenuItem(text = { Text("Все предложения") }, onClick = { selectedSection = "Все предложения"; c.onPreviewFocused(items.firstOrNull()); menuExpanded = false })
                    sections.forEach { section ->
                        DropdownMenuItem(text = { Text(section) }, onClick = { selectedSection = section; c.onPreviewFocused(items.firstOrNull { it.section == section }); menuExpanded = false })
                    }
                }
            }
        }

        if (visibleItems.isEmpty()) {
            Box(
                Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF151517)).border(1.dp, Color.White.copy(alpha = 0.07f), RoundedCornerShape(16.dp))
                    .padding(horizontal = 22.dp, vertical = 12.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Column(verticalArrangement = Arrangement.Center) {
                    Text(
                        when {
                            !c.reeloNativeInstalled -> "Установите Reelo Native — здесь появятся его рекомендации, если приложение публикует их для Android TV."
                            c.previewLoading -> "Загружаем рекомендации Reelo…"
                            c.previewMessage.isNotBlank() -> c.previewMessage
                            else -> "Пока нет карточек от Reelo Native. Откройте приложение — каталог и просмотр доступны там."
                        },
                        color = Color(0xFFAAA8B1), fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis
                    )
                    if (c.reeloNativeInstalled && !c.tvListingsGranted) {
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF2B1830))
                                .clickable(onClick = c.onRequestTvListingsPermission)
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("РАЗРЕШИТЬ РЕКОМЕНДАЦИИ", color = Color(0xFFFA238B),
                                fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
                        }
                    }
                }
            }
        } else {
            LazyRow(
                state = shelfState,
                modifier = Modifier.fillMaxWidth().weight(1f).focusGroup()
                    .focusRestorer {
                        cardFocusRequesters.getOrNull(shelfState.firstVisibleItemIndex)
                            ?: cardFocusRequesters.firstOrNull() ?: FocusRequester.Default
                    },
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(start = 12.dp, top = 5.dp, bottom = 6.dp, end = 28.dp)
            ) {
                itemsIndexed(visibleItems, key = { index, item -> "${previewItemStableKey(item)}#$index" }) { index, item ->
                    val interaction = remember(item.packageName, item.title) { MutableInteractionSource() }
                    val focused by interaction.collectIsFocusedAsState()
                    val shape = RoundedCornerShape(13.dp)
                    Column(
                        modifier = Modifier.width(204.dp)
                            .focusRequester(cardFocusRequesters[index])
                            .focusProperties { up = sectionFocusRequester }
                            .onFocusChanged { if (it.isFocused) c.onPreviewFocused(item) }
                            .clip(shape)
                            .border(if (focused) 3.dp else 1.dp,
                                if (focused) pink else Color.White.copy(alpha = 0.12f), shape)
                            .clickable(interactionSource = interaction, indication = null) { c.onPreviewClick(item) }
                    ) {
                        Box(
                            modifier = Modifier.fillMaxWidth().height(115.dp)
                                .background(Brush.linearGradient(listOf(Color(0xFF242038), Color(0xFF111923)))),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!item.posterUri.isNullOrBlank()) {
                                AsyncImage(
                                    model = remember(item.posterUri) { ImageRequest.Builder(context).data(item.posterUri).size(640, 360).crossfade(false).build() }, contentDescription = item.title,
                                    contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Text(item.title, color = Color.White, fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        Text(item.title, modifier = Modifier.fillMaxWidth().padding(horizontal = 9.dp, vertical = 5.dp),
                            color = if (focused) pink else Color(0xFFF5F4F7), fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}