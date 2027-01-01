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
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.material.icons.rounded.ChevronLeft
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
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max

// Цвета значков берутся из системной палитры (Material You): индексы выбирают пару «фон / значок»
private const val A_PRIMARY = 0
private const val A_SECONDARY = 1
private const val A_TERTIARY = 2
private const val A_PRIMARY_C = 3
private const val A_SECONDARY_C = 4
private const val A_TERTIARY_C = 5

private val cStorage = A_PRIMARY
private val cSystem = A_SECONDARY_C
private val cDownloads = A_PRIMARY
private val cApps = A_TERTIARY
private val cStar = A_SECONDARY
private val cPhoto = A_TERTIARY
private val cAudio = A_SECONDARY
private val cVideo = A_PRIMARY_C
private val cDocs = A_SECONDARY_C
private val cRecent = A_SECONDARY_C
private val cClean = A_PRIMARY_C
private val cCamera = A_TERTIARY

@Composable
private fun accentColors(i: Int): Pair<Color, Color> {
    val cs = MaterialTheme.colorScheme
    return when (i) {
        A_PRIMARY -> cs.primary to cs.onPrimary
        A_SECONDARY -> cs.secondary to cs.onSecondary
        A_TERTIARY -> cs.tertiary to cs.onTertiary
        A_PRIMARY_C -> cs.primaryContainer to cs.onPrimaryContainer
        A_SECONDARY_C -> cs.secondaryContainer to cs.onSecondaryContainer
        else -> cs.tertiaryContainer to cs.onTertiaryContainer
    }
}

@Composable
private fun IconDot(icon: ImageVector, accent: Int, size: Dp = 40.dp) {
    val (bg, fg) = accentColors(accent)
    Box(Modifier.size(size).clip(CircleShape).background(bg), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(size * 0.56f), tint = fg)
    }
}

