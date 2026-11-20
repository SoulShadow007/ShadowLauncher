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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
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

            Box(
                modifier = Modifier.fillMaxWidth().weight(1f)
                    .clip(RoundedCornerShape(30.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF21102B), Color(0xFF11131F), Color(0xFF09141B))))
                    .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(30.dp))
            ) {
                Box(Modifier.align(Alignment.CenterEnd).padding(end = 76.dp).size(330.dp)
                    .clip(CircleShape).background(
                        Brush.radialGradient(listOf(pink.copy(alpha = 0.42f), purple.copy(alpha = 0.18f), Color.Transparent))
                    ))
                Box(Modifier.align(Alignment.CenterEnd).padding(end = 132.dp).size(210.dp)
                    .clip(CircleShape).border(2.dp, cyan.copy(alpha = 0.45f), CircleShape))
                Box(Modifier.align(Alignment.CenterEnd).padding(end = 186.dp).size(112.dp)
                    .clip(CircleShape).background(
                        Brush.linearGradient(listOf(purple.copy(alpha = 0.55f), pink.copy(alpha = 0.40f), Color(0xFF3DE1C5).copy(alpha = 0.35f)))
                    ))

                Column(modifier = Modifier.align(Alignment.CenterStart).padding(start = 52.dp, end = 430.dp)) {
                    Text("КИНО НАЧИНАЕТСЯ ЗДЕСЬ", color = pink, fontSize = 12.sp,
                        fontWeight = FontWeight.Bold, letterSpacing = 2.2.sp)
                    Spacer(Modifier.height(16.dp))
                    Text("Всё ваше кино —\nв одном приложении", color = white, fontSize = 39.sp,
                        lineHeight = 46.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        if (c.reeloNativeInstalled)
                            "Откройте Reelo Native — каталог, ваша библиотека и просмотр на большом экране."
                        else
                            "Откройте Reelo в браузере. Установите Reelo Native, чтобы пользоваться нативным интерфейсом на телевизоре.",
                        color = muted, fontSize = 16.sp, lineHeight = 23.sp, maxLines = 2, overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(24.dp))
                    ReeloLaunchButton(
                        label = if (c.reeloNativeInstalled) "ОТКРЫТЬ REELO  ›" else "ОТКРЫТЬ REELO.ONE  ›",
                        focusRequester = c.contentFocus,
                        onClick = c.onOpenReelo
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

@Composable
private fun ReeloContentShelf(c: HomeCtx, pink: Color, purple: Color) {
    Column(Modifier.fillMaxWidth().height(176.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().height(24.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("ИЗ REELO", color = Color(0xFFF5F4F7), fontSize = 13.sp,
                fontWeight = FontWeight.Bold, letterSpacing = 1.8.sp)
            Spacer(Modifier.width(10.dp))
            Text("РЕКОМЕНДАЦИИ И ПРОДОЛЖЕНИЕ ПРОСМОТРА", color = Color(0xFFAAA8B1),
                fontSize = 10.sp, letterSpacing = 1.sp)
            Spacer(Modifier.weight(1f))
            if (c.previewLoading) CircularProgressIndicator(Modifier.size(15.dp), color = pink, strokeWidth = 1.5.dp)
        }

        if (c.previewItems.isEmpty()) {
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
                modifier = Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = PaddingValues(top = 5.dp, bottom = 6.dp, end = 16.dp)
            ) {
                itemsIndexed(c.previewItems, key = { index, item ->
                    "${item.packageName}-${item.title}-${item.posterUri ?: index}"
                }) { _, item ->
                    val interaction = remember(item.packageName, item.title) { MutableInteractionSource() }
                    val focused by interaction.collectIsFocusedAsState()
                    val shape = RoundedCornerShape(13.dp)
                    Column(
                        modifier = Modifier.width(224.dp)
                            .onFocusChanged { if (it.isFocused) c.onPreviewFocused(item) }
                            .clip(shape)
                            .border(if (focused) 3.dp else 1.dp,
                                if (focused) pink else Color.White.copy(alpha = 0.12f), shape)
                            .clickable(interactionSource = interaction, indication = null) { c.onPreviewClick(item) }
                    ) {
                        Box(
                            modifier = Modifier.fillMaxWidth().height(112.dp)
                                .background(Brush.linearGradient(listOf(Color(0xFF242038), Color(0xFF111923)))),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!item.posterUri.isNullOrBlank()) {
                                AsyncImage(
                                    model = item.posterUri, contentDescription = item.title,
                                    contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Text(item.title, color = Color.White, fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        Text(item.title, modifier = Modifier.fillMaxWidth().padding(horizontal = 9.dp, vertical = 5.dp),
                            color = if (focused) pink else Color(0xFFF5F4F7), fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}
