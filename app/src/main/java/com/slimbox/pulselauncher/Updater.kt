package com.slimbox.pulselauncher

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** Репозиторий, из которого лаунчер берёт обновления (GitHub Releases). */
const val UPDATE_REPO = "SoulShadow007/ShadowLauncher"

/** versionCode = BUILD_OFFSET + номер сборки в GitHub Actions: так версии только растут. */
const val BUILD_OFFSET = 1000
private const val MAX_UPDATE_APK_BYTES = 100L * 1024L * 1024L

data class UpdateInfo(val build: Int, val title: String, val notes: String, val assetId: Long, val size: Long, val sha256: String)

class UpdateException(message: String) : Exception(message)

/** Состояния окна обновления. */
sealed class UpdateUi {
    object Hidden : UpdateUi()
    object Checking : UpdateUi()
    data class UpToDate(val build: Int) : UpdateUi()
    data class Available(val info: UpdateInfo) : UpdateUi()
    data class Downloading(val percent: Int) : UpdateUi()
    object Installing : UpdateUi()
    data class NeedPermission(val info: UpdateInfo) : UpdateUi()
    data class Error(val message: String) : UpdateUi()
}

object Updater {

    @Suppress("DEPRECATION")
    fun installedVersionCode(context: Context): Int = try {
        val pi = context.packageManager.getPackageInfo(context.packageName, 0)
        if (Build.VERSION.SDK_INT >= 28) pi.longVersionCode.toInt() else pi.versionCode
    } catch (_: Exception) {
        0
    }

