package com.slimbox.pulselauncher

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusProperties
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

const val REELO_NATIVE_PACKAGE = "ru.reelo.androidtv.compose"

/**
 * Отдельная главная Reelo Cinema. Каталог не подменяется выдуманными карточками:
 * показываем реальные рекомендации, опубликованные Reelo Native для Android TV.
 */
@Composable
fun ReeloCinemaHome(c: HomeCtx) {
    val bg = Color(0xFF08090B)
    val white = Color(0xFFF5F4F7)
    val muted = Color(0xFFAAA8B1)
    val pink = Color(0xFFFA238B)
    val purple = Color(0xFFB72CFF)
    val cyan = Color(0xFF12B7ED)

    Column(
        modifier = Modifier.fillMaxSize().background(bg),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().weight(1f).padding(horizontal = 54.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Reelo", color = white, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.width(16.dp))
                Box(Modifier.width(1.dp).height(24.dp).background(Color.White.copy(alpha = 0.18f)))
                Spacer(Modifier.width(16.dp))
                Text("ВАШ ДОМАШНИЙ КИНОТЕАТР", color = muted, fontSize = 12.sp,
                    fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                Spacer(Modifier.weight(1f))
                Text(if (c.reeloNativeInstalled) "NATIVE ПОДКЛЮЧЁН" else "ВЕБ-ВЕРСИЯ",
                    color = if (c.reeloNativeInstalled) Color(0xFF3DE1C5) else muted,
                    fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
            }

            val heroItem = c.selectedPreview ?: c.previewItems.firstOrNull()
            Box(
                modifier = Modifier.fillMaxWidth().weight(1f)
                    .clip(RoundedCornerShape(28.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF24102B), Color(0xFF101622), Color(0xFF08131A))))
                    .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(28.dp))
            ) {
                if (heroItem != null && !heroItem.posterUri.isNullOrBlank()) {
                    // Один слой изображения без дублирования: сохраняем исходные пропорции
                    // и не показываем вторую уменьшенную копию поверх растянутого фона.
                    AsyncImage(
                        model = heroItem.posterUri,
                        contentDescription = heroItem.title,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize().padding(start = 400.dp, end = 28.dp, top = 18.dp, bottom = 18.dp)
                    )
                    Box(
                        Modifier.fillMaxSize().background(
                            Brush.horizontalGradient(
                                0f to Color(0xF008090B),
                                0.48f to Color(0xB808090B),
                                1f to Color(0x1808090B)
                            )
                        )
                    )
                    Box(Modifier.fillMaxSize().background(
                        Brush.verticalGradient(listOf(Color.Transparent, Color(0x9908090B)))
                    ))
                } else {
                    Box(Modifier.align(Alignment.CenterEnd).padding(end = 54.dp).size(310.dp)
                        .clip(RoundedCornerShape(36.dp)).background(
                            Brush.radialGradient(listOf(pink.copy(alpha = 0.32f), purple.copy(alpha = 0.16f), Color.Transparent))
                        ))
                    Box(Modifier.align(Alignment.CenterEnd).padding(end = 118.dp).size(190.dp)
                        .clip(RoundedCornerShape(28.dp)).border(2.dp, cyan.copy(alpha = 0.32f), RoundedCornerShape(28.dp)))
                    Box(Modifier.align(Alignment.CenterEnd).padding(end = 170.dp).size(112.dp)
                        .clip(RoundedCornerShape(22.dp)).background(
                            Brush.linearGradient(listOf(purple.copy(alpha = 0.45f), pink.copy(alpha = 0.32f), cyan.copy(alpha = 0.24f)))
                        ))
                }

                Column(modifier = Modifier.align(Alignment.CenterStart).padding(start = 48.dp, end = 390.dp)) {
                    Text(
                        if (heroItem != null) "РЕКОМЕНДУЕМ ВАМ" else "ВАШ ДОМАШНИЙ КИНОТЕАТР",
                        color = pink, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.2.sp
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        heroItem?.title ?: "Всё ваше кино —\nв одном приложении",
                        color = white, fontSize = 37.sp, lineHeight = 44.sp,
                        fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        if (heroItem != null) heroItem.description?.takeIf { it.isNotBlank() } ?: "Подборка из Reelo. Выберите, чтобы открыть просмотр."
                        else if (c.reeloNativeInstalled)
                            "Каталог, ваша библиотека и просмотр на большом экране — в Reelo Native."
                        else
                            "Откройте Reelo в браузере или установите Reelo Native для телевизора.",
                        color = muted, fontSize = 15.sp, lineHeight = 22.sp, maxLines = 2, overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(22.dp))
                    ReeloLaunchButton(
                        label = if (heroItem != null) "СМОТРЕТЬ  ›" else if (c.reeloNativeInstalled) "ОТКРЫТЬ REELO  ›" else "ОТКРЫТЬ REELO.ONE  ›",
                        focusRequester = c.contentFocus,
                        onClick = if (heroItem != null) ({ c.onPreviewClick(heroItem) }) else c.onOpenReelo
                    )
                }
            }

            ReeloContentShelf(c, pink, purple)
        }

        c.statusRow()
    }
}

