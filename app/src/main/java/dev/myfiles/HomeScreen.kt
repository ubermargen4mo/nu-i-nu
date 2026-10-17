package dev.myfiles

import android.os.Environment
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.SdStorage
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.sin

/** Цветовая роль плитки: берётся из системной палитры (Material You). */
private enum class Role { PRIMARY, SECONDARY, TERTIARY, NEUTRAL }

private class Tile(
    val label: String,
    val icon: ImageVector,
    val role: Role,
    val subtitle: String? = null,
    val onClick: () -> Unit,
)

/** Главный экран в стиле Material 3 Expressive: волнистое кольцо памяти, плавающие карточки и пружинные формы. */
@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun HomeScreen(vm: ExplorerViewModel) {
    val cs = MaterialTheme.colorScheme
    var menu by remember { mutableStateOf(false) }
    var settings by remember { mutableStateOf(false) }

    LifecycleResumeEffect(Unit) {
        vm.loadStats()
        onPauseOrDispose { }
    }

    val local = buildList {
        vm.roots.forEachIndexed { i, r ->
            add(
                Tile(
                    if (i == 0) "Основная память" else r.name,
                    if (i == 0) Icons.Default.PhoneAndroid else Icons.Default.SdStorage,
                    Role.PRIMARY,
                    subtitle = if (i == 0 && vm.totalBytes > 0)
                        "${formatGbWhole((vm.totalBytes - vm.usedBytes).coerceAtLeast(0))} свободно" else null,
                ) { vm.navigate(r.file) }
            )
        }
        add(Tile("Система", Icons.Default.Memory, Role.SECONDARY) { vm.navigate(File("/")) })
        val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        add(Tile("Загрузки", Icons.Default.Download, Role.TERTIARY) { vm.openShortcut(downloads) })
        add(Tile("Программы", Icons.Default.Android, Role.PRIMARY) { vm.openApps() })
        add(Tile("Корзина", Icons.Default.Delete, Role.NEUTRAL) { vm.openTrash() })
        vm.bookmarks.forEach { path ->
            val f = File(path)
            add(Tile(f.name.ifEmpty { path }, Icons.Default.Star, Role.TERTIARY) { vm.openShortcut(f) })
        }
    }
    val library = listOf(
        Tile("Фото", Icons.Default.Image, Role.TERTIARY) { vm.openLibrary(LibKind.PHOTO) },
        Tile("Аудио", Icons.Default.MusicNote, Role.PRIMARY) { vm.openLibrary(LibKind.AUDIO) },
        Tile("Видео", Icons.Default.Movie, Role.SECONDARY) { vm.openLibrary(LibKind.VIDEO) },
        Tile("Документы", Icons.Default.Description, Role.PRIMARY) { vm.openLibrary(LibKind.DOCS) },
        Tile("Новые файлы", Icons.Default.History, Role.SECONDARY) { vm.openRecent() },
    )

    val tabPager = rememberPagerState(initialPage = vm.homeTab) { 2 }
    LaunchedEffect(tabPager) { snapshotFlow { tabPager.currentPage }.collect { vm.homeTab = it } }
    val scope = rememberCoroutineScope()

    BoxWithConstraints(Modifier.fillMaxSize().background(cs.background)) {
        val wide = maxWidth >= 600.dp
        val side = if (wide) 24.dp else 16.dp
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            // ---- заголовок ----
            Row(
                Modifier.fillMaxWidth().height(72.dp).padding(start = side + 4.dp, end = side - 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Файлы",
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Box {
                    FilledTonalIconButton(onClick = { menu = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "Ещё")
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text("Настройки") },
                            onClick = { menu = false; settings = true },
                        )
                        DropdownMenuItem(
                            text = { Text("Скрытые файлы") },
                            leadingIcon = { Checkbox(checked = vm.showHidden, onCheckedChange = null) },
                            onClick = { vm.toggleHidden() },
                        )
                    }
                }
            }

            // ---- карточка памяти (2 страницы) ----
            val pager = rememberPagerState { 2 }
            Box(Modifier.fillMaxWidth().padding(horizontal = side)) {
                Column(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(36.dp))
                        .background(cs.surfaceContainerHigh)
                        .padding(top = 20.dp, bottom = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    HorizontalPager(state = pager, modifier = Modifier.fillMaxWidth()) { page ->
                        if (page == 0) StoragePage(vm, wide) else RamPage(vm, wide)
                    }
                    Spacer(Modifier.height(10.dp))
                    PagerDots(pager.currentPage, 2)
                }
            }

            Spacer(Modifier.height(16.dp))
            PillTabs(
                listOf("Локально", "Библиотека"), tabPager.currentPage,
                Modifier.padding(horizontal = side),
            ) { i -> scope.launch { tabPager.animateScrollToPage(i) } }
            Spacer(Modifier.height(4.dp))

            HorizontalPager(state = tabPager, modifier = Modifier.weight(1f).fillMaxWidth()) { page ->
                TileGrid(if (page == 0) local else library, wide, side)
            }
        }
    }

    if (settings) SettingsDialog { settings = false }
}

