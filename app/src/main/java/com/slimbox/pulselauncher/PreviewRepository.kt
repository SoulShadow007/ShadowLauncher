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
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/** Источник карточек для приложения на главном экране. */
enum class PreviewMode(val label: String) {
    POPULAR("Популярное"),
    WATCHING("Смотрю"),
    NEW("Новое"),
    RECOMMENDED("Рекомендации"),
    OFF("Выключен");

    val title: String get() = label
    fun next(): PreviewMode = values()[(ordinal + 1) % values().size]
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
    val duration: Long,
    val releaseDate: String = "",
    val interactionCount: Long = 0L,
    val weight: Int = 0
)

/** A real Android TV home-screen channel published by one application. */
data class AppPreviewChannel(
    val id: Long,
    val packageName: String,
    val displayName: String,
    val browsable: Boolean
)

private const val TV_LISTINGS_PERMISSION = "android.permission.READ_TV_LISTINGS"
private const val PREVIEW_PREF_PREFIX = "app_preview_mode_"

// Запрашиваем только используемые поля, чтобы не читать лишние данные из TV Provider.
// Для нестандартных провайдеров ниже предусмотрен безопасный fallback на полный cursor.
private val PREVIEW_PROJECTION = arrayOf(
    "package_name",
    "title",
    "short_description",
    "poster_art_uri",
    "intent_uri",
    "last_engagement_time_utc_millis",
    "last_playback_position_millis",
    "duration_millis",
    "release_date",
    "interaction_count",
    "weight",
    "interaction_type"
)

fun hasTvListingsPermission(context: Context): Boolean =
    Build.VERSION.SDK_INT >= 26 &&
        ContextCompat.checkSelfPermission(context, TV_LISTINGS_PERMISSION) == PackageManager.PERMISSION_GRANTED

fun loadPreviewMode(prefs: SharedPreferences, packageName: String): PreviewMode {
    val value = prefs.getString(PREVIEW_PREF_PREFIX + packageName, PreviewMode.POPULAR.name)
    return when (value) {
        "AUTO" -> PreviewMode.POPULAR
        "WATCH_NEXT" -> PreviewMode.WATCHING
        "RECOMMENDATIONS" -> PreviewMode.RECOMMENDED
        else -> PreviewMode.values().firstOrNull { it.name == value } ?: PreviewMode.POPULAR
    }
}

fun savePreviewMode(prefs: SharedPreferences, packageName: String, mode: PreviewMode) {
    prefs.edit().putString(PREVIEW_PREF_PREFIX + packageName, mode.name).apply()
}

/**
 * Читает только те карточки, которые системный TV Provider разрешает видеть обычному
 * приложению. Без ACCESS_ALL_EPG_DATA (доступен только системным приложениям)
 * провайдер сам ограничивает выдачу собственными и searchable-записями.
 */
/**
 * Reads the channel directory and keeps only channels owned by the selected app.
 * READ_TV_LISTINGS is required because the TV Provider protects the channel catalog.
 */
suspend fun loadAppPreviewChannels(
    context: Context,
    packageName: String
): List<AppPreviewChannel> = withContext(Dispatchers.IO) {
    if (Build.VERSION.SDK_INT < 26 || !hasTvListingsPermission(context)) return@withContext emptyList()
    val uri = Uri.parse("content://android.media.tv/channel")
    val projection = arrayOf("_id", "package_name", "display_name", "browsable")
    val cursor = try {
        context.contentResolver.query(uri, projection, null, null, null)
    } catch (_: SecurityException) {
        null
    } catch (_: Exception) {
        null
    } ?: return@withContext emptyList()

    val channels = ArrayList<AppPreviewChannel>()
    cursor.use { c ->
        val idIndex = c.getColumnIndex("_id")
        val ownerIndex = c.getColumnIndex("package_name")
        val nameIndex = c.getColumnIndex("display_name")
        val browsableIndex = c.getColumnIndex("browsable")
        if (idIndex < 0 || ownerIndex < 0 || nameIndex < 0) return@withContext emptyList()
        while (c.moveToNext() && channels.size < 64) {
            if (c.getString(ownerIndex) != packageName) continue
            val name = c.getString(nameIndex)?.trim().orEmpty()
            if (name.isBlank()) continue
            channels.add(
                AppPreviewChannel(
                    id = c.getLong(idIndex),
                    packageName = packageName,
                    displayName = name,
                    browsable = browsableIndex >= 0 && c.getInt(browsableIndex) != 0
                )
            )
        }
    }
    channels
}


