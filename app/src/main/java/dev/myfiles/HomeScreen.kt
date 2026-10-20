package dev.myfiles

import android.os.Environment
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max

// Приглушённые цвета значков
private val cStorage = Color(0xFFC99A3E)
private val cSystem = Color(0xFF59616F)
private val cDownloads = Color(0xFF4F8FCB)
private val cApps = Color(0xFF7FA65A)
private val cStar = Color(0xFFBBA23F)
private val cPhoto = Color(0xFF8A5AA0)
private val cAudio = Color(0xFF3F9488)
private val cVideo = Color(0xFFB25555)
private val cDocs = Color(0xFF4F78B0)
private val cRecent = Color(0xFF6E8480)
private val cClean = Color(0xFFC0743F)
private val cCamera = Color(0xFF6A62C4)

/**
 * Главный экран: три страницы (Главная · Библиотека · Файлы), которые листаются свайпом,
 * и плавающая нижняя пилюля с вкладками и отдельной кнопкой поиска.
 * Иерархия как в iOS (крупный заголовок, секции, сгруппированные списки), формы и пружины — Material 3 Expressive.
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun HomeScreen(vm: ExplorerViewModel) {
    val cs = MaterialTheme.colorScheme
    var settings by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LifecycleResumeEffect(Unit) {
        vm.loadStats()
        onPauseOrDispose { }
    }

    val pager = rememberPagerState(initialPage = vm.homeTab.coerceIn(0, 2)) { 3 }
    LaunchedEffect(pager) { snapshotFlow { pager.currentPage }.collect { vm.homeTab = it } }
    BackHandler(enabled = pager.currentPage != 0) { scope.launch { pager.animateScrollToPage(0, animationSpec = spring(0.85f, 300f)) } }

    BoxWithConstraints(Modifier.fillMaxSize().background(cs.background)) {
        val wide = maxWidth >= 600.dp
        val side = if (wide) 32.dp else 20.dp
        HorizontalPager(state = pager, modifier = Modifier.fillMaxSize(), beyondViewportPageCount = 1) { page ->
            when (page) {
                0 -> HomePage(vm, wide, side) { settings = true }
                1 -> LibraryPage(vm, wide, side) { settings = true }
                else -> FilesPage(vm, wide, side) { settings = true }
            }
        }
        NavPill(
            pager,
            onSelect = { i -> scope.launch { pager.animateScrollToPage(i, animationSpec = spring(0.85f, 300f)) } },
            onSearch = { vm.searchEverywhere() },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .widthIn(max = 560.dp)
                .navigationBarsPadding()
                .padding(start = side, end = side, bottom = 12.dp),
        )
    }

    if (settings) SettingsDialog { settings = false }
}

// ======================= Каркас страницы =======================

@Composable
private fun PageList(
    title: String,
    vm: ExplorerViewModel,
    side: Dp,
    onSettings: () -> Unit,
    content: LazyListScope.() -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val cs = MaterialTheme.colorScheme
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            Modifier.fillMaxHeight().widthIn(max = 760.dp).statusBarsPadding(),
            contentPadding = PaddingValues(start = side, end = side, bottom = 128.dp),
        ) {
            item {
                Column(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth().height(64.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                        Box {
                            Box(
                                Modifier.size(48.dp).clip(CircleShape).background(cs.surfaceContainerHigh)
                                    .border(1.dp, cs.onSurface.copy(alpha = 0.12f), CircleShape)
                                    .clickable { menu = true },
                                contentAlignment = Alignment.Center,
                            ) { Icon(Icons.Rounded.MoreVert, "Ещё") }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(text = { Text("Настройки") }, onClick = { menu = false; onSettings() })
                                DropdownMenuItem(
                                    text = { Text("Скрытые файлы") },
                                    leadingIcon = { Checkbox(checked = vm.showHidden, onCheckedChange = null) },
                                    onClick = { vm.toggleHidden() },
                                )
                            }
                        }
                    }
                    Text(
                        title,
                        fontSize = 40.sp, lineHeight = 46.sp, fontWeight = FontWeight.Bold,
                        color = cs.onSurface, modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 8.dp),
                    )
                }
            }
            content()
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(start = 8.dp, top = 28.dp, bottom = 10.dp),
    )
}

// ======================= Главная =======================

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HomePage(vm: ExplorerViewModel, wide: Boolean, side: Dp, onSettings: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) { tick++; onPauseOrDispose { } }
    val recent by produceState<List<FileItem>>(emptyList(), tick) {
        value = withContext(Dispatchers.IO) {
            runCatching { Library.recent(ctx, limit = 60).filter { !it.isDir }.take(14) }.getOrDefault(emptyList())
        }
    }
    val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)

    PageList("Главная", vm, side, onSettings) {
        item {
            val pager = rememberPagerState { 2 }
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(36.dp)).background(cs.surfaceContainerHigh)
                    .padding(top = 22.dp, bottom = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                HorizontalPager(state = pager, modifier = Modifier.fillMaxWidth()) { page ->
                    if (page == 0) StoragePage(vm, wide) else RamPage(vm, wide)
                }
                Spacer(Modifier.height(10.dp))
                PagerDots(pager.currentPage, 2)
            }
        }
        item { SectionTitle("Быстрый доступ") }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuickCard("Загрузки", Icons.Rounded.Download, cDownloads, Modifier.weight(1f)) { vm.openShortcut(downloads) }
                    QuickCard("Новые файлы", Icons.Rounded.History, cRecent, Modifier.weight(1f)) { vm.openRecent() }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuickCard("Программы", Icons.Rounded.Android, cApps, Modifier.weight(1f)) { vm.openApps() }
                    QuickCard("Очистка", Icons.Rounded.Brush, cClean, Modifier.weight(1f)) { vm.openClean() }
                }
            }
        }
        if (recent.isNotEmpty()) {
            item { SectionTitle("Недавние") }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(horizontal = 2.dp)) {
                    items(recent, key = { it.path }) { f ->
                        RecentCard(f) {
                            if (Viewers.hasInternalFile(ctx, f.file)) Viewers.open(ctx, f.file, SortBy.DATE, false, false)
                            else FileOps.openFile(ctx, f.file)
                        }
                    }
                }
            }
        }
        if (vm.bookmarks.isNotEmpty()) {
            item { SectionTitle("Избранное") }
            item {
                Group {
                    vm.bookmarks.forEachIndexed { i, path ->
                        val f = File(path)
                        GroupRow(Icons.Rounded.Star, cStar, f.name.ifEmpty { path }, null, i < vm.bookmarks.size - 1) { vm.openShortcut(f) }
                    }
                }
            }
        }
    }
}

/** Крупная карточка быстрого доступа: при нажатии скругление меняется (пружина). */
@Composable
private fun QuickCard(label: String, icon: ImageVector, color: Color, modifier: Modifier, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val r by animateDpAsState(if (pressed) 14.dp else 28.dp, spring(0.55f, 520f), label = "quick")
    Row(
        modifier.height(76.dp).clip(RoundedCornerShape(r)).background(cs.surfaceContainerHigh)
            .clickable(interactionSource = src, indication = null, onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(24.dp), tint = Color.White.copy(alpha = 0.95f))
        }
        Spacer(Modifier.width(12.dp))
        Text(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, color = cs.onSurface)
    }
}