/**
 * Главный экран: три страницы (Главная · Библиотека · Файлы), которые листаются свайпом.
 * Навигация вынесена наружу: на телефоне это нижняя пилюля ([HomeNavPill]), на планшете — боковое меню ([HomeRail]).
 * Иерархия как в iOS (крупный заголовок, секции, сгруппированные списки), формы и пружины — Material 3 Expressive.
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun HomeScreen(vm: ExplorerViewModel, wide: Boolean) {
    val cs = MaterialTheme.colorScheme
    var settings by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf<Dlg?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val selecting = vm.selected.isNotEmpty() && vm.pick == null

    LaunchedEffect(Unit) {
        snapshotFlow { vm.message }.filterNotNull().collect { m ->
            vm.consumeMessage()
            snackbar.showSnackbar(m)
        }
    }

    LifecycleResumeEffect(Unit) {
        vm.loadStats()
        vm.loadRecent()
        onPauseOrDispose { }
    }

    val pager = rememberPagerState(initialPage = vm.homeTab.coerceIn(0, 2)) { 3 }
    LaunchedEffect(pager) {
        snapshotFlow { pager.currentPage + pager.currentPageOffsetFraction }.collect {
            vm.homePos = it
            vm.homeTab = pager.currentPage
        }
    }
    LaunchedEffect(Unit) {
        snapshotFlow { vm.homeGoto }.collect { i ->
            if (i >= 0) {
                if (i != 0 && vm.pick == null) vm.clearSelection()
                pager.animateScrollToPage(i, animationSpec = spring(0.85f, 300f))
                vm.homeGoto = -1
            }
        }
    }
    BackHandler(enabled = pager.currentPage != 0 && !selecting) { vm.homeGoto = 0 }

    val side = if (wide) 28.dp else 16.dp
    Box(Modifier.fillMaxSize().background(cs.background)) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                HorizontalPager(
                    state = pager, modifier = Modifier.fillMaxSize(), beyondViewportPageCount = 1,
                    userScrollEnabled = !selecting, // действия относятся к файлам этой страницы
                ) { page ->
                    when (page) {
                        0 -> HomePage(vm, wide, side, show = { dialog = it }) { settings = true }
                        1 -> LibraryPage(vm, wide, side) { settings = true }
                        else -> FilesPage(vm, wide, side) { settings = true }
                    }
                }
                // сообщение — над панелью действий, чтобы не закрывать кнопки
                SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
            }
            // панель под страницей, а не поверх: иначе она закрывает сами «Недавние»
            if (selecting) SelectionActions(vm) { dialog = it }
        }
        if (selecting) Box(Modifier.align(Alignment.TopCenter)) { SelectionBar(vm) }
    }
    FileDialogs(vm, dialog) { dialog = it }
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
    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(start = side, end = side, bottom = 20.dp),
    ) {
        item {
            Row(Modifier.fillMaxWidth().padding(start = 4.dp).height(64.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold,
                    color = cs.onSurface, modifier = Modifier.weight(1f),
                )
                Box {
                    Box(
                        Modifier.size(40.dp).clip(CircleShape).background(cs.surfaceContainerHigh)
                            .clickable { menu = true },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Rounded.MoreVert, "Ещё", Modifier.size(22.dp)) }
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
        }
        content()
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(start = 6.dp, top = 20.dp, bottom = 8.dp),
    )
}

// ======================= Главная =======================

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HomePage(vm: ExplorerViewModel, wide: Boolean, side: Dp, show: (Dlg?) -> Unit, onSettings: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val ctx = LocalContext.current
    val recent = vm.recent
    val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)

    PageList("Главная", vm, side, onSettings) {
        item {
            val pager = rememberPagerState { 2 }
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(32.dp)).background(cs.surfaceContainerHigh)
                    .padding(top = 18.dp, bottom = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                HorizontalPager(state = pager, modifier = Modifier.fillMaxWidth()) { page ->
                    if (page == 0) StoragePage(vm, wide) else RamPage(vm, wide)
                }
                Spacer(Modifier.height(8.dp))
                PagerDots(pager.currentPage, 2)
            }
        }
        item { SectionTitle("Быстрый доступ") }
        item {
            val quick = listOf(
                Quick("Загрузки", Icons.Rounded.Download, cDownloads) { vm.openShortcut(downloads) },
                Quick("Новые файлы", Icons.Rounded.History, cRecent) { vm.openRecent() },
                Quick("Программы", Icons.Rounded.Android, cApps) { vm.openApps() },
                Quick("Очистка", Icons.Rounded.Brush, cClean) { vm.openClean() },
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                quick.chunked(if (wide) 4 else 2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { q -> QuickCard(q, Modifier.weight(1f)) }
                    }
                }
            }
        }
        if (recent.isNotEmpty()) {
            item { SectionTitle("Недавние") }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(horizontal = 2.dp)) {
                    items(recent, key = { it.path }) { f ->
                        RecentCard(
                            f,
                            selected = f.path in vm.selected,
                            onClick = { openOrToggle(ctx, vm, f, show) },
                            onLongClick = { longPress(vm, f) },
                        )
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

private class Quick(val label: String, val icon: ImageVector, val accent: Int, val onClick: () -> Unit)

/** Карточка быстрого доступа: при нажатии скругление меняется (пружина). */
@Composable
private fun QuickCard(q: Quick, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val r by animateDpAsState(if (pressed) 12.dp else 24.dp, spring(0.55f, 520f), label = "quick")
    Row(
        modifier.height(60.dp).clip(RoundedCornerShape(r)).background(cs.surfaceContainerHigh)
            .clickable(interactionSource = src, indication = null, onClick = q.onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconDot(q.icon, q.accent, 40.dp)
        Spacer(Modifier.width(10.dp))
        Text(q.label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, color = cs.onSurface)
    }
}

/** Недавний файл: ведёт себя как файл в папке (долгое нажатие — выделить). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RecentCard(item: FileItem, selected: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(
        Modifier.width(96.dp).clip(RoundedCornerShape(20.dp))
            .background(if (selected) cs.primaryContainer else Color.Transparent)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(bottom = 4.dp),
    ) {
        Box(
            Modifier.size(96.dp).clip(RoundedCornerShape(20.dp)).background(cs.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            FileIcon(item, selected, Modifier.size(if (selected || item.kind == Kind.IMAGE || item.kind == Kind.VIDEO) 96.dp else 52.dp), iconSize = 30.dp)
        }
        Text(item.name, fontSize = 12.sp, lineHeight = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = cs.onSurface, modifier = Modifier.padding(start = 4.dp, top = 5.dp))
        Text(formatSize(item.size), fontSize = 11.sp, lineHeight = 13.sp, color = cs.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp))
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
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                cards.chunked(cols).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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

private class CatCard(val label: String, val icon: ImageVector, val accent: Int, val subtitle: String?, val onClick: () -> Unit)

@Composable
private fun CategoryCard(c: CatCard, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val r by animateDpAsState(if (pressed) 14.dp else 28.dp, spring(0.55f, 520f), label = "cat")
    Column(
        modifier.height(104.dp).clip(RoundedCornerShape(r)).background(cs.surfaceContainerHigh)
            .clickable(interactionSource = src, indication = null, onClick = c.onClick)
            .padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        IconDot(c.icon, c.accent, 38.dp)
        Column {
            Text(c.label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = cs.onSurface, maxLines = 1)
            Text(c.subtitle ?: " ", fontSize = 12.sp, lineHeight = 14.sp, color = cs.onSurfaceVariant, maxLines = 1)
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
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
        content()
    }
}

@Composable
private fun GroupRow(icon: ImageVector, accent: Int, title: String, trailing: String?, divider: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            IconDot(icon, accent, 36.dp)
            Spacer(Modifier.width(12.dp))
            Text(title, fontSize = 16.sp, color = cs.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = trailing == null))
            if (trailing != null) {
                Spacer(Modifier.width(8.dp))
                Text(trailing, fontSize = 14.sp, color = cs.onSurfaceVariant, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
            }
            Spacer(Modifier.width(4.dp))
            Icon(Icons.Rounded.ChevronRight, null, Modifier.size(20.dp), tint = cs.onSurfaceVariant.copy(alpha = 0.7f))
        }
        if (divider) HorizontalDivider(Modifier.padding(start = 62.dp, end = 14.dp), color = cs.onSurface.copy(alpha = 0.08f))
    }
}

// ======================= Навигация: пилюля (телефон) и боковое меню (планшет) =======================

private class NavTab(val label: String, val icon: ImageVector)

private val navTabs = listOf(
    NavTab("Главная", Icons.Rounded.Home),
    NavTab("Библиотека", Icons.Rounded.GridView),
    NavTab("Файлы", Icons.Rounded.Folder),
)

/**
 * Нижняя пилюля: три раздела и поиск в одной полосе. Подсветка раздела едет вслед за свайпом страницы.
 * [joined] — над пилюлей стоит мини-плеер: верхние углы почти прямые, между блоками узкий зазор (сегменты).
 */
@Composable
fun HomeNavPill(vm: ExplorerViewModel, joined: Boolean, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val density = androidx.compose.ui.platform.LocalDensity.current
    val topR by animateDpAsState(if (joined) 6.dp else 30.dp, tween(220), label = "pillTop")
    val gap by animateDpAsState(if (joined) 3.dp else 0.dp, tween(220), label = "pillGap")
    val shape = RoundedCornerShape(topStart = topR, topEnd = topR, bottomStart = 30.dp, bottomEnd = 30.dp)
    val slots = navTabs.size + 1
    Box(modifier.fillMaxWidth().padding(top = gap)) {
        BoxWithConstraints(
            Modifier.fillMaxWidth().height(60.dp).clip(shape).background(cs.surfaceContainerHigh).padding(4.dp),
        ) {
            val slotW = maxWidth / slots
            val p = vm.homePos.coerceIn(0f, (navTabs.size - 1).toFloat())
            val near = kotlin.math.abs(p - Math.round(p))
            val stretch = 1f + near * 0.5f
            val x = slotW * p - slotW * (stretch - 1f) / 2f
            Box(
                Modifier.offset { IntOffset(with(density) { x.roundToPx() }, 0) }
                    .width(slotW * stretch).fillMaxHeight().clip(CircleShape).background(cs.secondaryContainer)
            )
            Row(Modifier.fillMaxSize()) {
                navTabs.forEachIndexed { i, t ->
                    val on = Math.round(p) == i
                    val fg by animateColorAsState(if (on) cs.onSecondaryContainer else cs.onSurfaceVariant, tween(200), label = "navFg")
                    PillSlot(t.icon, t.label, fg, Modifier.weight(1f)) { vm.openHomeTab(i) }
                }
                PillSlot(Icons.Rounded.Search, "Поиск", cs.onSurfaceVariant, Modifier.weight(1f)) { vm.searchEverywhere() }
            }
        }
    }
}

@Composable
private fun PillSlot(icon: ImageVector, label: String, fg: Color, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.fillMaxHeight().clip(CircleShape)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = fg)
        Text(label, fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.SemiBold, color = fg, maxLines = 1, softWrap = false)
    }
}

