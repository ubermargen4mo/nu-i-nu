package dev.myfiles

import android.os.Environment
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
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
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import androidx.compose.ui.graphics.Brush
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

/** Главный экран: сводка по памяти и две вкладки — «Локально» и «Библиотека». */
@Composable
fun HomeScreen(vm: ExplorerViewModel) {
    val cs = MaterialTheme.colorScheme
    var tab by rememberSaveable { mutableIntStateOf(0) }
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
                    Color(0xFFF5B83D),
                ) { vm.navigate(r.file) }
            )
        }
        add(Tile("Система", Icons.Default.Memory, Color(0xFF94A3B8)) { vm.navigate(File("/")) })
        val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        add(Tile("Загрузки", Icons.Default.Download, Color(0xFF38BDF8)) { vm.navigate(downloads) })
        add(Tile("Программы", Icons.Default.Android, Color(0xFF4ADE80)) { vm.openApps() })
        add(Tile("Корзина", Icons.Default.Delete, Color(0xFFFB923C)) { vm.openTrash() })
        vm.bookmarks.forEach { path ->
            val f = File(path)
            add(Tile(f.name.ifEmpty { path }, Icons.Default.Star, Color(0xFFFACC15)) { vm.navigate(f) })
        }
    }
    val library = listOf(
        Tile("Фото", Icons.Default.Image, LibKind.PHOTO.color()) { vm.openLibrary(LibKind.PHOTO) },
        Tile("Аудио", Icons.Default.MusicNote, LibKind.AUDIO.color()) { vm.openLibrary(LibKind.AUDIO) },
        Tile("Видео", Icons.Default.Movie, LibKind.VIDEO.color()) { vm.openLibrary(LibKind.VIDEO) },
        Tile("Документы", Icons.Default.Description, LibKind.DOCS.color()) { vm.openLibrary(LibKind.DOCS) },
        Tile("Новые файлы", Icons.Default.History, Color(0xFF94A3B8)) { vm.openRecent() },
    )

    Column(Modifier.fillMaxSize().background(cs.background)) {
        // ---- шапка со сводкой ----
        Column(
            Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(cs.primaryContainer, cs.background)))
                .statusBarsPadding()
                .padding(bottom = 20.dp),
        ) {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Файлы", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, contentDescription = "Ещё") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text("Настройки просмотрщиков") },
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
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StorageRing(vm.usedBytes, vm.totalBytes)
                Spacer(Modifier.width(24.dp))
                Column {
                    StatRow("Фото", vm.photoBytes)
                    StatRow("Аудио", vm.audioBytes)
                    StatRow("Видео", vm.videoBytes)
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(onClick = { vm.openLarge() }, shape = RoundedCornerShape(12.dp)) {
                        Text("КРУПНЫЕ ФАЙЛЫ")
                    }
                }
            }
        }

        TabRow(selectedTabIndex = tab, containerColor = Color.Transparent) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("ЛОКАЛЬНО") })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("БИБЛИОТЕКА") })
        }

        val tiles = if (tab == 0) local else library
        LazyVerticalGrid(
            columns = GridCells.Adaptive(96.dp),
            contentPadding = PaddingValues(12.dp, 20.dp, 12.dp, 24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            modifier = Modifier.weight(1f),
        ) {
            items(tiles) { t -> TileView(t) }
        }
    }

    if (settings) SettingsDialog { settings = false }
}

@Composable
private fun TileView(t: Tile) {
    val cs = MaterialTheme.colorScheme
    Column(
        Modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = t.onClick).padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(64.dp).clip(RoundedCornerShape(22.dp)).background(cs.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(t.icon, null, Modifier.size(32.dp), tint = cs.onSecondaryContainer)
        }
        Spacer(Modifier.height(8.dp))
        Text(
            t.label,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun StatRow(label: String, bytes: Long) {
    Row(Modifier.width(190.dp).padding(vertical = 2.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(
            formatSize(bytes),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun StorageRing(used: Long, total: Long) {
    val cs = MaterialTheme.colorScheme
    val fraction = if (total > 0) (used.toFloat() / total).coerceIn(0f, 1f) else 0f
    val track = cs.primary.copy(alpha = 0.18f)
    val arc = cs.primary
    Box(Modifier.size(164.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = 12.dp.toPx()
            val inset = w / 2
            val sz = Size(size.width - w, size.height - w)
            drawArc(track, 0f, 360f, false, Offset(inset, inset), sz, style = Stroke(w))
            drawArc(arc, -90f, 360f * fraction, false, Offset(inset, inset), sz, style = Stroke(w, cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("${(fraction * 100).toInt()}%", fontSize = 34.sp, color = cs.onBackground)
            Text("Основная память", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
            Text(
                "${formatSize(used)} / ${formatSize(total)}",
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant,
            )
        }
    }
}