/** Per-app hidden-channel preferences. Channel IDs are stable TV Provider row IDs. */
fun loadHiddenPreviewChannelIds(prefs: SharedPreferences, packageName: String): Set<Long> =
    prefs.getString("shadowdeck_hidden_channels_$packageName", "")
        .orEmpty().split(",").mapNotNull { it.toLongOrNull() }.toSet()

fun saveHiddenPreviewChannelIds(prefs: SharedPreferences, packageName: String, ids: Set<Long>) {
    prefs.edit().putString("shadowdeck_hidden_channels_$packageName", ids.sorted().joinToString(",")).apply()
}

/** Per-app channel ordering; unknown/new channels are appended in provider order. */
fun loadPreviewChannelOrder(prefs: SharedPreferences, packageName: String): List<Long> =
    prefs.getString("shadowdeck_channel_order_$packageName", "")
        .orEmpty().split(",").mapNotNull { it.toLongOrNull() }

fun savePreviewChannelOrder(prefs: SharedPreferences, packageName: String, ids: List<Long>) {
    prefs.edit().putString("shadowdeck_channel_order_$packageName", ids.distinct().joinToString(",")).apply()
}

fun orderPreviewChannels(channels: List<AppPreviewChannel>, order: List<Long>): List<AppPreviewChannel> {
    if (order.isEmpty()) return channels
    val rank = order.withIndex().associate { it.value to it.index }
    return channels.sortedWith(
        compareBy<AppPreviewChannel> { rank[it.id] ?: Int.MAX_VALUE }
            .thenBy { channels.indexOf(it) }
    )
}

/**
 * Loads programs through the channel-scoped URI. This is the important distinction:
 * programs from sibling channels can never leak into this channel's shelf.
 * Provider order is preserved because channel publishers define their own ordering.
 */
suspend fun loadAppPreviewsForChannel(
    context: Context,
    channel: AppPreviewChannel
): List<AppPreviewItem> = withContext(Dispatchers.IO) {
    if (Build.VERSION.SDK_INT < 26 || !hasTvListingsPermission(context)) return@withContext emptyList()

    val projection = arrayOf(
        "title",
        "short_description",
        "poster_art_uri",
        "intent_uri",
        "last_engagement_time_utc_millis",
        "last_playback_position_millis",
        "duration_millis",
        "release_date",
        "interaction_count",
        "weight"
    )
    val channelProgramsUri = try {
        android.media.tv.TvContract.buildPreviewProgramsUriForChannel(channel.id)
    } catch (_: Exception) {
        Uri.parse("content://android.media.tv/preview_program?channel=${channel.id}")
    }
    val cursor = try {
        context.contentResolver.query(channelProgramsUri, projection, null, null, null)
            ?: context.contentResolver.query(channelProgramsUri, null, null, null, null)
    } catch (_: SecurityException) {
        null
    } catch (_: Exception) {
        null
    } ?: return@withContext emptyList()

    val items = ArrayList<AppPreviewItem>(24)
    cursor.use { c ->
        val titleIndex = c.getColumnIndex("title")
        val descriptionIndex = c.getColumnIndex("short_description").takeIf { it >= 0 }
            ?: c.getColumnIndex("description")
        val posterIndex = c.getColumnIndex("poster_art_uri")
        val intentIndex = c.getColumnIndex("intent_uri")
        val engagementIndex = c.getColumnIndex("last_engagement_time_utc_millis")
        val positionIndex = c.getColumnIndex("last_playback_position_millis")
        val durationIndex = c.getColumnIndex("duration_millis")
        val releaseDateIndex = c.getColumnIndex("release_date")
        val interactionIndex = c.getColumnIndex("interaction_count")
        val weightIndex = c.getColumnIndex("weight")
        if (titleIndex < 0) return@withContext emptyList()
        while (c.moveToNext() && items.size < 80) {
            val title = c.getString(titleIndex)?.trim().orEmpty()
            if (title.isBlank()) continue
            items.add(
                AppPreviewItem(
                    packageName = channel.packageName,
                    title = title,
                    description = if (descriptionIndex >= 0) c.getString(descriptionIndex) else null,
                    posterUri = if (posterIndex >= 0) c.getString(posterIndex) else null,
                    intentUri = if (intentIndex >= 0) c.getString(intentIndex) else null,
                    section = channel.displayName,
                    lastEngagement = if (engagementIndex >= 0) c.getLong(engagementIndex) else 0L,
                    playbackPosition = if (positionIndex >= 0) c.getLong(positionIndex) else 0L,
                    duration = if (durationIndex >= 0) c.getLong(durationIndex) else 0L,
                    releaseDate = if (releaseDateIndex >= 0) c.getString(releaseDateIndex).orEmpty() else "",
                    interactionCount = if (interactionIndex >= 0) c.getLong(interactionIndex) else 0L,
                    weight = if (weightIndex >= 0) c.getInt(weightIndex) else 0
                )
            )
        }
    }
    items
}


