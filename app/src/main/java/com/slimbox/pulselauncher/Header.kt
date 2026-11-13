package com.slimbox.pulselauncher

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val HEADER_PAD = 44.dp

/**
 * Верхняя панель. У каждой оболочки своя компоновка:
 * классическая «часы | навигация | погода», по центру (Арт-деко), консольная (PlayStation),
 * витринная (Apple TV) и «шапка газеты» (Бумага).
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
    when (skin.header) {
        HeaderLayout.CLASSIC -> ClassicHeader(skin, accent, timeStr, dateStr, greeting, animated, weatherShow, weatherSlot, navSlot)

        HeaderLayout.CENTERED -> Box(Modifier.fillMaxWidth().padding(horizontal = HEADER_PAD)) {
            Column(Modifier.align(Alignment.TopCenter), horizontalAlignment = Alignment.CenterHorizontally) {
                ClockBlock(timeStr, dateStr, greeting, skin, accent, animated, centered = true)
                Spacer(Modifier.height(6.dp))
                navSlot()
            }
            if (weatherShow) Box(Modifier.align(Alignment.TopEnd)) { weatherSlot(true) }
        }

        HeaderLayout.CONSOLE -> Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = HEADER_PAD),
            verticalAlignment = Alignment.CenterVertically
        ) {
            navSlot()
            Spacer(Modifier.weight(1f))
            if (weatherShow) {
                weatherSlot(true)
                Spacer(Modifier.width(24.dp))
            }
            Text(timeStr, color = skin.text, fontSize = 34.sp, fontFamily = skin.heading, fontWeight = skin.clockWeight, maxLines = 1)
        }

        HeaderLayout.SHOWCASE -> Box(Modifier.fillMaxWidth().padding(horizontal = HEADER_PAD)) {
            Box(Modifier.align(Alignment.TopCenter).padding(top = 6.dp)) { navSlot() }
            if (weatherShow) Box(Modifier.align(Alignment.CenterStart)) { weatherSlot(true) }
            Text(
                timeStr,
                color = skin.text,
                fontSize = 34.sp,
                fontFamily = skin.heading,
                fontWeight = skin.clockWeight,
                maxLines = 1,
                modifier = Modifier.align(Alignment.CenterEnd)
            )
        }

        HeaderLayout.MASTHEAD -> Column(Modifier.fillMaxWidth().padding(horizontal = HEADER_PAD)) {
            // шапка газеты: двойная линия, дата-заголовок, время и погода по краям
            Box(Modifier.fillMaxWidth().height(3.dp).background(skin.ink))
            Spacer(Modifier.height(2.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(skin.ink))
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(150.dp)) { if (weatherShow) weatherSlot(true) }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(dateStr, color = skin.text, fontSize = 30.sp, fontFamily = skin.heading, fontWeight = FontWeight.Bold, maxLines = 1)
                    if (greeting.isNotBlank()) {
                        Text(greeting, color = accent, fontSize = 14.sp, fontFamily = skin.heading, maxLines = 1)
                    }
                }
                Box(Modifier.width(150.dp), contentAlignment = Alignment.CenterEnd) {
                    Text(timeStr, color = skin.text, fontSize = 34.sp, fontFamily = skin.heading, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
            Spacer(Modifier.height(6.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(skin.ink))
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { navSlot() }
        }
    }
}

// Если места мало, погода сжимается, а при совсем узком экране навигация уходит строкой ниже:
// кнопки никогда не пропадают
@Composable
private fun ClassicHeader(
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
