package com.slimbox.pulselauncher

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay

enum class DeckTileFinish(val label: String) {
    THEME("Стиль темы"), GLASS("Стекло"), EDGE("Контур"), NEON("Неон")
}

@Composable
fun ShadowDeckQuickPanel(
    skin: Skin,
    onOpenHome: () -> Unit,
    onOpenApps: () -> Unit,
    onOpenSettings: () -> Unit,
    onRefreshApps: () -> Unit,
    onOpenTileEditor: () -> Unit,
    onOpenAndroidSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    val first = remember { FocusRequester() }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            Modifier.fillMaxWidth().padding(horizontal = 90.dp),
            contentAlignment = Alignment.Center
        ) {
            LaunchedEffect(Unit) { delay(140L); runCatching { first.requestFocus() } }
            Column(
                Modifier.width(520.dp).clip(RoundedCornerShape(24.dp))
                    .background(Color(0xF21A1E27))
                    .border(1.dp, skin.accent.copy(alpha = .7f), RoundedCornerShape(24.dp))
                    .padding(22.dp)
                    .onPreviewKeyEvent { event ->
                        if ((event.key == Key.Back || event.key == Key.Escape) && event.type == KeyEventType.KeyDown) {
                            onDismiss(); true
                        } else false
                    },
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                Text("SHADOWDECK · БЫСТРАЯ ПАНЕЛЬ", color = skin.accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                Text("Управление лаунчером", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    QuickPanelAction("Главная", "⌂", skin, onOpenHome, Modifier.weight(1f).focusRequester(first))
                    QuickPanelAction("Приложения", "▦", skin, onOpenApps, Modifier.weight(1f))
                    QuickPanelAction("Настройки", "⚙", skin, onOpenSettings, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    QuickPanelAction("Редактор плиток", "▧", skin, onOpenTileEditor, Modifier.weight(1f))
                    QuickPanelAction("Обновить приложения", "↻", skin, onRefreshApps, Modifier.weight(1f))
                }
                QuickPanelAction("Настройки Android", "⚙", skin, onOpenAndroidSettings, Modifier.fillMaxWidth())
                Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = .12f)))
                Text("ПУЛЬТ", color = skin.accent, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                Text("MENU — открыть панель   ·   OK — выбрать", color = Color.White.copy(alpha = .78f), fontSize = 11.sp)
                Text("Удержание OK на приложении — контекстное меню   ·   BACK — закрыть", color = Color.White.copy(alpha = .58f), fontSize = 10.sp)
            }
        }
    }
}

@Composable
private fun QuickPanelAction(
    title: String,
    symbol: String,
    skin: Skin,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier.height(44.dp).onFocusChanged { focused = it.isFocused }
            .clip(RoundedCornerShape(12.dp))
            .background(if (focused) skin.accent.copy(alpha = .22f) else Color.White.copy(alpha = .045f))
            .border(if (focused) 2.dp else 1.dp, if (focused) skin.accent else Color.White.copy(alpha = .12f), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick).focusable()
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(symbol, color = skin.accent, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text(title, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 9.dp))
    }
}

