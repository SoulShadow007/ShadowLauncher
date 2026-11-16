package com.slimbox.pulselauncher

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val HEADER_PAD = 44.dp

/**
 * Верхняя панель: часы слева, навигация по центру, погода справа.
 * Если места мало, погода сжимается, а при совсем узком экране навигация уходит строкой ниже:
 * кнопки никогда не пропадают.
 */
@Composable
fun TopHeader(
    skin: Skin,
    accent: Color,
    timeStr: String,
    dateStr: String,
    greeting: String,
    animated: Boolean,
    weatherShow: Boolean,
    weatherSlot: @Composable (compact: Boolean) -> Unit,
    navSlot: @Composable () -> Unit
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val avail = maxWidth - HEADER_PAD * 2
        val navW = navWidthEstimate(skin.nav).dp
        val clockW = 230.dp
        val fullW = if (weatherShow) 240.dp else 0.dp
        val compactW = if (weatherShow) 150.dp else 0.dp
        val compactWeather = weatherShow && avail < clockW + navW + fullW + 24.dp
        val weatherW = if (compactWeather) compactW else fullW
        val inline = avail >= clockW + navW + weatherW + 24.dp

        if (inline) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = HEADER_PAD),
                verticalAlignment = Alignment.Top
            ) {
                ClockBlock(timeStr, dateStr, greeting, skin, accent, animated)
                Box(
                    modifier = Modifier.weight(1f).padding(top = 12.dp, start = 12.dp, end = 12.dp),
                    contentAlignment = Alignment.TopCenter
                ) { navSlot() }
                if (weatherShow) weatherSlot(compactWeather)
            }
        } else {
            Column(Modifier.fillMaxWidth().padding(horizontal = HEADER_PAD)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    ClockBlock(timeStr, dateStr, greeting, skin, accent, animated)
                    if (weatherShow) weatherSlot(true)
                }
                Spacer(Modifier.height(8.dp))
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { navSlot() }
            }
        }
    }
}