@Composable
private fun RecentCard(item: FileItem, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(Modifier.width(120.dp).clip(RoundedCornerShape(24.dp)).clickable(onClick = onClick)) {
        Box(
            Modifier.size(120.dp).clip(RoundedCornerShape(24.dp)).background(cs.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            FileIcon(item, false, Modifier.size(if (item.kind == Kind.IMAGE || item.kind == Kind.VIDEO) 120.dp else 64.dp), iconSize = 34.dp)
        }
        Text(item.name, fontSize = 13.sp, lineHeight = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = cs.onSurface, modifier = Modifier.padding(start = 4.dp, top = 6.dp))
        Text(formatSize(item.size), fontSize = 11.sp, lineHeight = 14.sp, color = cs.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp))
    }
}

// ======================= Библиотека =======================

@Composable
private fun LibraryPage(vm: ExplorerViewModel, wide: Boolean, side: Dp, onSettings: () -> Unit) {
    val cols = if (wide) 4 else 2
    val cards = listOf(
        CatCard("Фото", Icons.Rounded.Image, cPhoto, vm.photoBytes.takeIf { it > 0 }?.let { formatSize(it) }) { vm.openLibrary(LibKind.PHOTO) },
        CatCard("Видео", Icons.Rounded.Movie, cVideo, vm.videoBytes.takeIf { it > 0 }?.let { formatSize(it) }) { vm.openLibrary(LibKind.VIDEO) },
        CatCard("Аудио", Icons.Rounded.MusicNote, cAudio, vm.audioBytes.takeIf { it > 0 }?.let { formatSize(it) }) { vm.openLibrary(LibKind.AUDIO) },
        CatCard("Документы", Icons.Rounded.Description, cDocs, null) { vm.openLibrary(LibKind.DOCS) },
    )
    PageList("Библиотека", vm, side, onSettings) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                cards.chunked(cols).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { c -> CategoryCard(c, Modifier.weight(1f)) }
                        repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        item { SectionTitle("Подборки") }
        item {
            Group {
                GroupRow(Icons.Rounded.History, cRecent, "Новые файлы", "за 2 недели", true) { vm.openRecent() }
                GroupRow(Icons.Rounded.Storage, cStorage, "Крупные файлы", "больше 10 МБ", true) { vm.openLarge() }
                GroupRow(Icons.Rounded.Android, cApps, "Программы", null, false) { vm.openApps() }
            }
        }
    }
}