/**
 * Боковое меню планшета (как в дашбордах): заголовок со скрытием, поиск, разделы, быстрый доступ
 * и мини-плеер внизу ([mini]). Показывается на всех экранах, скрывается кнопкой.
 */
@Composable
fun SideMenu(vm: ExplorerViewModel, mini: @Composable () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
    // какой пункт подсвечен: 0-2 — разделы, 3 — программы, 4 — очистка, -1 — ничего
    val selected = when (vm.route) {
        Route.Home -> Math.round(vm.homePos.coerceIn(0f, 2f))
        Route.Files -> 2
        is Route.Library -> 1
        Route.Apps -> 3
        Route.Clean -> 4
    }
    Column(
        Modifier.fillMaxHeight().width(280.dp).background(cs.surfaceContainer)
            .statusBarsPadding().navigationBarsPadding().padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(Modifier.fillMaxWidth().height(52.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Файлы", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = cs.onSurface, modifier = Modifier.weight(1f).padding(start = 8.dp))
            Box(
                Modifier.size(40.dp).clip(CircleShape).clickable { vm.toggleSidebar() },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.ChevronLeft, "Скрыть меню", tint = cs.onSurfaceVariant) }
        }
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier.fillMaxWidth().height(48.dp).clip(CircleShape).background(cs.primaryContainer)
                .clickable { vm.searchEverywhere() }.padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Search, null, tint = cs.onPrimaryContainer)
            Spacer(Modifier.width(12.dp))
            Text("Поиск", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = cs.onPrimaryContainer)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Spacer(Modifier.height(16.dp))
            navTabs.forEachIndexed { i, t -> SideItem(t.icon, t.label, selected == i) { vm.openHomeTab(i) } }
            Text(
                "Быстрый доступ", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = cs.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, top = 22.dp, bottom = 6.dp),
            )
            SideItem(Icons.Rounded.Download, "Загрузки", false) { vm.openShortcut(downloads) }
            SideItem(Icons.Rounded.History, "Новые файлы", false) { vm.openRecent() }
            SideItem(Icons.Rounded.Android, "Программы", selected == 3) { vm.openApps() }
            SideItem(Icons.Rounded.Brush, "Очистка", selected == 4) { vm.openClean() }
            if (vm.bookmarks.isNotEmpty()) {
                Text(
                    "Избранное", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = cs.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, top = 22.dp, bottom = 6.dp),
                )
                vm.bookmarks.forEach { path ->
                    val f = File(path)
                    SideItem(Icons.Rounded.Star, f.name.ifEmpty { path }, false) { vm.openShortcut(f) }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        mini()
    }
}

