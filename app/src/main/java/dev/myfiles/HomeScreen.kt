package dev.myfiles

import android.os.Environment
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.pager.PagerState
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
import androidx.compose.ui.graphics.StrokeCap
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
import kotlin.math.max

private class Tile(
    val label: String,
    val icon: ImageVector,
    val color: Color,
    val subtitle: String? = null,
    val onClick: () -> Unit,
)

// Приглушённые цвета значков (прежние были слишком яркими)
private val cStorage = Color(0xFFC99A3E)
private val cSystem = Color(0xFF59616F)
private val cDownloads = Color(0xFF4F8FCB)
private val cApps = Color(0xFF7FA65A)
private val cTrash = Color(0xFF6B7B88)
private val cStar = Color(0xFFBBA23F)
private val cPhoto = Color(0xFF8A5AA0)
private val cAudio = Color(0xFF3F9488)
private val cVideo = Color(0xFFB25555)
private val cDocs = Color(0xFF4F78B0)
private val cRecent = Color(0xFF6E8480)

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
                    cStorage,
                    subtitle = if (i == 0 && vm.totalBytes > 0)
                        "${formatGbWhole((vm.totalBytes - vm.usedBytes).coerceAtLeast(0))} свободно" else null,
                ) { vm.navigate(r.file) }
            )
        }
        add(Tile("Система", Icons.Default.Memory, cSystem) { vm.navigate(File("/")) })
        val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        add(Tile("Загрузки", Icons.Default.Download, cDownloads) { vm.openShortcut(downloads) })
        add(Tile("Программы", Icons.Default.Android, cApps) { vm.openApps() })
        vm.bookmarks.forEach { path ->
            val f = File(path)
            add(Tile(f.name.ifEmpty { path }, Icons.Default.Star, cStar) { vm.openShortcut(f) })
        }
    }
    val library = listOf(
        Tile("Фото", Icons.Default.Image, cPhoto) { vm.openLibrary(LibKind.PHOTO) },
        Tile("Аудио", Icons.Default.MusicNote, cAudio) { vm.openLibrary(LibKind.AUDIO) },
        Tile("Видео", Icons.Default.Movie, cVideo) { vm.openLibrary(LibKind.VIDEO) },
        Tile("Документы", Icons.Default.Description, cDocs) { vm.openLibrary(LibKind.DOCS) },
        Tile("Новые файлы", Icons.Default.History, cRecent) { vm.openRecent() },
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
                        .background(androidx.compose.ui.graphics.lerp(cs.surfaceContainerHigh, cs.primaryContainer, 0.6f))
                        .padding(top = 22.dp, bottom = 12.dp),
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
                listOf("Локально", "Библиотека"), tabPager,
                Modifier.padding(horizontal = side),
            ) { i -> scope.launch { tabPager.animateScrollToPage(i, animationSpec = spring(0.85f, 300f)) } }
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
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Ring(vm.usedBytes, vm.totalBytes, if (wide) 160.dp else 128.dp, cs.primary, "занято")
        Spacer(Modifier.width(if (wide) 36.dp else 20.dp))
        Column(Modifier.width(if (wide) 230.dp else 176.dp)) {
            Text("Основная память", style = MaterialTheme.typography.titleLarge, color = cs.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                if (vm.totalBytes > 0) "${formatGbWhole(vm.usedBytes)} из ${formatGbWhole(vm.totalBytes)}" else "",
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurface.copy(alpha = 0.75f),
            )
            Spacer(Modifier.height(12.dp))
            val other = (vm.usedBytes - vm.photoBytes - vm.audioBytes - vm.videoBytes).coerceAtLeast(0)
            SegmentBar(
                listOf(vm.photoBytes to cPhoto, vm.audioBytes to cAudio, vm.videoBytes to cVideo, other to cs.primary),
                vm.totalBytes,
            )
            Spacer(Modifier.height(10.dp))
            Legend("Фото", formatSize(vm.photoBytes), cPhoto)
            Legend("Аудио", formatSize(vm.audioBytes), cAudio)
            Legend("Видео", formatSize(vm.videoBytes), cVideo)
            Spacer(Modifier.height(12.dp))
            FilledTonalButton(
                onClick = { vm.openClean() },
                shapes = ButtonDefaults.shapes(),
                contentPadding = PaddingValues(horizontal = 22.dp),
            ) { Text("Очистка") }
        }
    }
}

@Composable
private fun RamPage(vm: ExplorerViewModel, wide: Boolean) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Ring(vm.ramUsed, vm.ramTotal, if (wide) 160.dp else 128.dp, cs.tertiary, "занято")
        Spacer(Modifier.width(if (wide) 36.dp else 20.dp))
        Column(Modifier.width(if (wide) 230.dp else 176.dp)) {
            Text("Оперативная память", style = MaterialTheme.typography.titleLarge, color = cs.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                "${formatSize(vm.ramUsed)} из ${formatSize(vm.ramTotal)}",
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurface.copy(alpha = 0.75f),
            )
            Spacer(Modifier.height(12.dp))
            SegmentBar(listOf(vm.ramUsed to cs.tertiary), vm.ramTotal)
            Spacer(Modifier.height(10.dp))
            Legend("Занято", formatSize(vm.ramUsed), cs.tertiary)
            Legend("Свободно", formatSize((vm.ramTotal - vm.ramUsed).coerceAtLeast(0)), cs.onSurface.copy(alpha = 0.35f))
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
        Text(value, style = MaterialTheme.typography.bodyMedium, color = cs.onSurface.copy(alpha = 0.75f), maxLines = 1)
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
            // слишком узкие сегменты расширяем до читаемого минимума
            val w = max(v.toFloat(), total * 0.012f)
            Box(Modifier.weight(w).fillMaxSize().clip(RoundedCornerShape(6.dp)).background(c))
        }
        if (rest > 0 || shown.isEmpty()) {
            Box(
                Modifier.weight(max(rest.toFloat(), 1f)).fillMaxSize()
                    .clip(RoundedCornerShape(6.dp)).background(cs.onSurface.copy(alpha = 0.14f))
            )
        }
    }
}