private class CatCard(val label: String, val icon: ImageVector, val color: Color, val subtitle: String?, val onClick: () -> Unit)

@Composable
private fun CategoryCard(c: CatCard, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val r by animateDpAsState(if (pressed) 16.dp else 32.dp, spring(0.55f, 520f), label = "cat")
    Column(
        modifier.height(132.dp).clip(RoundedCornerShape(r)).background(cs.surfaceContainerHigh)
            .clickable(interactionSource = src, indication = null, onClick = c.onClick)
            .padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Box(Modifier.size(48.dp).clip(CircleShape).background(c.color), contentAlignment = Alignment.Center) {
            Icon(c.icon, null, Modifier.size(26.dp), tint = Color.White.copy(alpha = 0.95f))
        }
        Column {
            Text(c.label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = cs.onSurface, maxLines = 1)
            Text(c.subtitle ?: " ", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1)
        }
    }
}

// ======================= Файлы =======================

@Composable
private fun FilesPage(vm: ExplorerViewModel, wide: Boolean, side: Dp, onSettings: () -> Unit) {
    val pub = Environment.getExternalStorageDirectory()
    fun pubDir(name: String) = File(pub, name)
    val folders = buildList {
        add(Triple("Download", Icons.Rounded.Download to cDownloads, Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)))
        add(Triple("DCIM", Icons.Rounded.CameraAlt to cCamera, pubDir("DCIM")))
        add(Triple("Pictures", Icons.Rounded.Image to cPhoto, pubDir("Pictures")))
        add(Triple("Music", Icons.Rounded.MusicNote to cAudio, pubDir("Music")))
        add(Triple("Movies", Icons.Rounded.Movie to cVideo, pubDir("Movies")))
        add(Triple("Documents", Icons.Rounded.Description to cDocs, pubDir("Documents")))
    }.filter { it.third.isDirectory }

    PageList("Файлы", vm, side, onSettings) {
        item { SectionTitle("Хранилище") }
        item {
            Group {
                val n = vm.roots.size + 1
                vm.roots.forEachIndexed { i, r ->
                    GroupRow(
                        if (i == 0) Icons.Rounded.PhoneAndroid else Icons.Rounded.SdStorage, cStorage,
                        if (i == 0) "Основная память" else r.name,
                        if (i == 0 && vm.totalBytes > 0) "Свободно ${formatGbWhole((vm.totalBytes - vm.usedBytes).coerceAtLeast(0))}" else null,
                        true,
                    ) { vm.navigate(r.file) }
                }
                GroupRow(Icons.Rounded.Memory, cSystem, "Система", null, false) { vm.navigate(File("/")) }
            }
        }
        item { SectionTitle("Папки") }
        item {
            Group {
                val total = folders.size + vm.bookmarks.size
                var k = 0
                folders.forEach { (name, ic, dir) ->
                    k++
                    GroupRow(ic.first, ic.second, name, null, k < total) { vm.openShortcut(dir) }
                }
                vm.bookmarks.forEach { path ->
                    k++
                    val f = File(path)
                    GroupRow(Icons.Rounded.Star, cStar, f.name.ifEmpty { path }, null, k < total) { vm.openShortcut(f) }
                }
            }
        }
    }
}

