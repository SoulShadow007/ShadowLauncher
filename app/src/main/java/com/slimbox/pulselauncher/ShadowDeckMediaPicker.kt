package com.slimbox.pulselauncher

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.os.Build
import android.provider.MediaStore
import android.util.Size
import android.os.CancellationSignal
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.withContext

enum class ShadowDeckMediaKind { IMAGE, VIDEO }

private data class ShadowDeckMediaEntry(
    val uri: Uri,
    val name: String,
    val durationMs: Long = 0L,
    val dateAddedSeconds: Long = 0L
)

private const val MAX_MEDIA_PICKER_ITEMS = 300

@Composable
fun ShadowDeckMediaPicker(
    initialKind: ShadowDeckMediaKind,
    accent: Color,
    onSelect: (Uri, ShadowDeckMediaKind) -> Unit,
    onDismiss: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var kind by remember { mutableStateOf(initialKind) }
    var entries by remember(kind) { mutableStateOf<List<ShadowDeckMediaEntry>>(emptyList()) }
    var loading by remember(kind) { mutableStateOf(true) }
    var hasPermission by remember(kind) { mutableStateOf(false) }
    var focusedTab by remember { mutableStateOf(false) }
    var previewEntry by remember { mutableStateOf<ShadowDeckMediaEntry?>(null) }
    var previewFrame by remember { mutableStateOf<Bitmap?>(null) }

    val permission = remember(kind) {
        when {
            Build.VERSION.SDK_INT >= 33 && kind == ShadowDeckMediaKind.IMAGE -> Manifest.permission.READ_MEDIA_IMAGES
            Build.VERSION.SDK_INT >= 33 -> Manifest.permission.READ_MEDIA_VIDEO
            else -> Manifest.permission.READ_EXTERNAL_STORAGE
        }
    }
    val requestedPermissions = remember(kind) {
        if (Build.VERSION.SDK_INT >= 34) arrayOf(permission, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
        else arrayOf(permission)
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        hasPermission = grants[permission] == true ||
            ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED ||
            (Build.VERSION.SDK_INT >= 34 && ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) == PackageManager.PERMISSION_GRANTED)
    }

    LaunchedEffect(kind) {
        hasPermission = ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED ||
            (Build.VERSION.SDK_INT >= 34 && ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) == PackageManager.PERMISSION_GRANTED)
        if (!hasPermission) permissionLauncher.launch(requestedPermissions)
    }
    LaunchedEffect(kind, hasPermission) {
        if (hasPermission) {
            loading = true
            entries = withContext(Dispatchers.IO) { queryShadowDeckMedia(context, kind) }
            loading = false
        } else {
            entries = emptyList()
            loading = false
        }
    }

    LaunchedEffect(entries, kind) {
        if (previewEntry == null || entries.none { it.uri == previewEntry?.uri }) previewEntry = entries.firstOrNull()
    }
    LaunchedEffect(previewEntry, kind) {
        val entry = previewEntry
        previewFrame = if (kind == ShadowDeckMediaKind.VIDEO && entry != null) {
            withContext(Dispatchers.IO) { extractVideoFrame(context, entry.uri) }
        } else null
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            Modifier.width(900.dp).height(590.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0xFF10141B))
                .padding(18.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("МЕДИА-БИБЛИОТЕКА", color = accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.7.sp)
                    Text("Выберите файл для заставки", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                }
                MediaPickerTab("ФОТО", kind == ShadowDeckMediaKind.IMAGE, accent) { kind = ShadowDeckMediaKind.IMAGE }
                Spacer(Modifier.width(8.dp))
                MediaPickerTab("ВИДЕО", kind == ShadowDeckMediaKind.VIDEO, accent) { kind = ShadowDeckMediaKind.VIDEO }
                Spacer(Modifier.width(10.dp))
                Text("×", color = Color(0xFFB8C0CB), fontSize = 25.sp, modifier = Modifier.clickable(onClick = onDismiss).focusable().padding(horizontal = 8.dp))
            }
            Spacer(Modifier.height(16.dp))
            when {
                loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Сканируем медиатеку…", color = Color(0xFFB8C0CB), fontSize = 14.sp)
                }
                !hasPermission -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Нет доступа к медиатеке", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        Text("Разрешите ShadowDeck читать фото или видео в системном запросе", color = Color(0xFF9CA3AD), fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
                        Text("ЗАПРОСИТЬ ДОСТУП", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 18.dp).clickable { permissionLauncher.launch(requestedPermissions) }.focusable().padding(10.dp))
                    }
                }
                entries.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Файлы этого типа не найдены на устройстве", color = Color(0xFF9CA3AD), fontSize = 14.sp)
                }
                else -> Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(4),
                        modifier = Modifier.weight(1.7f).fillMaxHeight(),
                        contentPadding = PaddingValues(bottom = 8.dp, end = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(9.dp),
                        verticalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        items(entries, key = { it.uri.toString() }) { entry ->
                            var focused by remember(entry.uri) { mutableStateOf(false) }
                            Column(
                                Modifier.fillMaxWidth().onFocusChanged {
                                    focused = it.isFocused
                                    if (it.isFocused) previewEntry = entry
                                }
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color.White.copy(alpha = if (focused) .055f else .025f))
                                    .then(if (focused || previewEntry?.uri == entry.uri) Modifier.border(1.5.dp, accent.copy(alpha = .85f), RoundedCornerShape(12.dp)) else Modifier)
                                    .clickable { previewEntry = entry; onSelect(entry.uri, kind) }
                                    .focusable()
                                    .padding(7.dp)
                            ) {
                                Box(Modifier.fillMaxWidth().height(92.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF202630))) {
                                    if (kind == ShadowDeckMediaKind.VIDEO) {
                                        VideoThumbnailCard(context, entry.uri, entry.name)
                                    } else {
                                        AsyncImage(model = entry.uri, contentDescription = entry.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                    }
                                    if (kind == ShadowDeckMediaKind.VIDEO) {
                                        Text("▶", color = Color.White, fontSize = 14.sp, modifier = Modifier.align(Alignment.Center).background(Color.Black.copy(alpha = .50f), RoundedCornerShape(20.dp)).padding(horizontal = 8.dp, vertical = 3.dp))
                                        Text(formatMediaDuration(entry.durationMs), color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.BottomEnd).padding(5.dp).background(Color.Black.copy(alpha = .72f), RoundedCornerShape(4.dp)).padding(horizontal = 5.dp, vertical = 2.dp))
                                    }
                                }
                                Text(entry.name, color = Color.White, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp, start = 2.dp, end = 2.dp))
                            }
                        }
                    }
                    Column(
                        Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF171D26)).padding(12.dp)
                    ) {
                        Text(if (kind == ShadowDeckMediaKind.VIDEO) "ПРЕДПРОСМОТР ВИДЕО" else "ПРЕДПРОСМОТР ФОТО",
                            color = accent, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                        Spacer(Modifier.height(10.dp))
                        Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(10.dp)).background(Color(0xFF0D1117)),
                            contentAlignment = Alignment.Center) {
                            val selected = previewEntry
                            if (selected == null) Text("Выберите файл", color = Color(0xFF9CA3AD), fontSize = 12.sp)
                            else if (kind == ShadowDeckMediaKind.VIDEO) {
                                if (previewFrame != null) Image(bitmap = previewFrame!!.asImageBitmap(), contentDescription = selected.name,
                                    contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(4.dp))
                                else Text("Кадр загружается…", color = Color(0xFF9CA3AD), fontSize = 11.sp)
                                Text("▶", color = Color.White, fontSize = 18.sp,
                                    modifier = Modifier.align(Alignment.Center).background(Color.Black.copy(alpha = .55f), RoundedCornerShape(30.dp)).padding(horizontal = 12.dp, vertical = 7.dp))
                            } else AsyncImage(model = selected.uri, contentDescription = selected.name,
                                contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(4.dp))
                        }
                        Text(previewEntry?.name ?: "Файл не выбран", color = Color.White, fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 10.dp))
                        if (kind == ShadowDeckMediaKind.VIDEO && previewEntry != null) Text(formatMediaDuration(previewEntry!!.durationMs),
                            color = Color(0xFF9CA3AD), fontSize = 10.sp, modifier = Modifier.padding(top = 4.dp))
                        Text("OK — выбрать файл", color = accent, fontSize = 10.sp, modifier = Modifier.padding(top = 12.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun MediaPickerTab(label: String, selected: Boolean, accent: Color, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Box(
        Modifier.onFocusChanged { focused = it.isFocused }
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected || focused) accent.copy(alpha = .22f) else Color.White.copy(alpha = .05f))
            .clickable(onClick = onClick).focusable().padding(horizontal = 15.dp, vertical = 10.dp)
    ) {
        Text(label, color = if (selected || focused) Color.White else Color(0xFF9CA3AD), fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}

private fun queryShadowDeckMedia(context: Context, kind: ShadowDeckMediaKind): List<ShadowDeckMediaEntry> {
    val volumes = if (Build.VERSION.SDK_INT >= 29) {
        runCatching { MediaStore.getExternalVolumeNames(context).toList().ifEmpty { listOf(MediaStore.VOLUME_EXTERNAL) } }
            .getOrDefault(listOf(MediaStore.VOLUME_EXTERNAL))
    } else listOf(MediaStore.VOLUME_EXTERNAL)

    val result = LinkedHashMap<String, ShadowDeckMediaEntry>()
    for (volume in volumes) {
        val collection = if (Build.VERSION.SDK_INT >= 29) {
            if (kind == ShadowDeckMediaKind.IMAGE) MediaStore.Images.Media.getContentUri(volume)
            else MediaStore.Video.Media.getContentUri(volume)
        } else if (kind == ShadowDeckMediaKind.IMAGE) {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        } else MediaStore.Video.Media.EXTERNAL_CONTENT_URI

        val projection = if (kind == ShadowDeckMediaKind.VIDEO) {
            arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.Video.VideoColumns.DURATION, MediaStore.MediaColumns.DATE_ADDED)
        } else {
            arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.DATE_ADDED)
        }
        try {
            context.contentResolver.query(
                collection,
                projection,
                null,
                null,
                "${MediaStore.MediaColumns.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val nameColumn = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                val durationColumn = if (kind == ShadowDeckMediaKind.VIDEO) cursor.getColumnIndex(MediaStore.Video.VideoColumns.DURATION) else -1
                val dateAddedColumn = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_ADDED)
                var volumeItems = 0
                // Read a bounded recent window per volume. The final merge below keeps
                // the newest 300 entries across internal and removable storage.
                while (cursor.moveToNext() && volumeItems < MAX_MEDIA_PICKER_ITEMS) {
                    val id = cursor.getLong(idColumn)
                    val name = if (nameColumn >= 0) cursor.getString(nameColumn) else null
                    val duration = if (durationColumn >= 0) cursor.getLong(durationColumn) else 0L
                    val dateAdded = if (dateAddedColumn >= 0) cursor.getLong(dateAddedColumn) else 0L
                    val uri = ContentUris.withAppendedId(collection, id)
                    result[uri.toString()] = ShadowDeckMediaEntry(
                        uri,
                        name?.takeIf { it.isNotBlank() } ?: if (kind == ShadowDeckMediaKind.IMAGE) "Изображение" else "Видео",
                        duration,
                        dateAdded
                    )
                    volumeItems++
                }
            }
        } catch (_: SecurityException) {
            // Частичный доступ Android 14: оставляем элементы, к которым система дала доступ.
        } catch (_: Exception) {
            // Один недоступный том не должен скрывать медиатеку остальных томов.
        }
    }
    return result.values
        .sortedByDescending { it.dateAddedSeconds }
        .take(MAX_MEDIA_PICKER_ITEMS)
}

