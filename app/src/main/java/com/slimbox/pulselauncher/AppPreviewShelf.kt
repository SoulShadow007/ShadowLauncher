package com.slimbox.pulselauncher

import android.content.Context
import android.content.Intent
import android.media.tv.TvContract
import android.net.Uri
import android.database.Cursor
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Locale

enum class PreviewMode(val title: String, val badge: String) {
    POPULAR("Популярное", "🔥 Популярное"),
    WATCHING("Смотрю", "▶ Смотрю"),
    NEW("Новое", "✦ Новое"),
    RECOMMENDED("Рекомендации", "★ Рекомендации"),
    OFF("Выключен", "⊘ Выключен");

    fun next(): PreviewMode = entries[(ordinal + 1) % entries.size]
}

data class PreviewCardItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val imageUri: String,
    val intentUri: String?,
    val progress: Float? = null,
    val releaseDate: String = ""
)

fun loadPreviewMode(prefs: android.content.SharedPreferences, packageName: String): PreviewMode {
    val raw = prefs.getString("shadowdeck_preview_mode_$packageName", PreviewMode.POPULAR.name)
    return runCatching { PreviewMode.valueOf(raw ?: PreviewMode.POPULAR.name) }
        .getOrDefault(PreviewMode.POPULAR)
}

fun savePreviewMode(
    prefs: android.content.SharedPreferences,
    packageName: String,
    mode: PreviewMode
) {
    prefs.edit().putString("shadowdeck_preview_mode_$packageName", mode.name).apply()
}

