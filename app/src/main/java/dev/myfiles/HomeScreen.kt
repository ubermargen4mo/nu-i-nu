package dev.myfiles

import android.os.Environment
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import java.io.File

private class Tile(val label: String, val icon: ImageVector, val color: Color, val onClick: () -> Unit)

/** Главный экран: цветная шапка с волной, кольцо памяти (2 страницы), вкладки и круглые плитки. */
@OptIn(ExperimentalFoundationApi::class)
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
                    Color(0xFFF59E0B),
                ) { vm.navigate(r.file) }
            )
        }
        add(Tile("Система", Icons.Default.Memory, Color(0xFF3F4650)) { vm.navigate(File("/")) })
        val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        add(Tile("Загрузки", Icons.Default.Download, Color(0xFF2196F3)) { vm.navigate(downloads) })
        add(Tile("Программы", Icons.Default.Android, Color(0xFF8BC34A)) { vm.openApps() })
        add(Tile("Корзина", Icons.Default.Delete, Color(0xFF607D8B)) { vm.openTrash() })
        vm.bookmarks.forEach { path ->
            val f = File(path)
            add(Tile(f.name.ifEmpty { path }, Icons.Default.Star, Color(0xFFEAB308)) { vm.navigate(f) })
        }
    }
    val library = listOf(
        Tile("Фото", Icons.Default.Image, Color(0xFF7B1FA2)) { vm.openLibrary(LibKind.PHOTO) },
        Tile("Аудио", Icons.Default.MusicNote, Color(0xFF00897B)) { vm.openLibrary(LibKind.AUDIO) },
        Tile("Видео", Icons.Default.Movie, Color(0xFFC62828)) { vm.openLibrary(LibKind.VIDEO) },
        Tile("Документы", Icons.Default.Description, Color(0xFF2B5797)) { vm.openLibrary(LibKind.DOCS) },
        Tile("Новые файлы", Icons.Default.History, Color(0xFF5F6F6B)) { vm.openRecent() },
    )

    val onHeader = cs.onPrimaryContainer
    val tabPager = rememberPagerState { 2 }
    val scope = rememberCoroutineScope()

    BoxWithConstraints(Modifier.fillMaxSize().background(cs.background)) {
        val wide = maxWidth >= 600.dp
        Column(Modifier.fillMaxSize()) {
            // ---- шапка (размеры сняты с Cx на планшете: 1dp = 1,56 px скриншота) ----
            Column(Modifier.fillMaxWidth().background(cs.primaryContainer).statusBarsPadding()) {
                Row(
                    Modifier.fillMaxWidth().height(56.dp).padding(start = 20.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Файлы", fontSize = 22.sp, color = onHeader, modifier = Modifier.weight(1f))
                    Box {
                        IconButton(onClick = { menu = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "Ещё", tint = onHeader)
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
                val pager = rememberPagerState { 2 }
                Box(Modifier.fillMaxWidth().height(if (wide) 285.dp else 250.dp)) {
                    HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { page ->
                        Row(
                            Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (page == 0) {
                                StorageRing("Основная память", vm.usedBytes, vm.totalBytes, onHeader, whole = true)
                                Spacer(Modifier.width(if (wide) 40.dp else 24.dp))
                                Column(Modifier.width(if (wide) 154.dp else 140.dp)) {
                                    StatRow("Фото", formatSize(vm.photoBytes), onHeader)
                                    StatRow("Аудио", formatSize(vm.audioBytes), onHeader)
                                    StatRow("Видео", formatSize(vm.videoBytes), onHeader)
                                    Spacer(Modifier.height(5.dp))
                                    OutlinedButton(
                                        onClick = { vm.openClean() },
                                        modifier = Modifier.fillMaxWidth().height(35.dp),
                                        shape = RoundedCornerShape(4.dp),
                                        contentPadding = PaddingValues(0.dp),
                                        border = BorderStroke(1.dp, onHeader),
                                    ) {
                                        Text("ОЧИСТКА", color = onHeader, fontSize = 14.sp, letterSpacing = 1.25.sp, lineHeight = 18.sp)
                                    }
                                }
                            } else {
                                StorageRing("Оперативная память", vm.ramUsed, vm.ramTotal, onHeader, whole = false)
                                Spacer(Modifier.width(if (wide) 40.dp else 24.dp))
                                Column(Modifier.width(if (wide) 154.dp else 140.dp)) {
                                    StatRow("Занято", formatSize(vm.ramUsed), onHeader)
                                    StatRow("Свободно", formatSize((vm.ramTotal - vm.ramUsed).coerceAtLeast(0)), onHeader)
                                    StatRow("Корзина", formatSize(vm.trashBytes), onHeader)
                                }
                            }
                        }
                    }
                    Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 30.dp)) {
                        repeat(2) { i ->
                            Box(
                                Modifier.padding(horizontal = 9.dp).size(8.dp).clip(CircleShape)
                                    .background(if (pager.currentPage == i) onHeader else onHeader.copy(alpha = 0.35f))
                            )
                        }
                    }
                }
            }
            WaveEdge(cs.primaryContainer, cs.background)

            CompactTabs(listOf("ЛОКАЛЬНО", "БИБЛИОТЕКА"), tabPager.currentPage) { i ->
                scope.launch { tabPager.animateScrollToPage(i) }
            }

            HorizontalPager(state = tabPager, modifier = Modifier.weight(1f).fillMaxWidth()) { page ->
                TileGrid(if (page == 0) local else library, wide)
            }
        }
    }

    if (settings) SettingsDialog { settings = false }
}

@Composable
private fun TileGrid(tiles: List<Tile>, wide: Boolean) {
    LazyVerticalGrid(
        columns = if (wide) GridCells.FixedSize(178.dp) else GridCells.Fixed(4),
        contentPadding = PaddingValues(start = if (wide) 13.dp else 0.dp, top = 32.dp, end = 0.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(tiles) { t -> TileView(t, wide) }
    }
}

@Composable
private fun TileView(t: Tile, wide: Boolean) {
    val d = if (wide) 96.dp else 62.dp
    val src = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val r by androidx.compose.animation.core.animateDpAsState(
        if (pressed) d * 0.3f else d / 2, androidx.compose.animation.core.spring(0.55f, 520f), label = "tile",
    )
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
            Icon(t.icon, null, Modifier.size(d * 0.52f), tint = Color.White)
        }
        Spacer(Modifier.height(if (wide) 14.dp else 8.dp))
        Text(
            t.label,
            fontSize = if (wide) 21.sp else 14.sp,
            lineHeight = if (wide) 26.sp else 18.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun StatRow(label: String, value: String, color: Color) {
    Row(Modifier.fillMaxWidth().height(23.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 11.sp, lineHeight = 14.sp, color = color, modifier = Modifier.weight(1f))
        Text(value, fontSize = 11.sp, lineHeight = 14.sp, color = color.copy(alpha = 0.85f))
    }
}

@Composable
private fun StorageRing(title: String, used: Long, total: Long, color: Color, whole: Boolean) {
    val fraction = if (total > 0) (used.toFloat() / total).coerceIn(0f, 1f) else 0f
    Box(Modifier.size(160.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = 4.dp.toPx()
            val inset = w / 2
            val sz = Size(size.width - w, size.height - w)
            drawArc(color.copy(alpha = 0.3f), 0f, 360f, false, Offset(inset, inset), sz, style = Stroke(w))
            drawArc(color, -90f, 360f * fraction, false, Offset(inset, inset), sz, style = Stroke(w, cap = StrokeCap.Butt))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text("${(fraction * 100).toInt()}", fontSize = 30.sp, lineHeight = 36.sp, color = color)
                Text("%", fontSize = 15.sp, lineHeight = 22.sp, color = color, modifier = Modifier.padding(bottom = 3.dp))
            }
            Text(title, fontSize = 14.sp, lineHeight = 18.sp, color = color, maxLines = 1)
            Text(
                if (whole) "${formatGbWhole(used)} / ${formatGbWhole(total)}" else "${formatSize(used)} / ${formatSize(total)}",
                fontSize = 11.sp, lineHeight = 14.sp, color = color.copy(alpha = 0.85f), modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}