@Composable
private fun ReeloLaunchButton(label: String, focusRequester: FocusRequester, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = Modifier.width(300.dp).height(62.dp)
            .focusRequester(focusRequester)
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
private fun ReeloContentShelf(c: HomeCtx, pink: Color, purple: Color) {
    var selectedSection by remember { mutableStateOf("Все предложения") }
    var menuExpanded by remember { mutableStateOf(false) }
    val sections = remember(c.previewItems) { c.previewItems.map { it.section }.filter { it.isNotBlank() }.distinct() }
    val visibleItems = remember(c.previewItems, selectedSection) {
        if (selectedSection == "Все предложения") c.previewItems else c.previewItems.filter { it.section == selectedSection }
    }
    Column(Modifier.fillMaxWidth().height(178.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().height(24.dp),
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
                var gearFocused by remember { mutableStateOf(false) }
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.size(42.dp)
                        .onFocusChanged { gearFocused = it.isFocused }
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (gearFocused) Color(0xFFFA238B).copy(alpha = 0.28f) else Color.White.copy(alpha = 0.06f))
                        .border(
                            if (gearFocused) 3.dp else 1.dp,
                            if (gearFocused) Color(0xFFFF65B0) else Color.White.copy(alpha = 0.22f),
                            RoundedCornerShape(12.dp)
                        )
                ) {
                    Text("⚙", color = if (gearFocused) Color.White else Color(0xFFFF65B0), fontSize = 22.sp)
                }
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    DropdownMenuItem(text = { Text("Все предложения") }, onClick = { selectedSection = "Все предложения"; c.onPreviewFocused(c.previewItems.firstOrNull()); menuExpanded = false })
                    sections.forEach { section ->
                        DropdownMenuItem(text = { Text(section) }, onClick = { selectedSection = section; c.onPreviewFocused(c.previewItems.firstOrNull { it.section == section }); menuExpanded = false })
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
                modifier = Modifier.fillMaxWidth().weight(1f).focusProperties { right = androidx.compose.ui.focus.FocusRequester.Cancel },
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(top = 5.dp, bottom = 6.dp, end = 16.dp)
            ) {
                itemsIndexed(visibleItems, key = { index, item ->
                    "${item.packageName}-${item.title}-${item.posterUri ?: index}"
                }) { _, item ->
                    val interaction = remember(item.packageName, item.title) { MutableInteractionSource() }
                    val focused by interaction.collectIsFocusedAsState()
                    val shape = RoundedCornerShape(13.dp)
                    Column(
                        modifier = Modifier.width(204.dp)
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
                                    model = item.posterUri, contentDescription = item.title,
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
