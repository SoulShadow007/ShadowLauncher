package com.slimbox.pulselauncher

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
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