/**
 * Compatibility bridge for the older launcher screen. It deliberately selects one
 * real channel rather than merging unrelated channel programs into a synthetic feed.
 */
suspend fun loadAppPreviews(
    context: Context,
    packageName: String,
    mode: PreviewMode
): List<AppPreviewItem> {
    if (mode == PreviewMode.OFF) return emptyList()
    val channel = loadAppPreviewChannels(context, packageName).firstOrNull() ?: return emptyList()
    return loadAppPreviewsForChannel(context, channel)
}

fun launchPreviewItem(context: Context, item: AppPreviewItem) {
    // intent_uri is supplied by another application through TV Provider. Treat it as
    // untrusted input: it must never be able to launch an activity in a different package.
    val target = try {
        item.intentUri?.takeIf { it.isNotBlank() }?.let { raw ->
            Intent.parseUri(raw, Intent.URI_INTENT_SCHEME).let { parsed ->
                val explicitPackage = parsed.component?.packageName ?: parsed.`package`;
                if (explicitPackage != null && explicitPackage != item.packageName) {
                    null
                } else {
                    parsed.apply {
                        selector = null
                        setPackage(item.packageName)
                        // Do not preserve URI-supplied grant or task flags.
                        setFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                }
            }
        }
    } catch (_: Exception) {
        null
    }

    val verifiedTarget = target?.takeIf { candidate ->
        runCatching {
            candidate.resolveActivity(context.packageManager)?.activityInfo?.packageName == item.packageName
        }.getOrDefault(false)
    }

    try {
        if (verifiedTarget != null) {
            context.startActivity(verifiedTarget)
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
 * Optional high-resolution poster lookup. It never blocks the UI and is deliberately
 * throttled because this is decoration, not a prerequisite for launcher navigation.
 */
private val CINEMETA_LOOKUP_LIMIT = Semaphore(3)
private const val CINEMETA_NEGATIVE_CACHE_MS = 6 * 60 * 60 * 1000L

suspend fun resolveCinemetaPosters(
    items: List<AppPreviewItem>,
    prefs: SharedPreferences
): Map<String, String> = coroutineScope {
    items.distinctBy { it.title }.take(8).map { item ->
        async(Dispatchers.IO) {
            CINEMETA_LOOKUP_LIMIT.withPermit {
                item.title to resolveCinemetaPoster(item.title, prefs)
            }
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
    val checkedKey = "${cacheKey}_checked_at"
    val now = System.currentTimeMillis()
    val checkedAt = prefs.getLong(checkedKey, 0L)
    if (checkedAt > 0L && now - checkedAt < CINEMETA_NEGATIVE_CACHE_MS) return null

    fun normalize(value: String): String = value.lowercase(Locale.ROOT)
        .replace(Regex("\\s*\\(\\d{4}\\)\\s*$"), "")
        .replace(Regex("[^\\p{L}\\p{N}]"), "")

    var completedLookup = false
    for (type in listOf("movie", "series")) {
        var connection: HttpURLConnection? = null
        try {
            val query = URLEncoder.encode(title, "UTF-8").replace("+", "%20")
            connection = (URL("https://v3-cinemeta.strem.io/catalog/$type/top/search=$query.json").openConnection() as HttpURLConnection).apply {
                connectTimeout = 2500
                readTimeout = 2500
                requestMethod = "GET"
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "SlimBoxPulse/2.8")
            }
            if (connection.responseCode !in 200..299) continue
            completedLookup = true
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
                prefs.edit()
                    .putString(cacheKey, bestPoster)
                    .putLong(checkedKey, now)
                    .apply()
                return bestPoster
            }
        } catch (_: Exception) {
            // A network error is not negative-cached; the next real refresh may retry.
        } finally {
            connection?.disconnect()
        }
    }
    if (completedLookup) prefs.edit().putLong(checkedKey, now).apply()
    return null
}
