package com.slimbox.pulselauncher

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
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
import java.security.MessageDigest
import java.util.Locale
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

/** Репозиторий, из которого лаунчер берёт обновления (GitHub Releases). */
const val UPDATE_REPO = "SoulShadow007/ShadowLauncher"

/** versionCode = BUILD_OFFSET + номер сборки в GitHub Actions: так версии только растут. */
const val BUILD_OFFSET = 1000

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
    private const val MAX_APK_BYTES = 100L * 1024L * 1024L
    private const val EXPECTED_CERT_SHA256 = "62EFF485AE34E7528BAF1D51CA07E479223973F8277CD3EDF04DCDB29B18B59C"
    private val allowedDownloadHosts = setOf("api.github.com", "release-assets.githubusercontent.com", "objects.githubusercontent.com", "github-releases.githubusercontent.com")

    internal fun isTrustedDownloadUrl(value: String): Boolean = try {
        val parsed = URI(value)
        parsed.scheme.equals("https", ignoreCase = true) &&
            parsed.host?.lowercase(Locale.ROOT)?.let { it in allowedDownloadHosts } == true &&
            (parsed.port == -1 || parsed.port == 443) &&
            parsed.rawUserInfo == null &&
            parsed.rawFragment == null
    } catch (_: Exception) {
        false
    }

    private fun validateDownloadUrl(value: String) {
        if (!isTrustedDownloadUrl(value)) {
            throw UpdateException("GitHub перенаправил загрузку на недоверенный адрес")
        }
    }

    @Suppress("DEPRECATION")
    private fun verifyDownloadedApk(context: Context, apk: File, info: UpdateInfo) {
        fun reject(message: String): Nothing { apk.delete(); throw UpdateException(message) }
        if (!apk.isFile || apk.length() != info.size || apk.length() > MAX_APK_BYTES) reject("Размер APK не совпадает с релизом")
        val digest = MessageDigest.getInstance("SHA-256")
        apk.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) { val count = input.read(buffer); if (count < 0) break; digest.update(buffer, 0, count) }
        }
        val actualHash = digest.digest().joinToString("") { "%02X".format(it) }
        if (actualHash != info.sha256) reject("SHA-256 APK не совпадает с GitHub Release")
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val archive = context.packageManager.getPackageArchiveInfo(apk.absolutePath, flags) ?: reject("Файл не является корректным APK")
        if (archive.packageName != context.packageName) reject("APK предназначен для другого приложения")
        val version = if (Build.VERSION.SDK_INT >= 28) archive.longVersionCode else archive.versionCode.toLong()
        if (version != (info.build + BUILD_OFFSET).toLong()) reject("Версия APK не совпадает с номером сборки релиза")
        val signatures = if (Build.VERSION.SDK_INT >= 28) archive.signingInfo?.apkContentsSigners else archive.signatures
        if (signatures == null || signatures.size != 1) reject("Не удалось проверить сертификат APK")
        val certHash = MessageDigest.getInstance("SHA-256").digest(signatures[0].toByteArray()).joinToString("") { "%02X".format(it) }
        if (certHash != EXPECTED_CERT_SHA256) reject("Подпись APK не совпадает с production-сертификатом")
    }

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
                    ?: throw UpdateException("Пока нет dev-релиза. Дождитесь завершения CI-сборки ветки shadowdeck-rebuild.")
            } else JSONObject(response)

            val tag = release.optString("tag_name")
            val build = if (developmentChannel) tag.removePrefix("dev-build-").toIntOrNull()
                else tag.removePrefix("build-").toIntOrNull()
            if (build == null) throw UpdateException("Неизвестный формат релиза: $tag")

            val assets = release.optJSONArray("assets") ?: throw UpdateException("В релизе нет файла APK")
            var id = 0L
            var size = 0L
            var digest = ""
            var selectedPriority = Int.MAX_VALUE
            for (i in 0 until assets.length()) {
                val asset = assets.getJSONObject(i)
                val assetName = asset.optString("name")
                // Новое имя ShadowDeck имеет приоритет; старые имена оставлены
                // для совместимости с уже опубликованными релизами.
                val priority = when (assetName) {
                    "ShadowDeck.apk" -> 0
                    "SlimBox-Pulse.apk" -> 1
                    "app-release.apk" -> 2
                    else -> continue
                }
                if (priority < selectedPriority) {
                    id = asset.optLong("id")
                    size = asset.optLong("size")
                    digest = asset.optString("digest")
                    selectedPriority = priority
                }
            }
            if (id == 0L) throw UpdateException("В релизе нет APK ShadowDeck.apk (или совместимого старого файла)")
            if (size <= 0L || size > MAX_APK_BYTES) throw UpdateException("Недопустимый размер APK в релизе")
            if (!digest.matches(Regex("(?i)^sha256:[0-9a-f]{64}$"))) throw UpdateException("У релиза нет SHA-256 от GitHub. Нужен новый релиз.")
            UpdateInfo(build, release.optString("name"), release.optString("body"), id, size, digest.substringAfter(":").uppercase(Locale.ROOT))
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

            try {
                var url = "https://api.github.com/repos/$UPDATE_REPO/releases/assets/${info.assetId}"
            var sendAuth = true
            var redirects = 0
            var conn: HttpURLConnection
            while (true) {
                validateDownloadUrl(url)
                conn = URL(url).openConnection() as HttpURLConnection
                conn.instanceFollowRedirects = false
                conn.connectTimeout = 15000
                conn.readTimeout = 30000
                conn.setRequestProperty("Accept", "application/octet-stream")
                if (sendAuth && token.isNotBlank()) conn.setRequestProperty("Authorization", "Bearer ${token.trim()}")
                val code = conn.responseCode
                if (code in 300..399) {
                    val loc = conn.getHeaderField("Location") ?: throw IOException("Нет адреса перенаправления")
                    conn.disconnect()
                    validateDownloadUrl(loc)
                    url = loc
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
            val total = conn.contentLengthLong
            if (total > 0 && total != info.size) {
                conn.disconnect()
                throw UpdateException("Размер загружаемого файла не совпадает с релизом")
            }
            try {
                conn.inputStream.use { input ->
                    FileOutputStream(out).use { o ->
                        val buf = ByteArray(64 * 1024)
                        var done = 0L
                        var lastPercent = -1
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            done += n
                            if (done > info.size || done > MAX_APK_BYTES) throw UpdateException("Размер APK превышает допустимый предел")
                            o.write(buf, 0, n)
                            if (total > 0) {
                                val p = (done * 100 / total).toInt().coerceIn(0, 100)
                                if (p != lastPercent) {
                                    lastPercent = p
                                    onProgress(p)
                                }
                            }
                        }
                    }
                }
            } finally {
                conn.disconnect()
            }
                verifyDownloadedApk(context, out, info)
                out
            } catch (e: Exception) {
                out.delete()
                throw e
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
        params.setAppPackageName(context.packageName)
        params.setSize(apk.length())
        val id = installer.createSession(params)
        var committed = false
        try {
            installer.openSession(id).use { session ->
                apk.inputStream().use { input ->
                    session.openWrite("ShadowDeck.apk", 0, apk.length()).use { out ->
                        input.copyTo(out)
                        session.fsync(out)
                    }
                }
                val intent = Intent(context, InstallReceiver::class.java)
                // PackageInstaller добавляет результат операции в callback Intent,
                // поэтому на Android 12+ PendingIntent должен оставаться mutable.
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
                val pending = PendingIntent.getBroadcast(context, id, intent, flags)
                session.commit(pending.intentSender)
                committed = true
            }
            // Файл уже скопирован в PackageInstaller session — освобождаем cache.
            apk.delete()
        } catch (e: Exception) {
            if (!committed) runCatching { installer.abandonSession(id) }
            throw e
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