fun openPreviewItem(context: Context, item: PreviewCardItem, fallbackPackage: String) {
    val launched = if (!item.intentUri.isNullOrBlank()) {
        runCatching {
            val intent = Intent.parseUri(item.intentUri, Intent.URI_INTENT_SCHEME).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.isSuccess
    } else false
    if (!launched) launchPackage(context, fallbackPackage)
}

private fun Cursor.stringOrEmpty(column: String): String {
    val index = getColumnIndex(column)
    return if (index >= 0) getString(index).orEmpty() else ""
}

private fun Cursor.longOrZero(column: String): Long {
    val index = getColumnIndex(column)
    return if (index >= 0) getLong(index) else 0L
}

/**
 * Read only the public Android TV preview / Watch Next rows.
 * TV providers may deny access on non-system launchers; every query is best-effort.
 */
suspend fun loadAppPreviews(
    context: Context,
    packageName: String,
    mode: PreviewMode
): List<PreviewCardItem> = withContext(Dispatchers.IO) {
    if (mode == PreviewMode.OFF) return@withContext emptyList()
    val resolver = context.contentResolver

    fun queryWatchNext(): List<PreviewCardItem> {
        val result = ArrayList<PreviewCardItem>()
        runCatching {
            resolver.query(
                TvContract.WatchNextPrograms.CONTENT_URI,
                arrayOf(
                    TvContract.WatchNextPrograms._ID,
                    TvContract.WatchNextPrograms.COLUMN_TITLE,
                    TvContract.WatchNextPrograms.COLUMN_SHORT_DESCRIPTION,
                    TvContract.WatchNextPrograms.COLUMN_POSTER_ART_URI,
                    TvContract.WatchNextPrograms.COLUMN_THUMBNAIL_URI,
                    TvContract.WatchNextPrograms.COLUMN_INTENT_URI,
                    TvContract.WatchNextPrograms.COLUMN_LAST_PLAYBACK_POSITION_MILLIS,
                    TvContract.WatchNextPrograms.COLUMN_DURATION_MILLIS,
                    TvContract.WatchNextPrograms.COLUMN_PACKAGE_NAME
                ),
                null,
                null,
                "${TvContract.WatchNextPrograms.COLUMN_LAST_ENGAGEMENT_TIME_UTC_MILLIS} DESC"
            )?.use { cursor ->
                while (cursor.moveToNext() && result.size < 12) {
                    if (cursor.stringOrEmpty(TvContract.WatchNextPrograms.COLUMN_PACKAGE_NAME) != packageName) continue
                    val title = cursor.stringOrEmpty(TvContract.WatchNextPrograms.COLUMN_TITLE).trim()
                    val image = cursor.stringOrEmpty(TvContract.WatchNextPrograms.COLUMN_POSTER_ART_URI)
                        .ifBlank { cursor.stringOrEmpty(TvContract.WatchNextPrograms.COLUMN_THUMBNAIL_URI) }
                    if (title.isBlank() && image.isBlank()) continue
                    val position = cursor.longOrZero(TvContract.WatchNextPrograms.COLUMN_LAST_PLAYBACK_POSITION_MILLIS)
                    val duration = cursor.longOrZero(TvContract.WatchNextPrograms.COLUMN_DURATION_MILLIS)
                    val progress = if (duration > 0L && position > 0L) {
                        (position.toFloat() / duration.toFloat()).coerceIn(0.02f, 1f)
                    } else null
                    result += PreviewCardItem(
                        id = "watch_${cursor.longOrZero(TvContract.WatchNextPrograms._ID)}",
                        title = title.ifBlank { "Продолжить просмотр" },
                        subtitle = cursor.stringOrEmpty(TvContract.WatchNextPrograms.COLUMN_SHORT_DESCRIPTION),
                        imageUri = image,
                        intentUri = cursor.stringOrEmpty(TvContract.WatchNextPrograms.COLUMN_INTENT_URI),
                        progress = progress
                    )
                }
            }
        }
        return result
    }

    fun queryChannels(): List<Pair<Long, String>> {
        val result = ArrayList<Pair<Long, String>>()
        runCatching {
            resolver.query(
                TvContract.Channels.CONTENT_URI,
                arrayOf(
                    TvContract.Channels._ID,
                    TvContract.Channels.COLUMN_DISPLAY_NAME,
                    TvContract.Channels.COLUMN_PACKAGE_NAME
                ),
                null,
                null,
                null
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    if (cursor.stringOrEmpty(TvContract.Channels.COLUMN_PACKAGE_NAME) == packageName) {
                        result += cursor.getLong(0) to cursor.stringOrEmpty(TvContract.Channels.COLUMN_DISPLAY_NAME)
                    }
                }
            }
        }
        return result
    }

    fun queryPrograms(channelIds: List<Long>): List<PreviewCardItem> {
        if (channelIds.isEmpty()) return emptyList()
        val result = ArrayList<PreviewCardItem>()
        val placeholders = channelIds.joinToString(",") { "?" }
        val args = channelIds.map { it.toString() }.toTypedArray()
        runCatching {
            channelIds.forEach { channelId ->
                resolver.query(
                    TvContract.buildPreviewProgramsUriForChannel(channelId),
                    arrayOf(
                        TvContract.PreviewPrograms._ID,
                        TvContract.PreviewPrograms.COLUMN_TITLE,
                        TvContract.PreviewPrograms.COLUMN_SHORT_DESCRIPTION,
                        TvContract.PreviewPrograms.COLUMN_POSTER_ART_URI,
                        TvContract.PreviewPrograms.COLUMN_THUMBNAIL_URI,
                        TvContract.PreviewPrograms.COLUMN_INTENT_URI,
                        TvContract.PreviewPrograms.COLUMN_RELEASE_DATE
                    ),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    while (cursor.moveToNext() && result.size < 18) {
                    val title = cursor.stringOrEmpty(TvContract.PreviewPrograms.COLUMN_TITLE).trim()
                    val image = cursor.stringOrEmpty(TvContract.PreviewPrograms.COLUMN_POSTER_ART_URI)
                        .ifBlank { cursor.stringOrEmpty(TvContract.PreviewPrograms.COLUMN_THUMBNAIL_URI) }
                    if (title.isBlank() && image.isBlank()) continue
                    result += PreviewCardItem(
                        id = "preview_${cursor.longOrZero(TvContract.PreviewPrograms._ID)}",
                        title = title,
                        subtitle = cursor.stringOrEmpty(TvContract.PreviewPrograms.COLUMN_SHORT_DESCRIPTION),
                        imageUri = image,
                        intentUri = cursor.stringOrEmpty(TvContract.PreviewPrograms.COLUMN_INTENT_URI),
                        releaseDate = cursor.stringOrEmpty(TvContract.PreviewPrograms.COLUMN_RELEASE_DATE)
                    )
                    }
                }
            }
        }
        return result
    }

    try {
        if (mode == PreviewMode.WATCHING) {
            val watchNext = queryWatchNext()
            if (watchNext.isNotEmpty()) return@withContext watchNext
        }

        val channels = queryChannels()
        val keywords = when (mode) {
            PreviewMode.POPULAR -> listOf("популяр", "тренд", "топ", "хит", "popular", "trend", "top")
            PreviewMode.NEW -> listOf("нов", "свеж", "премьер", "new", "recent", "latest", "release")
            PreviewMode.RECOMMENDED -> listOf("рекоменд", "для вас", "подбор", "recommend", "for you", "featured")
            PreviewMode.WATCHING -> listOf("смотр", "продолж", "истор", "watch", "continue", "history")
            PreviewMode.OFF -> emptyList()
        }
        val matched = channels.filter { (_, name) ->
            val normalized = name.lowercase(Locale.ROOT)
            keywords.any(normalized::contains)
        }.map { it.first }
        val targetIds = when {
            matched.isNotEmpty() -> matched
            mode == PreviewMode.POPULAR -> channels.take(2).map { it.first }
            else -> emptyList()
        }
        val programs = queryPrograms(targetIds)
        if (mode == PreviewMode.NEW) programs.sortedByDescending { it.releaseDate } else programs
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        emptyList()
    }
}

