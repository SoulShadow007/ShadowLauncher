package com.slimbox.pulselauncher

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import org.json.JSONObject
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

/** Источник карточек для приложения на главном экране. */
enum class PreviewMode(val label: String) {
    AUTO("Автоматически"),
    WATCH_NEXT("Продолжить просмотр"),
    RECOMMENDATIONS("Рекомендации"),
    OFF("Не показывать")
}

data class AppPreviewItem(
    val packageName: String,
    val title: String,
    val description: String?,
    val posterUri: String?,
    val intentUri: String?,
    val section: String,
    val lastEngagement: Long,
    val playbackPosition: Long,
    val duration: Long
)

private const val TV_LISTINGS_PERMISSION = "android.permission.READ_TV_LISTINGS"
private const val PREVIEW_PREF_PREFIX = "app_preview_mode_"

// Запрашиваем только используемые поля, чтобы не читать лишние данные из TV Provider.
// Для нестандартных провайдеров ниже предусмотрен безопасный fallback на полный cursor.
private val PREVIEW_PROJECTION = arrayOf(
    "package_name",
    "title",
    "description",
    "poster_art_uri",
    "intent_uri",
    "last_engagement_time_utc_millis",
    "last_playback_position_millis",
    "duration_millis"
)

fun hasTvListingsPermission(context: Context): Boolean =
    Build.VERSION.SDK_INT >= 26 &&
        ContextCompat.checkSelfPermission(context, TV_LISTINGS_PERMISSION) == PackageManager.PERMISSION_GRANTED

fun loadPreviewMode(prefs: SharedPreferences, packageName: String): PreviewMode {
    val value = prefs.getString(PREVIEW_PREF_PREFIX + packageName, PreviewMode.AUTO.name)
    return PreviewMode.values().firstOrNull { it.name == value } ?: PreviewMode.AUTO
}

fun savePreviewMode(prefs: SharedPreferences, packageName: String, mode: PreviewMode) {
    prefs.edit().putString(PREVIEW_PREF_PREFIX + packageName, mode.name).apply()
}

/**
 * Читает только те карточки, которые системный TV Provider разрешает видеть обычному
 * приложению. Без ACCESS_ALL_EPG_DATA (доступен только системным приложениям)
 * провайдер сам ограничивает выдачу собственными и searchable-записями.
 */
suspend fun loadAppPreviews(
    context: Context,
    packageName: String,
    mode: PreviewMode
): List<AppPreviewItem> = withContext(Dispatchers.IO) {
    if (Build.VERSION.SDK_INT < 26 || mode == PreviewMode.OFF || !hasTvListingsPermission(context)) {
        return@withContext emptyList()
    }

    val resolver = context.contentResolver
    val result = ArrayList<AppPreviewItem>(16)

    fun readTable(uri: Uri, section: String, watchNext: Boolean) {
        val cursor = try {
            // Не передаём selection: на некоторых TV Provider это вызывает SecurityException
            // для сторонних лаунчеров. Фильтруем package_name уже в памяти.
            // Сначала читаем только нужные поля; если схема провайдера нестандартная,
            // повторяем запрос без projection для полной обратной совместимости.
            val projected = try {
                resolver.query(uri, PREVIEW_PROJECTION, null, null, null)
            } catch (_: Exception) {
                null
            }
            if (projected != null &&
                projected.getColumnIndex("package_name") >= 0 &&
                projected.getColumnIndex("title") >= 0
            ) {
                projected
            } else {
                projected?.close()
                resolver.query(uri, null, null, null, null)
            }
        } catch (_: Exception) {
            null
        } ?: return

        cursor.use { c ->
            val packageIndex = c.getColumnIndex("package_name")
            val titleIndex = c.getColumnIndex("title")
            val descriptionIndex = c.getColumnIndex("description")
            val posterIndex = c.getColumnIndex("poster_art_uri")
            val intentIndex = c.getColumnIndex("intent_uri")
            val engagementIndex = c.getColumnIndex("last_engagement_time_utc_millis")
            val positionIndex = c.getColumnIndex("last_playback_position_millis")
            val durationIndex = c.getColumnIndex("duration_millis")
            if (packageIndex < 0 || titleIndex < 0) return

            while (c.moveToNext() && result.size < 80) {
                val owner = c.getString(packageIndex) ?: continue
                if (owner != packageName) continue
                val title = c.getString(titleIndex)?.trim().orEmpty()
                if (title.isBlank()) continue
                result.add(
                    AppPreviewItem(
                        packageName = owner,
                        title = title,
                        description = if (descriptionIndex >= 0) c.getString(descriptionIndex) else null,
                        posterUri = if (posterIndex >= 0) c.getString(posterIndex) else null,
                        intentUri = if (intentIndex >= 0) c.getString(intentIndex) else null,
                        section = section,
                        lastEngagement = if (engagementIndex >= 0) c.getLong(engagementIndex) else 0L,
                        playbackPosition = if (positionIndex >= 0) c.getLong(positionIndex) else 0L,
                        duration = if (durationIndex >= 0) c.getLong(durationIndex) else 0L
                    )
                )
            }
        }
    }

    if (mode == PreviewMode.AUTO || mode == PreviewMode.WATCH_NEXT) {
        readTable(Uri.parse("content://android.media.tv/watch_next_program"), "Продолжить просмотр", true)
    }
    if (mode == PreviewMode.AUTO || mode == PreviewMode.RECOMMENDATIONS) {
        readTable(Uri.parse("content://android.media.tv/preview_program"), "Рекомендации", false)
    }

    result.distinctBy { "${it.title.lowercase()}|${it.posterUri.orEmpty()}" }
        .sortedWith(
            compareByDescending<AppPreviewItem> { it.lastEngagement }
                .thenBy { it.section != "Продолжить просмотр" }
        )
        .take(8)
}