@Composable
private fun VideoThumbnailCard(context: Context, uri: Uri, name: String) {
    val frame by produceState<Bitmap?>(initialValue = null, key1 = uri) {
        value = withContext(Dispatchers.IO) {
            withTimeoutOrNull(8_000L) { extractVideoFrame(context, uri) }
        }
    }
    if (frame != null) {
        Image(bitmap = frame!!.asImageBitmap(), contentDescription = name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
    } else {
        Box(Modifier.fillMaxSize().background(Color(0xFF252D38)), contentAlignment = Alignment.Center) {
            Text("ВИДЕО", color = Color(0xFF9CA3AD), fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        }
    }
}

private fun extractVideoFrame(context: Context, uri: Uri): Bitmap? {
    // Prefer MediaProvider's cached thumbnail; avoid decoding full-resolution frames
    // for every visible item in the picker grid.
    if (Build.VERSION.SDK_INT >= 29) {
        try {
            return context.contentResolver.loadThumbnail(uri, Size(480, 270), CancellationSignal())
        } catch (_: Exception) { }
    }
    val retriever = MediaMetadataRetriever()
    return try {
        retriever.setDataSource(context, uri)
        if (Build.VERSION.SDK_INT >= 27) retriever.getScaledFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 480, 270)
        else retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
    } catch (_: Exception) { null } finally { runCatching { retriever.release() } }
}
private fun formatMediaDuration(durationMs: Long): String {
    val seconds = (durationMs / 1000L).coerceAtLeast(0L)
    return "%d:%02d".format(seconds / 60L, seconds % 60L)
}
