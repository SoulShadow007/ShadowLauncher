package com.slimbox.pulselauncher

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.TrafficStats
import android.os.SystemClock
import java.io.File
import java.util.Locale

/** Физический тип подключения и признак активного VPN. */
data class NetInfo(val kind: String, val vpn: Boolean)

fun readNetInfo(context: Context): NetInfo {
    return try {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        var eth = false
        var wifi = false
        var vpn = false
        @Suppress("DEPRECATION")
        for (n in cm.allNetworks) {
            val c = cm.getNetworkCapabilities(n) ?: continue
            if (c.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) vpn = true
            if (c.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) eth = true
            if (c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) wifi = true
        }
        val kind = when {
            eth -> "Ethernet"
            wifi -> "Wi‑Fi"
            else -> "Нет сети"
        }
        NetInfo(kind, vpn)
    } catch (_: Exception) {
        NetInfo("—", false)
    }
}

/**
 * Измеряет текущую скорость по счётчикам байт. Предпочтительно берёт физические интерфейсы
 * (eth/wlan), чтобы учитывать реальный трафик по физическому каналу и не считать виртуальный
 * VPN-интерфейс отдельно. Если sysfs закрыт прошивкой, использует системный TrafficStats без
 * искусственного деления скорости — показатели остаются доступными и с VPN, и без него.
 */
class NetSampler {
    private var lastRx = -1L
    private var lastTx = -1L
    private var lastT = 0L

    /** Возвращает (скачивание, отдача) в Мбит/с или null, если данных пока нет. */
    fun sample(): Pair<Float, Float>? {
        val totals = readTotals() ?: return null
        val now = SystemClock.elapsedRealtime()
        var result: Pair<Float, Float>? = null
        if (lastRx >= 0 && now > lastT) {
            val dt = (now - lastT) / 1000f
            val down = ((totals.first - lastRx) * 8f / 1_000_000f / dt).coerceAtLeast(0f)
            val up = ((totals.second - lastTx) * 8f / 1_000_000f / dt).coerceAtLeast(0f)
            result = Pair(down, up)
        }
        lastRx = totals.first
        lastTx = totals.second
        lastT = now
        return result
    }

    private fun isPhysical(name: String): Boolean =
        name.startsWith("eth") || name.startsWith("wlan") || name.startsWith("wl") ||
            name.startsWith("en") || name.startsWith("usb")

    private fun readTotals(): Pair<Long, Long>? {
        try {
            val names = File("/sys/class/net").list()?.filter { isPhysical(it) }
            if (!names.isNullOrEmpty()) {
                var rx = 0L
                var tx = 0L
                var ok = false
                for (n in names) {
                    val r = File("/sys/class/net/$n/statistics/rx_bytes").readText().trim().toLongOrNull()
                    val t = File("/sys/class/net/$n/statistics/tx_bytes").readText().trim().toLongOrNull()
                    if (r != null && t != null) {
                        rx += r
                        tx += t
                        ok = true
                    }
                }
                if (ok) return Pair(rx, tx)
            }
        } catch (_: Exception) {
            // sysfs недоступен — пробуем TrafficStats
        }
        val rx = TrafficStats.getTotalRxBytes()
        val tx = TrafficStats.getTotalTxBytes()
        if (rx == TrafficStats.UNSUPPORTED.toLong() || tx == TrafficStats.UNSUPPORTED.toLong()) return null
        return Pair(rx, tx)
    }
}

fun fmtMbps(v: Float): String =
    if (v >= 100f) String.format(Locale.US, "%.0f Мбит/с", v) else String.format(Locale.US, "%.1f Мбит/с", v)