/** Обычное кольцо: дорожка и дуга. */
@Composable
private fun Ring(used: Long, total: Long, size: Dp, color: Color, label: String) {
    val cs = MaterialTheme.colorScheme
    val target = if (total > 0) (used.toFloat() / total).coerceIn(0f, 1f) else 0f
    val fraction by animateFloatAsState(target, tween(900), label = "ring")
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.toPx() * 0.08f
            val inset = w / 2
            val sz = androidx.compose.ui.geometry.Size(this.size.width - w, this.size.height - w)
            val tl = androidx.compose.ui.geometry.Offset(inset, inset)
            drawArc(cs.onSurface.copy(alpha = 0.14f), 0f, 360f, false, tl, sz, style = Stroke(w))
            drawArc(color, -90f, 360f * fraction, false, tl, sz, style = Stroke(w, cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    "${(fraction * 100).toInt()}",
                    fontSize = (size.value * 0.26f).sp, lineHeight = (size.value * 0.3f).sp,
                    fontWeight = FontWeight.SemiBold, color = cs.onSurface,
                )
                Text(
                    "%", fontSize = (size.value * 0.1f).sp, lineHeight = (size.value * 0.15f).sp,
                    color = cs.onSurface.copy(alpha = 0.75f), modifier = Modifier.padding(bottom = (size.value * 0.035f).dp),
                )
            }
            Text(label, style = MaterialTheme.typography.labelMedium, color = cs.onSurface.copy(alpha = 0.75f))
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
                    .background(if (i == current) cs.primary else cs.onSurface.copy(alpha = 0.3f))
            )
        }
    }
}

// ======================= Вкладки =======================

/** Таблетка-индикатор «перелетает» между вкладками и тянется за свайпом страницы. */
@Composable
private fun PillTabs(labels: List<String>, pager: PagerState, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val n = labels.size
    val density = androidx.compose.ui.platform.LocalDensity.current
    BoxWithConstraints(
        modifier.fillMaxWidth().height(52.dp).clip(CircleShape).background(cs.surfaceContainerHigh).padding(4.dp),
    ) {
        val tabW = maxWidth / n
        val p = pager.currentPage + pager.currentPageOffsetFraction
        val near = kotlin.math.abs(p - Math.round(p))          // 0 у вкладки, 0,5 посередине пути
        val stretch = 1f + near * 0.9f                        // посередине таблетка вытягивается
        val width = tabW * stretch
        val x = tabW * p - tabW * (stretch - 1f) / 2f
        Box(
            Modifier
                .offset { androidx.compose.ui.unit.IntOffset(with(density) { x.roundToPx() }, 0) }
                .width(width).fillMaxSize()
                .clip(CircleShape)
                .background(cs.primary)
        )
        Row(Modifier.fillMaxSize()) {
            labels.forEachIndexed { i, label ->
                val on = Math.round(p) == i
                val fg by animateColorAsState(if (on) cs.onPrimary else cs.onSurface.copy(alpha = 0.8f), tween(200), label = "tabFg")
                Box(
                    Modifier.weight(1f).fillMaxSize().clip(CircleShape)
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onSelect(i) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = fg)
                }
            }
        }
    }
}

// ======================= Плитки =======================

@Composable
private fun TileGrid(tiles: List<Tile>, wide: Boolean, side: Dp) {
    LazyVerticalGrid(
        columns = if (wide) GridCells.FixedSize(160.dp) else GridCells.Fixed(4),
        contentPadding = PaddingValues(start = side, top = 24.dp, end = side, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        horizontalArrangement = if (wide) Arrangement.spacedBy(8.dp) else Arrangement.SpaceEvenly,
        modifier = Modifier.fillMaxSize(),
    ) {
        items(tiles) { t -> TileView(t, wide) }
    }
}

/** Круглый значок (при нажатии превращается в скруглённый квадрат) и подпись под ним. */
@Composable
private fun TileView(t: Tile, wide: Boolean) {
    val cs = MaterialTheme.colorScheme
    val d = if (wide) 88.dp else 62.dp
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val r by animateDpAsState(if (pressed) d * 0.3f else d / 2, spring(0.55f, 520f), label = "tile")
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp))
            .clickable(interactionSource = src, indication = null, onClick = t.onClick)
            .padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(d).clip(RoundedCornerShape(r)).background(t.color),
            contentAlignment = Alignment.Center,
        ) {
            Icon(t.icon, null, Modifier.size(d * 0.52f), tint = Color.White.copy(alpha = 0.95f))
        }
        Spacer(Modifier.height(if (wide) 12.dp else 8.dp))
        Text(
            t.label,
            fontSize = if (wide) 18.sp else 13.sp,
            lineHeight = if (wide) 24.sp else 17.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            color = cs.onSurface,
        )
        if (t.subtitle != null) {
            Text(
                t.subtitle, fontSize = if (wide) 13.sp else 11.sp, lineHeight = 16.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis, color = cs.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
    }
}
