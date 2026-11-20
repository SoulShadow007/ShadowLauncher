package com.slimbox.pulselauncher

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

const val REELO_NATIVE_PACKAGE = "ru.reelo.androidtv.compose"

/**
 * Отдельная главная Reelo Cinema. Это не перекрашенная сетка приложений:
 * большой кинотеатральный hero, широкие информационные панели и один главный
 * переход в настоящий Reelo Native. Каталог намеренно не имитируется локальными карточками.
 */
@Composable
fun ReeloCinemaHome(c: HomeCtx) {
    val bg = Color(0xFF08090B)
    val panel = Color(0xFF151517)
    val white = Color(0xFFF5F4F7)
    val muted = Color(0xFFAAA8B1)
    val pink = Color(0xFFFA238B)
    val purple = Color(0xFFB72CFF)
    val indigo = Color(0xFF6543FF)
    val cyan = Color(0xFF12B7ED)
    val mint = Color(0xFF3DE1C5)

    Column(
        modifier = Modifier.fillMaxSize().background(bg),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().weight(1f).padding(horizontal = 54.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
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
                    color = if (c.reeloNativeInstalled) mint else muted,
                    fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
            }

            Box(
                modifier = Modifier.fillMaxWidth().weight(1f)
                    .clip(RoundedCornerShape(30.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFF21102B), Color(0xFF11131F), Color(0xFF09141B))
                        )
                    )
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
                        Brush.linearGradient(listOf(purple.copy(alpha = 0.55f), pink.copy(alpha = 0.40f), mint.copy(alpha = 0.35f)))
                    ))

                Column(
                    modifier = Modifier.align(Alignment.CenterStart).padding(start = 52.dp, end = 430.dp)
                ) {
                    Text("КИНО НАЧИНАЕТСЯ ЗДЕСЬ", color = pink, fontSize = 12.sp,
                        fontWeight = FontWeight.Bold, letterSpacing = 2.2.sp)
                    Spacer(Modifier.height(16.dp))
                    Text("Всё ваше кино —\nв одном приложении",
                        color = white, fontSize = 39.sp, lineHeight = 46.sp,
                        fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        if (c.reeloNativeInstalled)
                            "Откройте Reelo Native — каталог, ваша библиотека и просмотр на большом экране."
                        else
                            "Откройте Reelo в браузере. Установите Reelo Native, чтобы пользоваться нативным интерфейсом на телевизоре.",
                        color = muted, fontSize = 16.sp, lineHeight = 23.sp, maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(24.dp))
                    ReeloLaunchButton(
                        label = if (c.reeloNativeInstalled) "ОТКРЫТЬ REELO  ›" else "ОТКРЫТЬ REELO.ONE  ›",
                        focusRequester = c.contentFocus,
                        onClick = c.onOpenReelo
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                ReeloFeaturePanel(
                    modifier = Modifier.weight(1f), number = "01", title = "Фильмы и сериалы",
                    description = "Каталог, подборки, поиск и карточки произведений",
                    accent = pink, background = panel
                )
                ReeloFeaturePanel(
                    modifier = Modifier.weight(1f), number = "02", title = "Ваша библиотека",
                    description = "Закладки, история и продолжение просмотра",
                    accent = purple, background = panel
                )
                ReeloFeaturePanel(
                    modifier = Modifier.weight(1f), number = "03", title = "Больше контента",
                    description = "YouTube, IPTV и подключаемые источники",
                    accent = cyan, background = panel
                )
            }
        }

        c.statusRow()
    }
}

@Composable
private fun ReeloLaunchButton(
    label: String,
    focusRequester: FocusRequester,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = Modifier
            .width(300.dp).height(62.dp)
            .then(if (focused) Modifier.focusRequester(focusRequester) else Modifier)
            .clip(shape)
            .background(
                if (focused) Brush.horizontalGradient(listOf(Color(0xFFFF4AA0), Color(0xFF9B43FF)))
                else Brush.horizontalGradient(listOf(Color(0xFFFA238B), Color(0xFFB72CFF)))
            )
            .border(if (focused) 3.dp else 1.dp, Color.White.copy(alpha = if (focused) 0.95f else 0.25f), shape)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .focusable(interactionSource = interaction)
            .padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Text(label, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.7.sp)
    }
}

@Composable
private fun ReeloFeaturePanel(
    modifier: Modifier,
    number: String,
    title: String,
    description: String,
    accent: Color,
    background: Color
) {
    Column(
        modifier = modifier.height(112.dp).clip(RoundedCornerShape(18.dp))
            .background(background).border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(18.dp))
            .padding(horizontal = 22.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(number, color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f).height(1.dp).background(accent.copy(alpha = 0.35f)))
        }
        Spacer(Modifier.height(9.dp))
        Text(title, color = Color(0xFFF5F4F7), fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Spacer(Modifier.height(4.dp))
        Text(description, color = Color(0xFFAAA8B1), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
