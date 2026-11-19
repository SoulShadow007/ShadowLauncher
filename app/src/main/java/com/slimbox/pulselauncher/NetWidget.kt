package com.slimbox.pulselauncher

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Компактный индикатор сети: физический тип подключения, VPN и текущая
 * фактическая скорость передачи. Скорость линка (например, 1000 Мбит/с)
 * намеренно не показывается — это не текущая нагрузка.
 */
@Composable
fun NetStatusItem(info: NetInfo, downMbps: Float, upMbps: Float, showSpeed: Boolean, skin: Skin, accent: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            skin.label("Сеть"),
            color = skin.faint,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = skin.tracking.sp
        )
        Spacer(Modifier.width(8.dp))
        NetworkTypeIcon(info.kind, skin.dim, Modifier.size(19.dp))
        Spacer(Modifier.width(6.dp))
        Text(info.kind, color = skin.text, fontSize = 15.sp, maxLines = 1)
        if (info.vpn) {
            Spacer(Modifier.width(9.dp))
            VpnLockIcon(accent, Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(
                "VPN",
                color = accent,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
        if (showSpeed) {
            Spacer(Modifier.width(12.dp))
            Text("↓ " + fmtMbps(downMbps), color = accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Spacer(Modifier.width(9.dp))
            Text("↑ " + fmtMbps(upMbps), color = skin.dim, fontSize = 14.sp, maxLines = 1)
        }
    }
}

/** Иконка именно физического подключения — Wi-Fi или Ethernet, даже при активном VPN. */
@Composable
fun NetworkTypeIcon(kind: String, color: Color, modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val sw = (w * 0.09f).coerceAtLeast(1f)
        if (kind.startsWith("Wi")) {
            drawArc(
                color = color,
                startAngle = 225f,
                sweepAngle = 90f,
                useCenter = false,
                topLeft = Offset(w * 0.10f, h * 0.05f),
                size = Size(w * 0.80f, h * 0.80f),
                style = Stroke(sw, cap = StrokeCap.Round)
            )
            drawArc(
                color = color,
                startAngle = 225f,
                sweepAngle = 90f,
                useCenter = false,
                topLeft = Offset(w * 0.29f, h * 0.30f),
                size = Size(w * 0.42f, h * 0.42f),
                style = Stroke(sw, cap = StrokeCap.Round)
            )
            drawCircle(color, radius = sw * 1.35f, center = Offset(w * 0.5f, h * 0.82f))
        } else if (kind == "Ethernet") {
            drawRoundRect(
                color = color,
                topLeft = Offset(w * 0.12f, h * 0.12f),
                size = Size(w * 0.76f, h * 0.64f),
                cornerRadius = CornerRadius(w * 0.08f),
                style = Stroke(sw)
            )
            for (i in 0..3) {
                val x = w * (0.29f + i * 0.14f)
                drawLine(color, Offset(x, h * 0.18f), Offset(x, h * 0.47f), sw, cap = StrokeCap.Round)
            }
            drawLine(color, Offset(w * 0.5f, h * 0.76f), Offset(w * 0.5f, h * 0.94f), sw, cap = StrokeCap.Round)
        } else {
            drawCircle(color, radius = w * 0.32f, center = Offset(w * 0.5f, h * 0.5f), style = Stroke(sw))
            drawLine(color, Offset(w * 0.22f, h * 0.78f), Offset(w * 0.78f, h * 0.22f), sw, cap = StrokeCap.Round)
        }
    }
}

/** Значок «замок» — VPN включён. */
@Composable
fun VpnLockIcon(color: Color, modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val sw = w * 0.11f
        drawArc(
            color = color,
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(w * 0.28f, h * 0.08f),
            size = Size(w * 0.44f, h * 0.60f),
            style = Stroke(sw, cap = StrokeCap.Round)
        )
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.16f, h * 0.42f),
            size = Size(w * 0.68f, h * 0.50f),
            cornerRadius = CornerRadius(w * 0.10f)
        )
        drawCircle(Color.Black.copy(alpha = 0.55f), radius = w * 0.07f, center = Offset(w * 0.5f, h * 0.62f))
    }
}