// ======================= Карточка памяти =======================

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun StoragePage(vm: ExplorerViewModel, wide: Boolean) {
    val cs = MaterialTheme.colorScheme
    val ring = if (wide) 168.dp else 128.dp
    Row(
        Modifier.fillMaxWidth().padding(horizontal = if (wide) 28.dp else 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        WavyRing(
            vm.usedBytes, vm.totalBytes, ring,
            color = cs.primary, track = cs.primary.copy(alpha = 0.18f),
            label = "занято",
        )
        Spacer(Modifier.width(if (wide) 28.dp else 16.dp))
        Column(Modifier.weight(1f)) {
            Text("Основная память", style = MaterialTheme.typography.titleLarge, color = cs.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                if (vm.totalBytes > 0) "${formatGbWhole(vm.usedBytes)} из ${formatGbWhole(vm.totalBytes)}" else "",
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            val other = (vm.usedBytes - vm.photoBytes - vm.audioBytes - vm.videoBytes).coerceAtLeast(0)
            SegmentBar(
                listOf(
                    vm.photoBytes to cs.tertiary,
                    vm.audioBytes to cs.primary,
                    vm.videoBytes to cs.secondary,
                    other to cs.outline,
                ),
                vm.totalBytes,
            )
            Spacer(Modifier.height(10.dp))
            Legend("Фото", formatSize(vm.photoBytes), cs.tertiary)
            Legend("Аудио", formatSize(vm.audioBytes), cs.primary)
            Legend("Видео", formatSize(vm.videoBytes), cs.secondary)
            Spacer(Modifier.height(12.dp))
            FilledTonalButton(
                onClick = { vm.openClean() },
                shapes = ButtonDefaults.shapes(),
                contentPadding = PaddingValues(horizontal = 20.dp),
            ) { Text("Очистка") }
        }
    }
}

@Composable
private fun RamPage(vm: ExplorerViewModel, wide: Boolean) {
    val cs = MaterialTheme.colorScheme
    val ring = if (wide) 168.dp else 128.dp
    Row(
        Modifier.fillMaxWidth().padding(horizontal = if (wide) 28.dp else 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        WavyRing(
            vm.ramUsed, vm.ramTotal, ring,
            color = cs.tertiary, track = cs.tertiary.copy(alpha = 0.2f),
            label = "занято",
        )
        Spacer(Modifier.width(if (wide) 28.dp else 16.dp))
        Column(Modifier.weight(1f)) {
            Text("Оперативная память", style = MaterialTheme.typography.titleLarge, color = cs.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                "${formatSize(vm.ramUsed)} из ${formatSize(vm.ramTotal)}",
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            SegmentBar(listOf(vm.ramUsed to cs.tertiary), vm.ramTotal)
            Spacer(Modifier.height(10.dp))
            Legend("Занято", formatSize(vm.ramUsed), cs.tertiary)
            Legend("Свободно", formatSize((vm.ramTotal - vm.ramUsed).coerceAtLeast(0)), cs.outline)
            Legend("Корзина", formatSize(vm.trashBytes), cs.secondary)
        }
    }
}

@Composable
private fun Legend(label: String, value: String, dot: Color) {
    val cs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().height(24.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(dot))
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, color = cs.onSurface, modifier = Modifier.weight(1f), maxLines = 1)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant, maxLines = 1)
    }
}

/** Полоса из сегментов с зазорами и скруглёнными краями. */
@Composable
private fun SegmentBar(parts: List<Pair<Long, Color>>, total: Long) {
    val cs = MaterialTheme.colorScheme
    val shown = parts.filter { it.first > 0 }
    val sum = shown.sumOf { it.first }
    val rest = if (total > sum) total - sum else 0L
    Row(Modifier.fillMaxWidth().height(12.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        shown.forEach { (v, c) ->
            val w = animateFloatAsState(max(v.toFloat(), 1f), tween(700), label = "seg")
            Box(Modifier.weight(w.value).fillMaxSize().clip(RoundedCornerShape(6.dp)).background(c))
        }
        if (rest > 0 || shown.isEmpty()) {
            Box(
                Modifier.weight(max(rest.toFloat(), 1f)).fillMaxSize()
                    .clip(RoundedCornerShape(6.dp)).background(cs.surfaceContainerHighest)
            )
        }
    }
}

/** Кольцо прогресса с «живой» волной: волна медленно бежит по дуге. */
@Composable
private fun WavyRing(used: Long, total: Long, size: Dp, color: Color, track: Color, label: String) {
    val cs = MaterialTheme.colorScheme
    val target = if (total > 0) (used.toFloat() / total).coerceIn(0f, 1f) else 0f
    val fraction by animateFloatAsState(target, tween(1000), label = "ring")
    val phase by rememberInfiniteTransition(label = "wave").animateFloat(
        0f, (2 * PI).toFloat(),
        infiniteRepeatable(tween(5000, easing = LinearEasing), RepeatMode.Restart), label = "phase",
    )
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = size.toPx() * 0.075f
            val amp = stroke * 0.38f
            val r = this.size.minDimension / 2f - stroke / 2f - amp
            val c = center
            drawCircle(track, r, c, style = Stroke(stroke))
            if (fraction > 0.003f) {
                val sweep = (2 * PI * fraction).toFloat()
                val steps = max(24, (sweep * r / 3f).toInt())
                val waves = 12
                val path = Path()
                for (i in 0..steps) {
                    val t = sweep * i / steps
                    val ang = -PI.toFloat() / 2f + t
                    val rr = r + amp * sin(waves * t + phase)
                    val x = c.x + rr * kotlin.math.cos(ang)
                    val y = c.y + rr * kotlin.math.sin(ang)
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path, color, style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    "${(fraction * 100).toInt()}",
                    fontSize = (size.value * 0.27f).sp, lineHeight = (size.value * 0.3f).sp,
                    fontWeight = FontWeight.SemiBold, color = cs.onSurface,
                )
                Text(
                    "%", fontSize = (size.value * 0.11f).sp, lineHeight = (size.value * 0.16f).sp,
                    color = cs.onSurfaceVariant, modifier = Modifier.padding(bottom = (size.value * 0.04f).dp),
                )
            }
            Text(label, style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
        }
    }
}

@Composable
private fun PagerDots(current: Int, count: Int) {
    val cs = MaterialTheme.colorScheme
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(count) { i ->
            val w by animateDpAsState(if (i == current) 22.dp else 8.dp, spring(0.7f, 500f), label = "dotW")
            Box(
                Modifier.height(8.dp).width(w).clip(CircleShape)
                    .background(if (i == current) cs.primary else cs.outlineVariant)
            )
        }
    }
}

