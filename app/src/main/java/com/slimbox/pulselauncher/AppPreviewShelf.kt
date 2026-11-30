package com.slimbox.pulselauncher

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
import kotlinx.coroutines.delay

@Composable
fun AppPreviewShelf(
    app: InstalledApp?,
    mode: PreviewMode,
    permissionGranted: Boolean,
    skin: Skin,
    focusEffects: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var cards by remember { mutableStateOf<List<AppPreviewItem>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }

    LaunchedEffect(app?.packageName, mode, permissionGranted) {
        cards = emptyList()
        if (app == null || mode == PreviewMode.OFF || !permissionGranted) {
            loading = false
            return@LaunchedEffect
        }
        loading = true
        delay(180L)
        cards = loadAppPreviews(context, app.packageName, mode)
        loading = false
    }

    val selectedApp = app
    if (selectedApp != null && mode != PreviewMode.OFF && (cards.isNotEmpty() || loading)) {
        AnimatedContent(
            targetState = selectedApp.packageName to mode,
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
                        text = selectedApp.label,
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
                        Text(currentMode.label, color = skin.accent, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.weight(1f))
                    if (loading) Text("Загрузка…", color = skin.faint, fontSize = 10.sp)
                }
                if (cards.isNotEmpty()) {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth().height(150.dp).focusGroup(),
                        contentPadding = PaddingValues(horizontal = 5.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        items(cards, key = { "${it.packageName}:${it.title}:${it.posterUri.orEmpty()}" }) { card ->
                            PreviewPosterCard(
                                item = card,
                                accent = selectedApp.dominantColor,
                                focusEffects = focusEffects,
                                onClick = { launchPreviewItem(context, card) }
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
    item: AppPreviewItem,
    accent: Color,
    focusEffects: Boolean,
    onClick: () -> Unit
) {
    var focused by remember(item.title, item.posterUri) { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (focused && focusEffects) 1.055f else 1f,
        animationSpec = spring(dampingRatio = .76f, stiffness = 360f),
        label = "previewPosterScale"
    )
    val shape = RoundedCornerShape(13.dp)
    val progress = if (item.duration > 0L && item.playbackPosition > 0L) {
        (item.playbackPosition.toFloat() / item.duration.toFloat()).coerceIn(0.02f, 1f)
    } else null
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
        item.posterUri?.takeIf { it.isNotBlank() }?.let { poster ->
            AsyncImage(
                model = poster,
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xE6090C12)))))
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 11.dp, vertical = 9.dp)) {
            Text(item.title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            item.description?.takeIf { it.isNotBlank() }?.let { description ->
                Text(description, color = Color.White.copy(alpha = .72f), fontSize = 10.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            progress?.let { value ->
                Spacer(Modifier.height(5.dp))
                Box(Modifier.fillMaxWidth().height(3.dp).clip(CircleShape).background(Color.White.copy(alpha = .25f))) {
                    Box(Modifier.fillMaxWidth(value).height(3.dp).background(accent, CircleShape))
                }
            }
        }
    }
}
