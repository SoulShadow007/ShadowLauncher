package com.slimbox.pulselauncher

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

@Composable
fun ChannelManagerDialog(
    appLabel: String,
    channels: List<AppPreviewChannel>,
    hiddenIds: Set<Long>,
    accent: Color,
    onToggleHidden: (Long) -> Unit,
    onMove: (Long, Int) -> Unit,
    onHideAll: () -> Unit,
    onShowAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(channels.size) {
        if (channels.isNotEmpty()) runCatching { firstFocus.requestFocus() }
    }
    BackHandler(onBack = onDismiss)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 70.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xF21A1F28))
                .border(1.dp, Color.White.copy(alpha = .16f), RoundedCornerShape(24.dp))
                .padding(22.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Управление каналами",
                    color = Color.White,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    appLabel,
                    color = accent,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    "OK — скрыть или показать канал. Стрелками ▲ и ▼ можно изменить порядок.",
                    color = Color(0xFF9AA3B1),
                    fontSize = 11.sp
                )
                if (channels.isEmpty()) {
                    Text("Приложение пока не опубликовало каналы Android TV.", color = Color.White, fontSize = 13.sp)
                } else {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = 390.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        channels.forEachIndexed { index, channel ->
                            val hidden = channel.id in hiddenIds
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(13.dp))
                                    .background(if (hidden) Color.White.copy(alpha = .025f) else Color.White.copy(alpha = .065f))
                                    .border(
                                        1.dp,
                                        if (hidden) Color.White.copy(alpha = .07f) else accent.copy(alpha = .28f),
                                        RoundedCornerShape(13.dp)
                                    )
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null
                                    ) { onToggleHidden(channel.id) }
                                    .then(if (index == 0) Modifier.focusRequester(firstFocus) else Modifier)
                                    .focusable()
                                    .padding(start = 13.dp, end = 8.dp, top = 7.dp, bottom = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        channel.displayName,
                                        color = if (hidden) Color(0xFF89919D) else Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        if (hidden) "Скрыт" else "Отображается",
                                        color = if (hidden) Color(0xFF89919D) else accent,
                                        fontSize = 10.sp
                                    )
                                }
                                ChannelManagerButton("▲", enabled = index > 0, accent = accent) {
                                    onMove(channel.id, -1)
                                }
                                Spacer(Modifier.width(5.dp))
                                ChannelManagerButton("▼", enabled = index < channels.lastIndex, accent = accent) {
                                    onMove(channel.id, 1)
                                }
                                Spacer(Modifier.width(5.dp))
                                ChannelManagerButton(if (hidden) "Показать" else "Скрыть", true, accent) {
                                    onToggleHidden(channel.id)
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(2.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    ChannelManagerButton("Скрыть все", channels.isNotEmpty(), accent, onHideAll)
                    ChannelManagerButton("Показать все", channels.isNotEmpty(), accent, onShowAll)
                    Spacer(Modifier.weight(1f))
                    ChannelManagerButton("Готово", true, accent, onDismiss)
                }
            }
        }
    }
}

@Composable
private fun ChannelManagerButton(
    label: String,
    enabled: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        Modifier
            .clip(shape)
            .background(if (enabled) accent.copy(alpha = .13f) else Color.White.copy(alpha = .025f))
            .border(1.dp, if (enabled) accent.copy(alpha = .36f) else Color.White.copy(alpha = .06f), shape)
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .focusable(enabled = enabled)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = if (enabled) Color.White else Color(0xFF66707D), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
    }
}