// ======================= Вкладки =======================

@Composable
private fun PillTabs(labels: List<String>, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier.fillMaxWidth().height(52.dp).clip(CircleShape).background(cs.surfaceContainer).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        labels.forEachIndexed { i, label ->
            val on = i == selected
            val bg by animateColorAsState(if (on) cs.secondaryContainer else Color.Transparent, tween(250), label = "tabBg")
            val fg by animateColorAsState(if (on) cs.onSecondaryContainer else cs.onSurfaceVariant, tween(250), label = "tabFg")
            val src = remember { MutableInteractionSource() }
            val pressed by src.collectIsPressedAsState()
            val corner by animateDpAsState(if (pressed) 14.dp else 24.dp, spring(0.55f, 520f), label = "tabCorner")
            Box(
                Modifier.weight(1f).fillMaxSize().clip(RoundedCornerShape(corner)).background(bg)
                    .clickable(interactionSource = src, indication = null) { onSelect(i) },
                contentAlignment = Alignment.Center,
            ) {
                Text(label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = fg)
            }
        }
    }
}

// ======================= Плитки =======================

@Composable
private fun TileGrid(tiles: List<Tile>, wide: Boolean, side: Dp) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(if (wide) 168.dp else 150.dp),
        contentPadding = PaddingValues(start = side, top = 12.dp, end = side, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(tiles) { t -> TileView(t, wide) }
    }
}

@Composable
private fun TileView(t: Tile, wide: Boolean) {
    val cs = MaterialTheme.colorScheme
    val (container, onContainer) = when (t.role) {
        Role.PRIMARY -> cs.primaryContainer to cs.onPrimaryContainer
        Role.SECONDARY -> cs.secondaryContainer to cs.onSecondaryContainer
        Role.TERTIARY -> cs.tertiaryContainer to cs.onTertiaryContainer
        Role.NEUTRAL -> cs.surfaceVariant to cs.onSurfaceVariant
    }
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val spec = spring<Dp>(0.55f, 520f)
    val card by animateDpAsState(if (pressed) 16.dp else 28.dp, spec, label = "tileCard")
    val d = if (wide) 56.dp else 48.dp
    val icon by animateDpAsState(if (pressed) d * 0.28f else d / 2, spec, label = "tileIcon")
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, spring(0.6f, 500f), label = "tileScale")
    Column(
        Modifier
            .fillMaxWidth()
            .graphicsScale(scale)
            .clip(RoundedCornerShape(card))
            .background(cs.surfaceContainerLow)
            .clickable(interactionSource = src, indication = null, onClick = t.onClick)
            .padding(16.dp),
    ) {
        Box(
            Modifier.size(d).clip(RoundedCornerShape(icon)).background(container),
            contentAlignment = Alignment.Center,
        ) {
            Icon(t.icon, null, Modifier.size(d * 0.5f), tint = onContainer)
        }
        Spacer(Modifier.height(14.dp))
        Text(
            t.label,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = cs.onSurface,
        )
        Text(
            t.subtitle ?: " ",
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = cs.onSurfaceVariant,
        )
    }
}

private fun Modifier.graphicsScale(s: Float): Modifier =
    this.then(Modifier.graphicsLayer { scaleX = s; scaleY = s })
