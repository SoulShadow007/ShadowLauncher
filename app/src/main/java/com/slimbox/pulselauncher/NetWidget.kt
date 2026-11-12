package com.slimbox.pulselauncher

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Живой виджет сети: тип подключения, значок VPN, скорость сейчас и график за последние секунды. */
@Composable
fun NetWidget(
    info: NetInfo,
    downMbps: Float,
    upMbps: Float,
    history: List<Float>,
    skin: Skin,
    accent: Color
) {
    val shape = skin.shape(minOf(skin.corner, 14))
    Row(
        modifier = Modifier
            .clip(shape)
            .background(skin.surface.copy(alpha = 0.88f))
            .border(1.dp, skin.line, shape)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (info.vpn) {
            VpnLockIcon(accent, Modifier.size(24.dp))
            Spacer(Modifier.width(8.dp))
        }
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    info.kind + (if (info.vpn) " · VPN" else ""),
                    color = skin.dim,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
                val link = info.linkMbps
                if (link != null) {
                    Text("  канал $link Мбит/с", color = skin.faint, fontSize = 12.sp, maxLines = 1)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("↓ " + fmtMbps(downMbps), color = accent, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Spacer(Modifier.width(14.dp))
                Text("↑ " + fmtMbps(upMbps), color = skin.text, fontSize = 15.sp, maxLines = 1)
            }
        }
        Spacer(Modifier.width(12.dp))
        Sparkline(history, accent, Modifier.size(width = 92.dp, height = 30.dp))
    }
}

@Composable
private fun Sparkline(values: List<Float>, color: Color, modifier: Modifier) {
    Canvas(modifier) {
        if (values.size < 2) return@Canvas
        val maxV = maxOf(values.max(), 5f)
        val dx = size.width / (values.size - 1)
        val line = Path()
        val fill = Path()
        values.forEachIndexed { i, v ->
            val x = i * dx
            val y = size.height - (v / maxV) * size.height * 0.9f - 1f
            if (i == 0) {
                line.moveTo(x, y)
                fill.moveTo(x, size.height)
                fill.lineTo(x, y)
            } else {
                line.lineTo(x, y)
                fill.lineTo(x, y)
            }
        }
        fill.lineTo(size.width, size.height)
        fill.close()
        drawPath(fill, color.copy(alpha = 0.18f))
        drawPath(line, color, style = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round))
    }
}

/** Значок «замок» — VPN включён. */
@Composable
fun VpnLockIcon(color: Color, modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val sw = w * 0.11f
        // дужка
        drawArc(
            color = color,
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(w * 0.28f, h * 0.08f),
            size = Size(w * 0.44f, h * 0.60f),
            style = Stroke(sw, cap = StrokeCap.Round)
        )
        // корпус
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.16f, h * 0.42f),
            size = Size(w * 0.68f, h * 0.50f),
            cornerRadius = CornerRadius(w * 0.10f)
        )
        // замочная скважина
        drawCircle(Color.Black.copy(alpha = 0.55f), radius = w * 0.07f, center = Offset(w * 0.5f, h * 0.62f))
    }
}
