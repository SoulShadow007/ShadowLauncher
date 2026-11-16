package com.slimbox.pulselauncher

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
 * Пункт «СЕТЬ» в строке показателей: тип подключения, текущая скорость (если включена)
 * и значок замка, пока включён VPN. Без VPN значка нет.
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
        if (info.vpn) {
            VpnLockIcon(accent, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
        }
        val link = info.linkMbps
        Text(
            info.kind + (if (link != null) " $link" else ""),
            color = skin.text,
            fontSize = 15.sp,
            maxLines = 1
        )
        if (showSpeed) {
            Spacer(Modifier.width(10.dp))
            Text("↓ " + fmtMbps(downMbps), color = accent, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Spacer(Modifier.width(10.dp))
            Text("↑ " + fmtMbps(upMbps), color = skin.dim, fontSize = 15.sp, maxLines = 1)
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