@Composable
fun AppPreviewShelf(
    app: InstalledApp?,
    mode: PreviewMode,
    skin: Skin,
    focusEffects: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var items by remember { mutableStateOf<List<PreviewCardItem>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }

    LaunchedEffect(app?.packageName, mode) {
        items = emptyList()
        if (app == null || mode == PreviewMode.OFF) {
            loading = false
            return@LaunchedEffect
        }
        loading = true
        delay(180L)
        items = loadAppPreviews(context, app.packageName, mode)
        loading = false
    }

    val currentApp = app
    if (currentApp != null && mode != PreviewMode.OFF && (items.isNotEmpty() || loading)) {
        AnimatedContent(
            targetState = currentApp.packageName to mode,
            transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
            label = "appPreviewShelf",
            modifier = modifier.fillMaxWidth().padding(horizontal = 24.dp)
        ) { (_, currentMode) ->
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    Text(
                        text = currentApp.label,
                        color = skin.text,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Box(
                        Modifier.clip(CircleShape)
                            .background(skin.accent.copy(alpha = .14f))
                            .border(1.dp, skin.accent.copy(alpha = .42f), CircleShape)
                            .padding(horizontal = 9.dp, vertical = 3.dp)
                    ) {
                        Text(currentMode.badge, color = skin.accent, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.weight(1f))
                    if (loading) Text("Загрузка…", color = skin.faint, fontSize = 10.sp)
                }
                if (items.isNotEmpty()) {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth().height(150.dp).focusGroup(),
                        contentPadding = PaddingValues(horizontal = 5.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        items(items, key = { it.id }) { card ->
                            PreviewPosterCard(
                                item = card,
                                accent = currentApp.dominantColor,
                                focusEffects = focusEffects,
                                onClick = { openPreviewItem(context, card, currentApp.packageName) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewPosterCard(
    item: PreviewCardItem,
    accent: Color,
    focusEffects: Boolean,
    onClick: () -> Unit
) {
    var focused by remember(item.id) { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (focused && focusEffects) 1.055f else 1f,
        animationSpec = spring(dampingRatio = .76f, stiffness = 360f),
        label = "previewPosterScale"
    )
    val shape = RoundedCornerShape(13.dp)
    Box(
        modifier = Modifier.width(224.dp).height(126.dp)
            .zIndex(if (focused) 2f else 0f)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .shadow(if (focused && focusEffects) 18.dp else 3.dp, shape,
                ambientColor = accent.copy(alpha = if (focused) .55f else .10f),
                spotColor = accent.copy(alpha = if (focused) .48f else .08f))
            .clip(shape)
            .background(Color(0xFF171D27))
            .border(if (focused) 2.dp else 1.dp, if (focused) accent else Color.White.copy(alpha = .13f), shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
    ) {
        if (item.imageUri.isNotBlank()) {
            AsyncImage(
                model = item.imageUri,
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xE6090C12)))))
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 11.dp, vertical = 9.dp)) {
            Text(item.title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (item.subtitle.isNotBlank()) {
                Text(item.subtitle, color = Color.White.copy(alpha = .72f), fontSize = 10.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            item.progress?.let { progress ->
                Spacer(Modifier.height(5.dp))
                Box(Modifier.fillMaxWidth().height(3.dp).clip(CircleShape).background(Color.White.copy(alpha = .25f))) {
                    Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).height(3.dp).background(accent, CircleShape))
                }
            }
        }
    }
}