@Composable
private fun SideItem(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val bg by animateColorAsState(if (selected) cs.secondaryContainer else Color.Transparent, tween(220), label = "sideBg")
    val fg by animateColorAsState(if (selected) cs.onSecondaryContainer else cs.onSurfaceVariant, tween(220), label = "sideFg")
    Row(
        Modifier.fillMaxWidth().height(48.dp).clip(CircleShape).background(bg).clickable(onClick = onClick).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(24.dp), tint = fg)
        Spacer(Modifier.width(14.dp))
        Text(label, fontSize = 16.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Язычок у левого края, когда боковое меню скрыто. */
@Composable
fun SideMenuHandle(vm: ExplorerViewModel, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    Box(
        modifier.width(28.dp).height(72.dp)
            .clip(RoundedCornerShape(topEnd = 18.dp, bottomEnd = 18.dp)).background(cs.secondaryContainer)
            .clickable { vm.toggleSidebar() },
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.Rounded.ChevronRight, "Показать меню", tint = cs.onSecondaryContainer) }
}

// ======================= Карточка памяти =======================

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun StoragePage(vm: ExplorerViewModel, wide: Boolean) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(start = if (wide) 0.dp else 16.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Ring(vm.usedBytes, vm.totalBytes, if (wide) 150.dp else 104.dp, cs.primary, "занято")
        Spacer(Modifier.width(if (wide) 32.dp else 16.dp))
        Column(if (wide) Modifier.width(230.dp) else Modifier.weight(1f).padding(end = 20.dp)) {
            Text("Основная память", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = cs.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                if (vm.totalBytes > 0) "${formatGbWhole(vm.usedBytes)} из ${formatGbWhole(vm.totalBytes)}" else "",
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurface.copy(alpha = 0.75f),
            )
            Spacer(Modifier.height(12.dp))
            val other = (vm.usedBytes - vm.photoBytes - vm.audioBytes - vm.videoBytes).coerceAtLeast(0)
            SegmentBar(
                listOf(vm.photoBytes to cs.tertiary, vm.audioBytes to cs.secondary, vm.videoBytes to cs.error, other to cs.primary),
                vm.totalBytes,
            )
            Spacer(Modifier.height(10.dp))
            Legend("Фото", formatSize(vm.photoBytes), cs.tertiary)
            Legend("Аудио", formatSize(vm.audioBytes), cs.secondary)
            Legend("Видео", formatSize(vm.videoBytes), cs.error)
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
        Modifier.fillMaxWidth().padding(start = if (wide) 0.dp else 16.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Ring(vm.ramUsed, vm.ramTotal, if (wide) 150.dp else 104.dp, cs.tertiary, "занято")
        Spacer(Modifier.width(if (wide) 32.dp else 16.dp))
        Column(if (wide) Modifier.width(230.dp) else Modifier.weight(1f).padding(end = 20.dp)) {
            Text("Оперативная память", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = cs.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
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