@Composable
fun ShadowDeckTileEditor(
    skin: Skin,
    corner: TileCorner,
    focusScale: FocusScale,
    animationSpeed: AnimSpeed,
    finish: DeckTileFinish,
    onCorner: (TileCorner) -> Unit,
    onFocusScale: (FocusScale) -> Unit,
    onAnimationSpeed: (AnimSpeed) -> Unit,
    onFinish: (DeckTileFinish) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.width(610.dp).clip(RoundedCornerShape(22.dp))
                .background(Color(0xF21A1E27))
                .border(1.dp, skin.accent.copy(alpha = .7f), RoundedCornerShape(22.dp))
                .padding(22.dp)
                .onPreviewKeyEvent { event ->
                    if ((event.key == Key.Back || event.key == Key.Escape) && event.type == KeyEventType.KeyDown) {
                        onDismiss(); true
                    } else false
                }
        ) {
            Text("РЕДАКТОР ПЛИТОК", color = skin.accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
            Text("Настрой внешний вид и движение", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp, bottom = 17.dp))
            EditorChoiceRow("ФОРМА УГЛОВ", TileCorner.entries.map { it.label to (it == corner) }) { index -> onCorner(TileCorner.entries[index]) }
            EditorChoiceRow("ЭФФЕКТ ФОКУСА", FocusScale.entries.map { it.label to (it == focusScale) }) { index -> onFocusScale(FocusScale.entries[index]) }
            EditorChoiceRow("СКОРОСТЬ АНИМАЦИЙ", AnimSpeed.entries.map { it.label to (it == animationSpeed) }) { index -> onAnimationSpeed(AnimSpeed.entries[index]) }
            EditorChoiceRow("СТИЛЬ ПЛИТКИ", DeckTileFinish.entries.map { it.label to (it == finish) }) { index -> onFinish(DeckTileFinish.entries[index]) }
            Text("«Стиль темы» сохраняет индивидуальный дизайн каждой оболочки. Остальные варианты применяются одинаково ко всем темам.", color = Color.White.copy(alpha = .58f), fontSize = 10.sp, modifier = Modifier.padding(top = 12.dp))
            QuickPanelAction("Готово", "✓", skin, onDismiss, Modifier.fillMaxWidth().padding(top = 14.dp))
        }
    }
}

@Composable
private fun EditorChoiceRow(
    title: String,
    options: List<Pair<String, Boolean>>,
    onSelect: (Int) -> Unit
) {
    Column(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        Text(title, color = Color.White.copy(alpha = .62f), fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.padding(top = 6.dp)) {
            options.forEachIndexed { index, item ->
                var focused by remember(title, index) { mutableStateOf(false) }
                Box(
                    Modifier.weight(1f).height(36.dp).onFocusChanged { focused = it.isFocused }
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (item.second || focused) Color(0x333C9FE8) else Color.White.copy(alpha = .045f))
                        .border(if (focused) 2.dp else 1.dp, if (item.second || focused) Color(0xFF76BDF1) else Color.White.copy(alpha = .12f), RoundedCornerShape(9.dp))
                        .clickable { onSelect(index) }.focusable(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(item.first, color = Color.White, fontSize = 9.sp, fontWeight = if (item.second) FontWeight.Bold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
fun ShadowDeckSmartCardsRow(
    apps: List<InstalledApp>,
    recentPackages: List<String>,
    skin: Skin,
    onLaunch: (InstalledApp) -> Unit
) {
    val recent = remember(apps, recentPackages) {
        recentPackages.mapNotNull { pkg -> apps.firstOrNull { it.packageName == pkg } }.take(4)
    }
    if (recent.isEmpty()) return
    Column(Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 4.dp)) {
        Text("НЕДАВНО ЗАПУСКАЛИ", color = skin.dim, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp, modifier = Modifier.padding(bottom = 6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            recent.forEach { app ->
                var focused by remember(app.packageName) { mutableStateOf(false) }
                Row(
                    Modifier.weight(1f).height(48.dp).onFocusChanged { focused = it.isFocused }
                        .clip(RoundedCornerShape(11.dp))
                        .background(if (focused) skin.accent.copy(alpha = .18f) else skin.surface.copy(alpha = .72f))
                        .border(if (focused) 2.dp else 1.dp, if (focused) skin.accent else skin.line, RoundedCornerShape(11.dp))
                        .clickable { onLaunch(app) }.focusable().padding(horizontal = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(app.icon, contentDescription = app.label, modifier = Modifier.size(27.dp).clip(RoundedCornerShape(6.dp)))
                    Text(app.label, color = skin.text, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 7.dp))
                }
            }
            repeat((4 - recent.size).coerceAtLeast(0)) { Spacer(Modifier.weight(1f)) }
        }
    }
}