/** Сгруппированный список как в iOS: одна скруглённая подложка, строки разделены тонкими линиями. */
@Composable
private fun Group(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
        content()
    }
}

@Composable
private fun GroupRow(icon: ImageVector, color: Color, title: String, trailing: String?, divider: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.fillMaxWidth().height(68.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(42.dp).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
                Icon(icon, null, Modifier.size(23.dp), tint = Color.White.copy(alpha = 0.95f))
            }
            Spacer(Modifier.width(14.dp))
            Text(title, fontSize = 18.sp, color = cs.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = trailing == null))
            if (trailing != null) {
                Spacer(Modifier.width(8.dp))
                Text(trailing, fontSize = 15.sp, color = cs.onSurfaceVariant, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
            }
            Spacer(Modifier.width(6.dp))
            Icon(Icons.Rounded.ChevronRight, null, tint = cs.onSurfaceVariant.copy(alpha = 0.7f))
        }
        if (divider) HorizontalDivider(Modifier.padding(start = 72.dp, end = 16.dp), color = cs.onSurface.copy(alpha = 0.08f))
    }
}

// ======================= Нижняя пилюля =======================

private class NavTab(val label: String, val icon: ImageVector)

/**
 * Плавающая пилюля с тремя вкладками и отдельной круглой кнопкой поиска.
 * Подсветка выбранной вкладки едет вслед за свайпом страницы.
 */
@Composable
private fun NavPill(pager: PagerState, onSelect: (Int) -> Unit, onSearch: () -> Unit, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val tabs = listOf(
        NavTab("Главная", Icons.Rounded.Home),
        NavTab("Библиотека", Icons.Rounded.GridView),
        NavTab("Файлы", Icons.Rounded.Folder),
    )
    val density = androidx.compose.ui.platform.LocalDensity.current
    val hi = lerp(cs.surfaceContainerHighest, cs.primary, 0.22f)
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        BoxWithConstraints(
            Modifier.weight(1f).height(70.dp)
                .shadow(10.dp, CircleShape)
                .clip(CircleShape).background(cs.surfaceContainerHigh)
                .border(1.dp, cs.onSurface.copy(alpha = 0.12f), CircleShape)
                .padding(5.dp),
        ) {
            val tabW = maxWidth / tabs.size
            val p = (pager.currentPage + pager.currentPageOffsetFraction).coerceIn(0f, (tabs.size - 1).toFloat())
            val near = kotlin.math.abs(p - Math.round(p))
            val stretch = 1f + near * 0.5f
            val x = tabW * p - tabW * (stretch - 1f) / 2f
            Box(
                Modifier.offset { IntOffset(with(density) { x.roundToPx() }, 0) }
                    .width(tabW * stretch).fillMaxHeight().clip(CircleShape).background(hi)
            )
            Row(Modifier.fillMaxSize()) {
                tabs.forEachIndexed { i, t ->
                    val on = Math.round(p) == i
                    val fg by animateColorAsState(if (on) cs.primary else cs.onSurface.copy(alpha = 0.85f), tween(200), label = "navFg")
                    Column(
                        Modifier.weight(1f).fillMaxHeight().clip(CircleShape)
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onSelect(i) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(t.icon, null, Modifier.size(26.dp), tint = fg)
                        Text(t.label, fontSize = 12.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold, color = fg, maxLines = 1)
                    }
                }
            }
        }
        val src = remember { MutableInteractionSource() }
        val pressed by src.collectIsPressedAsState()
        val r by animateDpAsState(if (pressed) 22.dp else 35.dp, spring(0.55f, 520f), label = "searchBtn")
        Box(
            Modifier.size(70.dp).shadow(10.dp, RoundedCornerShape(r)).clip(RoundedCornerShape(r)).background(cs.surfaceContainerHigh)
                .border(1.dp, cs.onSurface.copy(alpha = 0.12f), RoundedCornerShape(r))
                .clickable(interactionSource = src, indication = null, onClick = onSearch),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.Search, "Поиск", Modifier.size(30.dp), tint = cs.onSurface) }
    }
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