fun launchPreviewItem(context: Context, item: AppPreviewItem) {
    val target = try {
        item.intentUri?.takeIf { it.isNotBlank() }?.let {
            Intent.parseUri(it, Intent.URI_INTENT_SCHEME).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
    } catch (_: Exception) {
        null
    }

    try {
        if (target != null) {
            context.startActivity(target)
        } else {
            val fallback = context.packageManager.getLaunchIntentForPackage(item.packageName)
                ?: return
            fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(fallback)
        }
    } catch (_: Exception) {
        try {
            context.packageManager.getLaunchIntentForPackage(item.packageName)?.let {
                it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(it)
            }
        } catch (_: Exception) { }
    }
}


/**
 * Optional high-resolution poster lookup through the official Stremio Cinemeta metadata add-on.
 * Original TV Provider artwork remains the fallback when a confident title match is unavailable.
 */
suspend fun resolveCinemetaPosters(
    items: List<AppPreviewItem>,
    prefs: SharedPreferences
): Map<String, String> = coroutineScope {
    items.distinctBy { it.title }.take(12).map { item ->
        async(Dispatchers.IO) {
            item.title to resolveCinemetaPoster(item.title, prefs)
        }
    }.awaitAll().mapNotNull { (title, poster) ->
        poster?.let { title to it }
    }.toMap()
}

private fun resolveCinemetaPoster(title: String, prefs: SharedPreferences): String? {
    val normalized = title.lowercase(Locale.ROOT)
        .replace(Regex("\\s*\\(\\d{4}\\)\\s*$"), "")
        .replace(Regex("[^\\p{L}\\p{N}]"), "")
    if (normalized.isBlank()) return null
    val cacheKey = "cinemeta_poster_" + normalized.hashCode()
    prefs.getString(cacheKey, null)?.let { return it }

    fun normalize(value: String): String = value.lowercase(Locale.ROOT)
        .replace(Regex("\\s*\\(\\d{4}\\)\\s*$"), "")
        .replace(Regex("[^\\p{L}\\p{N}]"), "")

    for (type in listOf("movie", "series")) {
        var connection: HttpURLConnection? = null
        try {
            val query = URLEncoder.encode(title, "UTF-8").replace("+", "%20")
            connection = (URL("https://v3-cinemeta.strem.io/catalog/$type/top/search=$query.json").openConnection() as HttpURLConnection).apply {
                connectTimeout = 3500
                readTimeout = 3500
                requestMethod = "GET"
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "SlimBoxPulse/2.8")
            }
            if (connection.responseCode !in 200..299) continue
            val root = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            val metas = root.optJSONArray("metas") ?: continue
            var bestPoster: String? = null
            var bestScore = 0
            for (i in 0 until metas.length()) {
                val meta = metas.optJSONObject(i) ?: continue
                val name = meta.optString("name").takeIf { it.isNotBlank() } ?: continue
                val candidate = normalize(name)
                val score = when {
                    candidate == normalized -> 100
                    candidate.startsWith(normalized) || normalized.startsWith(candidate) -> 88
                    candidate.contains(normalized) || normalized.contains(candidate) -> 76
                    else -> 0
                }
                val poster = meta.optString("poster").takeIf { it.startsWith("https://") } ?: continue
                if (score > bestScore) {
                    bestScore = score
                    bestPoster = poster.replace("/poster/medium/", "/poster/large/")
                }
            }
            if (bestScore >= 76 && bestPoster != null) {
                prefs.edit().putString(cacheKey, bestPoster).apply()
                return bestPoster
            }
        } catch (_: Exception) {
            // Metadata lookup is optional; keep the original provider poster on any network error.
        } finally {
            connection?.disconnect()
        }
    }
    return null
}
