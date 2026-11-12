package com.slimbox.pulselauncher

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.TrafficStats
import android.net.wifi.WifiManager
import android.os.SystemClock
import java.io.File
import java.util.Locale

/** Состояние сети: тип подключения, включён ли VPN, согласованная скорость канала (Мбит/с). */
data class NetInfo(val kind: String, val vpn: Boolean, val linkMbps: Int?)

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
        val link: Int? = when (kind) {
            "Ethernet" -> readEthernetSpeed()
            "Wi‑Fi" -> try {
                val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
                @Suppress("DEPRECATION")
                wm.connectionInfo?.linkSpeed?.takeIf { it > 0 }
            } catch (_: Exception) {
                null
            }
            else -> null
        }
        NetInfo(kind, vpn, link)
    } catch (_: Exception) {
        NetInfo("—", false, null)
    }
}

private fun readEthernetSpeed(): Int? = try {
    File("/sys/class/net").listFiles()
        ?.filter { it.name.startsWith("eth") }
        ?.mapNotNull { File(it, "speed").readText().trim().toIntOrNull() }
        ?.firstOrNull { it > 0 }
} catch (_: Exception) {
    null
}

/**
 * Измеряет текущую скорость по счётчикам байт. Предпочтительно берёт физические интерфейсы
 * (eth/wlan), чтобы трафик VPN-туннеля не учитывался дважды. Если sysfs закрыт прошивкой,
 * использует TrafficStats (при включённом VPN значение делится пополам — туннель считается отдельно).
 */
class NetSampler {
    private var lastRx = -1L
    private var lastTx = -1L
    private var lastT = 0L

    /** Возвращает (скачивание, отдача) в Мбит/с или null, если данных пока нет. */
    fun sample(vpnActive: Boolean): Pair<Float, Float>? {
        val totals = readTotals(vpnActive) ?: return null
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

    private fun readTotals(vpnActive: Boolean): Pair<Long, Long>? {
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
        return if (vpnActive) Pair(rx / 2, tx / 2) else Pair(rx, tx)
    }
}

fun fmtMbps(v: Float): String =
    if (v >= 100f) String.format(Locale.US, "%.0f Мбит/с", v) else String.format(Locale.US, "%.1f Мбит/с", v)