    fun installedVersionName(context: Context): String = try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "?"
    } catch (_: Exception) {
        "?"
    }

    fun installedBuild(context: Context): Int = installedVersionCode(context) - BUILD_OFFSET

    fun isDevelopmentBuild(context: Context): Boolean = installedVersionName(context).contains("-dev.")

    fun isNewer(context: Context, info: UpdateInfo): Boolean = info.build + BUILD_OFFSET > installedVersionCode(context)

    /**
     * Для dev-сборок ищем последний prerelease с тегом dev-build-N,
     * для обычной версии — последний стабильный релиз build-N.
     */
    suspend fun fetchLatest(token: String, developmentChannel: Boolean): UpdateInfo = withContext(Dispatchers.IO) {
        val endpoint = if (developmentChannel) {
            "https://api.github.com/repos/$UPDATE_REPO/releases?per_page=30"
        } else {
            "https://api.github.com/repos/$UPDATE_REPO/releases/latest"
        }
        val conn = URL(endpoint).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 10000
            conn.readTimeout = 15000
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            if (token.isNotBlank()) conn.setRequestProperty("Authorization", "Bearer ${token.trim()}")
            val code = conn.responseCode
            if (code == 401 || code == 403) {
                throw UpdateException("Токен GitHub не подошёл (код $code). Проверьте его в настройках.")
            }
            if (code == 404) {
                throw UpdateException(
                    if (token.isBlank()) "Репозиторий закрытый: введите токен GitHub (только чтение)."
                    else "Релизов пока нет или у токена нет доступа к репозиторию."
                )
            }
            if (code !in 200..299) throw UpdateException("GitHub ответил кодом $code")

            val response = conn.inputStream.bufferedReader().use { it.readText() }
            val release = if (developmentChannel) {
                val releases = org.json.JSONArray(response)
                (0 until releases.length())
                    .map { releases.getJSONObject(it) }
                    .firstOrNull { it.optString("tag_name").startsWith("dev-build-") }
                    ?: throw UpdateException("Пока нет dev-релиза. Дождитесь завершения CI-сборки ветки ultimate-redesign.")
            } else JSONObject(response)

            val tag = release.optString("tag_name")
            val build = if (developmentChannel) tag.removePrefix("dev-build-").toIntOrNull()
                else tag.removePrefix("build-").toIntOrNull()
            if (build == null) throw UpdateException("Неизвестный формат релиза: $tag")

            val assets = release.optJSONArray("assets") ?: throw UpdateException("В релизе нет файла APK")
            var id = 0L
            var size = 0L
            var sha256 = ""
            for (i in 0 until assets.length()) {
                val asset = assets.getJSONObject(i)
                // Старые релизы фактически опубликованы как app-release.apk:
                // gh release create трактовал #SlimBox-Pulse.apk как часть пути, а не alias.
                // Поддерживаем оба имени для совместимости со старыми и новыми релизами.
                val assetName = asset.optString("name")
                if (assetName == "SlimBox-Pulse.apk" || (assetName == "app-release.apk" && id == 0L)) {
                    id = asset.getLong("id")
                    size = asset.optLong("size")
                    sha256 = asset.optString("digest").removePrefix("sha256:").lowercase()
                    if (assetName == "SlimBox-Pulse.apk") break
                }
            }
            if (id == 0L) throw UpdateException("В релизе нет файла SlimBox-Pulse.apk")
            if (!sha256.matches(Regex("^[0-9a-f]{64}$"))) {
                throw UpdateException("GitHub не предоставил корректную SHA-256 контрольную сумму APK")
            }
            if (size <= 0L || size > MAX_UPDATE_APK_BYTES) {
                throw UpdateException("Некорректный размер APK в релизе")
            }
            UpdateInfo(build, release.optString("name"), release.optString("body"), id, size, sha256)
        } finally {
            conn.disconnect()
        }
    }

    /**
     * Скачивает APK. GitHub отвечает перенаправлением на подписанную ссылку хранилища:
     * заголовок авторизации туда передавать нельзя, поэтому переходы выполняем вручную.
     */
    suspend fun download(context: Context, info: UpdateInfo, token: String, onProgress: suspend (Int) -> Unit): File =
        withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            val out = File(dir, "update.apk")
            if (out.exists()) out.delete()

            var url = "https://api.github.com/repos/$UPDATE_REPO/releases/assets/${info.assetId}"
            var sendAuth = true
            var redirects = 0
            var conn: HttpURLConnection
            while (true) {
                conn = URL(url).openConnection() as HttpURLConnection
                conn.instanceFollowRedirects = false
                conn.connectTimeout = 15000
                conn.readTimeout = 30000
                conn.setRequestProperty("Accept", "application/octet-stream")
                if (sendAuth && token.isNotBlank()) conn.setRequestProperty("Authorization", "Bearer ${token.trim()}")
                val code = conn.responseCode
                if (code in 300..399) {
                    val loc = conn.getHeaderField("Location") ?: throw IOException("Нет адреса перенаправления")
                    val redirect = Uri.parse(loc)
                    val host = redirect.host?.lowercase().orEmpty()
                    val trustedHost = host == "api.github.com" || host == "github.com" ||
                        host.endsWith(".githubusercontent.com")
                    if (redirect.scheme != "https" || !trustedHost || redirect.userInfo != null) {
                        conn.disconnect()
                        throw UpdateException("Небезопасное перенаправление при скачивании APK")
                    }
                    conn.disconnect()
                    url = redirect.toString()
                    sendAuth = false
                    if (++redirects > 5) throw IOException("Слишком много перенаправлений")
                    continue
                }
                if (code !in 200..299) {
                    conn.disconnect()
                    throw UpdateException("Не удалось скачать файл (код $code)")
                }
                break
            }
            val total = info.size
            val contentLength = conn.contentLengthLong
            if (contentLength > 0L && contentLength != total) {
                conn.disconnect()
                throw UpdateException("Размер APK не совпадает с данными релиза")
            }
            val digest = MessageDigest.getInstance("SHA-256")
            var downloaded = 0L
            try {
                conn.inputStream.use { input ->
                    FileOutputStream(out).use { o ->
                        val buf = ByteArray(64 * 1024)
                        var lastPercent = -1
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            downloaded += n
                            if (downloaded > MAX_UPDATE_APK_BYTES || downloaded > total) {
                                throw UpdateException("Размер скачанного APK превышает допустимый")
                            }
                            o.write(buf, 0, n)
                            digest.update(buf, 0, n)
                            val p = (downloaded * 100 / total).toInt().coerceIn(0, 100)
                            if (p != lastPercent) {
                                lastPercent = p
                                onProgress(p)
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                out.delete()
                throw e
            } finally {
                conn.disconnect()
            }
            if (downloaded != total) {
                out.delete()
                throw UpdateException("Скачанный APK неполный: размер не совпадает с релизом")
            }
            val actualSha256 = digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
            if (!actualSha256.equals(info.sha256, ignoreCase = true)) {
                out.delete()
                throw UpdateException("Контрольная сумма APK не совпала. Установка отменена.")
            }
            try {
                verifyPackageSignature(context, out)
            } catch (e: Exception) {
                out.delete()
                if (e is UpdateException) throw e
                throw UpdateException("Не удалось проверить подпись APK. Установка отменена.")
            }
            out
        }

    @Suppress("DEPRECATION")
    private fun verifyPackageSignature(context: Context, apk: File) {
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= 28) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }
        val installed = pm.getPackageInfo(context.packageName, flags)
        val candidate = pm.getPackageArchiveInfo(apk.absolutePath, flags)
            ?: throw UpdateException("Android не смог прочитать скачанный APK")
        if (candidate.packageName != context.packageName) {
            throw UpdateException("APK принадлежит другому приложению. Установка отменена.")
        }
        val installedSigners = if (Build.VERSION.SDK_INT >= 28) {
            installed.signingInfo?.apkContentsSigners
        } else {
            installed.signatures
        } ?: emptyArray()
        val candidateSigners = if (Build.VERSION.SDK_INT >= 28) {
            candidate.signingInfo?.apkContentsSigners
        } else {
            candidate.signatures
        } ?: emptyArray()
        val installedSet = installedSigners.map { it.toCharsString() }.toSet()
        val candidateSet = candidateSigners.map { it.toCharsString() }.toSet()
        if (installedSet.isEmpty() || installedSet != candidateSet) {
            throw UpdateException("Подпись APK не совпадает с установленной версией. Обновление заблокировано.")
        }
    }

    fun canInstall(context: Context): Boolean =
        Build.VERSION.SDK_INT < 26 || context.packageManager.canRequestPackageInstalls()

    /** Открывает системный экран «Установка неизвестных приложений» для лаунчера. false — на прошивке его нет. */
    fun openInstallPermission(context: Context): Boolean = try {
        context.startActivity(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        true
    } catch (_: Exception) {
        false
    }

    /** Передаёт APK системному установщику; подтверждение пользователь даёт на экране пультом. */
    fun install(context: Context, apk: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            apk.inputStream().use { input ->
                session.openWrite("pulse.apk", 0, apk.length()).use { out ->
                    input.copyTo(out)
                    session.fsync(out)
                }
            }
            val intent = Intent(context, InstallReceiver::class.java)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            val pending = PendingIntent.getBroadcast(context, id, intent, flags)
            session.commit(pending.intentSender)
        }
    }
}

/** Получает результат установки: просит подтверждение у пользователя или сообщает об ошибке. */
class InstallReceiver : BroadcastReceiver() {
    @Suppress("DEPRECATION")
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                if (confirm != null) {
                    confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    try { context.startActivity(confirm) } catch (_: Exception) { }
                }
            }
            PackageInstaller.STATUS_SUCCESS -> { /* процесс будет перезапущен системой */ }
            else -> {
                val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "неизвестная ошибка"
                Toast.makeText(context, "Обновление не установлено: $msg", Toast.LENGTH_LONG).show()
            }
        }
    }
}
