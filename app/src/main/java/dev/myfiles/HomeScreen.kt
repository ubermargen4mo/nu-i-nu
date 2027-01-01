package dev.myfiles

import android.os.Environment
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SpaceDashboard
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.max

/*
 * Главный экран. Раскладка — как в приложениях Apple (крупный заголовок, плитки-счётчики, сгруппированные
 * списки, плавающие вкладки и отдельная круглая кнопка поиска), детали — Material 3 Expressive
 * (фигурные подложки значков, сегментированные строки, пружины, волнистые индикаторы, цвета Material You).
 *
 * Три вкладки отвечают на три разных вопроса и не повторяют друг друга:
 *   Обзор    — где лежит
 *   Недавние — что менялось
 *   Память   — что занимает место
 */

private const val TAB_BROWSE = 0
private const val TAB_RECENT = 1
private const val TAB_STORAGE = 2

/** Высота верхней строки с круглыми кнопками. */
private val BarHeight = 60.dp

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(vm: ExplorerViewModel, wide: Boolean, bottomPad: Dp) {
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
    LaunchedEffect(pager) {
        snapshotFlow { vm.homeGoto }.collectLatest { i ->
            if (i < 0) return@collectLatest
            if (i != pager.currentPage && vm.pick == null) vm.clearSelection()
            pager.settle(i)
            if (vm.homeGoto == i) vm.homeGoto = -1
        }
    }
    // ширина поменялась посреди перелистывания (скрыли боковое меню, повернули экран): не застреваем между страницами
    LaunchedEffect(pager) {
        snapshotFlow { pager.isScrollInProgress to pager.layoutInfo.viewportSize }.collect {
            delay(150)
            if (!pager.isScrollInProgress && vm.homeGoto < 0 && abs(pager.currentPageOffsetFraction) > 0.001f) pager.settle(pager.currentPage)
        }
    }
    BackHandler(enabled = pager.currentPage != TAB_BROWSE && !selecting) { vm.homeGoto = TAB_BROWSE }

    val side = if (wide) 28.dp else 16.dp
    val navBar = if (wide) WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() else 0.dp
    val contentPad = PaddingValues(
        start = side, end = side,
        top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + BarHeight,
        bottom = bottomPad + navBar + if (selecting) 96.dp else 24.dp,
    )
    Box(Modifier.fillMaxSize().background(cs.background)) {
        HorizontalPager(
            state = pager, modifier = Modifier.fillMaxSize(), beyondViewportPageCount = 1,
            userScrollEnabled = !selecting, // действия относятся к файлам этой страницы
        ) { page ->
            when (page) {
                TAB_BROWSE -> BrowsePage(vm, wide, contentPad, show = { dialog = it }) { settings = true }
                TAB_RECENT -> RecentPage(vm, wide, contentPad, show = { dialog = it }) { settings = true }
                else -> StoragePage(vm, wide, contentPad) { settings = true }
            }
        }
        if (selecting) {
            Box(Modifier.align(Alignment.TopCenter)) { SelectionBar(vm) }
            Box(Modifier.align(Alignment.BottomCenter).padding(bottom = bottomPad)) { SelectionActions(vm) { dialog = it } }
        }
        // сообщение — над панелью действий, чтобы не закрывать кнопки
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = bottomPad + navBar + if (selecting) 84.dp else 0.dp))
    }
    FileDialogs(vm, dialog) { dialog = it }
    if (settings) SettingsDialog { settings = false }
}

/** Долистать до страницы. Если палец перехватил анимацию, отменяется только она, а не тот, кто её запустил. */
private suspend fun PagerState.settle(page: Int) {
    try {
        animateScrollToPage(page, animationSpec = spring(0.85f, 300f))
    } catch (e: CancellationException) {
        currentCoroutineContext().ensureActive()
    }
}

// ======================= Каркас страницы =======================

/**
 * Каркас вкладки: сверху строка с круглой кнопкой «Ещё». Крупный заголовок лежит в самой прокрутке ([LargeTitle]),
 * а когда он уезжает вверх, в строке проявляется маленький. [scrolled] — насколько страница прокручена в пикселях.
 */
@Composable
private fun PageFrame(
    title: String,
    vm: ExplorerViewModel,
    wide: Boolean,
    side: Dp,
    scrolled: () -> Int,
    onSettings: () -> Unit,
    content: @Composable () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val bg = cs.background
    val range = with(LocalDensity.current) { 48.dp.toPx() }
    val progress = { (scrolled() / range).coerceIn(0f, 1f) }
    var menu by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
        content()
        Box(
            Modifier.fillMaxWidth()
                .drawBehind { drawRect(Brush.verticalGradient(0f to bg, 0.8f to bg.copy(alpha = 0.94f), 1f to Color.Transparent), alpha = progress()) }
                .statusBarsPadding().height(BarHeight).padding(horizontal = side),
        ) {
            Text(
                title,
                fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = cs.onSurface, maxLines = 1,
                modifier = Modifier.align(Alignment.Center).graphicsLayer { alpha = ((progress() - 0.6f) / 0.4f).coerceIn(0f, 1f) },
            )
            Row(Modifier.align(Alignment.CenterEnd), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // поиск живёт в панели вкладок или в боковом меню; если меню скрыто — здесь
                if (wide && !vm.sidebarOpen) RoundButton(Icons.Rounded.Search, "Поиск") { vm.searchEverywhere() }
                Box {
                    RoundButton(Icons.Rounded.MoreHoriz, "Ещё") { menu = true }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, shape = RoundedCornerShape(20.dp)) {
                        DropdownMenuItem(
                            text = { Text("Скрытые файлы") },
                            leadingIcon = { Checkbox(checked = vm.showHidden, onCheckedChange = null) },
                            onClick = { vm.toggleHidden() },
                        )
                        DropdownMenuItem(text = { Text("Настройки") }, onClick = { menu = false; onSettings() })
                    }
                }
            }
        }
    }
}

@Composable
private fun LargeTitle(text: String) {
    Text(
        text,
        fontSize = 34.sp, lineHeight = 41.sp, fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(start = 4.dp, bottom = 14.dp),
    )
}

/** Круглая кнопка: при нажатии превращается в скруглённый квадрат. */
@Composable
private fun RoundButton(
    icon: ImageVector,
    desc: String,
    size: Dp = 44.dp,
    bg: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    fg: Color = MaterialTheme.colorScheme.onSurface,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val src = remember { MutableInteractionSource() }
    val r = pressCorner(src, size / 2, size * 0.28f)
    Box(
        modifier.size(size).clip(RoundedCornerShape(r)).background(bg)
            .clickable(interactionSource = src, indication = LocalIndication.current, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, desc, Modifier.size(size * 0.5f), tint = fg) }
}

/** Скругление, которое пружинит к [pressed], пока элемент нажат. */
@Composable
private fun pressCorner(src: MutableInteractionSource, idle: Dp, pressed: Dp): Dp {
    val down by src.collectIsPressedAsState()
    val r by animateDpAsState(if (down) pressed else idle, spring(0.55f, 520f), label = "corner")
    return r.coerceAtLeast(0.dp)
}

/**
 * Заголовок секции. С [onOpen] ведёт на свою страницу («Недавние ›»),
 * с [collapsed] и [onToggle] сворачивает секцию, как папки в Заметках.
 */
@Composable
private fun SectionHeader(text: String, collapsed: Boolean = false, onToggle: (() -> Unit)? = null, onOpen: (() -> Unit)? = null) {
    val cs = MaterialTheme.colorScheme
    val click = onToggle ?: onOpen
    Row(
        Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 6.dp).clip(RoundedCornerShape(14.dp))
            .then(if (click != null) Modifier.clickable(onClick = click) else Modifier)
            .height(40.dp).padding(start = 4.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = cs.onSurface)
        if (onOpen != null) Icon(Icons.Rounded.ChevronRight, null, Modifier.size(24.dp), tint = cs.onSurfaceVariant)
        if (onToggle != null) {
            Spacer(Modifier.weight(1f))
            val angle by animateFloatAsState(if (collapsed) -90f else 0f, spring(0.6f, 400f), label = "chevron")
            Icon(Icons.Rounded.ExpandMore, if (collapsed) "Развернуть" else "Свернуть", Modifier.size(24.dp).rotate(angle), tint = cs.primary)
        }
    }
}

// ======================= Строки списков =======================

private class Entry(val title: String, val icon: ImageVector, val trailing: String? = null, val onClick: () -> Unit)

/** Сгруппированный список: у группы большие внешние углы, у соседних строк малые и узкий зазор (сегменты M3E). */
@Composable
private fun EntryGroup(entries: List<Entry>, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        entries.forEachIndexed { i, e -> EntryRow(e, first = i == 0, last = i == entries.lastIndex) }
    }
}

@Composable
private fun EntryRow(e: Entry, first: Boolean, last: Boolean) {
    val cs = MaterialTheme.colorScheme
    val src = remember { MutableInteractionSource() }
    val top = pressCorner(src, if (first) 26.dp else 6.dp, 18.dp)
    val bottom = pressCorner(src, if (last) 26.dp else 6.dp, 18.dp)
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom))
            .background(cs.surfaceContainerHigh)
            .clickable(interactionSource = src, indication = LocalIndication.current, onClick = e.onClick)
            .height(60.dp).padding(start = 12.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(38.dp).clip(CircleShape).background(cs.secondaryContainer), contentAlignment = Alignment.Center) {
            Icon(e.icon, null, Modifier.size(21.dp), tint = cs.onSecondaryContainer)
        }
        Spacer(Modifier.width(14.dp))
        Text(e.title, fontSize = 17.sp, color = cs.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (e.trailing != null) {
            Spacer(Modifier.width(8.dp))
            Text(e.trailing, fontSize = 15.sp, color = cs.onSurfaceVariant, maxLines = 1)
        }
        Spacer(Modifier.width(4.dp))
        Icon(Icons.Rounded.ChevronRight, null, Modifier.size(20.dp), tint = cs.onSurfaceVariant.copy(alpha = 0.6f))
    }
}

// ======================= Обзор =======================

private fun LibKind.icon(): ImageVector = when (this) {
    LibKind.PHOTO -> Icons.Rounded.Image
    LibKind.VIDEO -> Icons.Rounded.Movie
    LibKind.AUDIO -> Icons.Rounded.MusicNote
    LibKind.DOCS -> Icons.Rounded.Description
}

/** Порядок разделов на плитках, в боковом меню и в полосе памяти. */
private val kindOrder = listOf(LibKind.PHOTO, LibKind.VIDEO, LibKind.AUDIO, LibKind.DOCS)

/** Цвет раздела: один и тот же на плитке и в полосе памяти. */
@Composable
private fun LibKind.accent(): Pair<Color, Color> {
    val cs = MaterialTheme.colorScheme
    return when (this) {
        LibKind.PHOTO -> cs.tertiary to cs.onTertiary
        LibKind.VIDEO -> cs.primary to cs.onPrimary
        LibKind.AUDIO -> cs.secondary to cs.onSecondary
        LibKind.DOCS -> cs.primaryContainer to cs.onPrimaryContainer
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LibKind.badgeShape(): Shape = when (this) {
    LibKind.PHOTO -> MaterialShapes.Cookie9Sided.toShape()
    LibKind.VIDEO -> MaterialShapes.Clover4Leaf.toShape()
    LibKind.AUDIO -> MaterialShapes.Sunny.toShape()
    LibKind.DOCS -> MaterialShapes.Cookie4Sided.toShape()
}

private fun placeEntries(vm: ExplorerViewModel): List<Entry> = buildList {
    val free = (vm.totalBytes - vm.usedBytes).coerceAtLeast(0)
    vm.roots.forEachIndexed { i, r ->
        add(
            Entry(
                if (i == 0) "Основная память" else r.name,
                if (i == 0) Icons.Rounded.PhoneAndroid else Icons.Rounded.SdStorage,
                if (i == 0 && vm.totalBytes > 0) "${formatGbWhole(free)} свободно" else null,
            ) { vm.navigate(r.file) }
        )
    }
    add(Entry("Загрузки", Icons.Rounded.Download) { vm.openShortcut(vm.downloadsDir) })
    add(Entry("Программы", Icons.Rounded.Android) { vm.openApps() })
    add(Entry("Система", Icons.Rounded.Memory) { vm.navigate(File("/")) })
}

private fun folderEntries(vm: ExplorerViewModel): List<Entry> {
    val root = Environment.getExternalStorageDirectory()
    return listOf(
        "DCIM" to Icons.Rounded.CameraAlt,
        "Pictures" to Icons.Rounded.Image,
        "Movies" to Icons.Rounded.Movie,
        "Music" to Icons.Rounded.MusicNote,
        "Documents" to Icons.Rounded.Description,
    ).mapNotNull { (name, icon) ->
        val dir = File(root, name)
        if (dir.isDirectory) Entry(name, icon) { vm.openShortcut(dir) } else null
    }
}

private fun bookmarkEntries(vm: ExplorerViewModel): List<Entry> = vm.bookmarks.map { path ->
    val f = File(path)
    Entry(f.name.ifEmpty { path }, Icons.Rounded.Star) { vm.openShortcut(f) }
}

@Composable
private fun BrowsePage(vm: ExplorerViewModel, wide: Boolean, pad: PaddingValues, show: (Dlg?) -> Unit, onSettings: () -> Unit) {
    val ctx = LocalContext.current
    val list = rememberLazyListState()
    val recent = vm.recentStrip
    val bookmarks = bookmarkEntries(vm)
    val folders = remember { folderEntries(vm) }
    val side = pad.calculateLeftPadding(androidx.compose.ui.unit.LayoutDirection.Ltr)

    PageFrame("Обзор", vm, wide, side, { if (list.firstVisibleItemIndex > 0) Int.MAX_VALUE else list.firstVisibleItemScrollOffset }, onSettings) {
        // боковых отступов у списка нет: лента недавних уходит под край экрана
        LazyColumn(
            Modifier.fillMaxSize(), state = list,
            contentPadding = PaddingValues(top = pad.calculateTopPadding(), bottom = pad.calculateBottomPadding()),
        ) {
            item(key = "title") { Box(Modifier.padding(horizontal = side)) { LargeTitle("Обзор") } }
            item(key = "tiles") {
                Column(Modifier.padding(horizontal = side), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    kindOrder.chunked(if (wide) 4 else 2).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            row.forEach { k -> KindTile(k, vm.media[k], Modifier.weight(1f)) { vm.openLibrary(k) } }
                        }
                    }
                }
            }
            if (recent.isNotEmpty()) {
                item(key = "recentHead") {
                    Box(Modifier.padding(horizontal = side)) { SectionHeader("Недавние", onOpen = { vm.openHomeTab(TAB_RECENT) }) }
                }
                item(key = "recent") {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(horizontal = side)) {
                        items(recent, key = { it.path }) { f ->
                            RecentCell(
                                f, f.path in vm.selected, Modifier.width(if (wide) 144.dp else 116.dp),
                                onClick = { openOrToggle(ctx, vm, f, show) },
                                onLongClick = { longPress(vm, f) },
                            )
                        }
                    }
                }
            }
            if (wide) {
                // планшет: места уже есть в боковом меню, поэтому на странице они нужны, только когда меню скрыто
                item(key = "columns") {
                    val places = !vm.sidebarOpen
                    Row(Modifier.padding(horizontal = side), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                        if (places || bookmarks.isNotEmpty()) {
                            Column(Modifier.weight(1f)) {
                                if (places) {
                                    SectionHeader("Места")
                                    EntryGroup(placeEntries(vm))
                                } else FoldSection(vm, "bookmarks", "Избранное", bookmarks)
                            }
                        }
                        Column(Modifier.weight(1f)) {
                            if (places) FoldSection(vm, "bookmarks", "Избранное", bookmarks)
                            FoldSection(vm, "folders", "Папки", folders)
                        }
                    }
                }
            } else {
                item(key = "places") {
                    Column(Modifier.padding(horizontal = side)) {
                        SectionHeader("Места")
                        EntryGroup(placeEntries(vm))
                    }
                }
                item(key = "bookmarks") { Column(Modifier.padding(horizontal = side)) { FoldSection(vm, "bookmarks", "Избранное", bookmarks) } }
                item(key = "folders") { Column(Modifier.padding(horizontal = side)) { FoldSection(vm, "folders", "Папки", folders) } }
            }
        }
    }
}

/** Сворачиваемая секция; пустая не показывается. */
@Composable
private fun FoldSection(vm: ExplorerViewModel, key: String, title: String, entries: List<Entry>) {
    if (entries.isEmpty()) return
    val folded = key in vm.collapsed
    Column {
        SectionHeader(title, collapsed = folded, onToggle = { vm.toggleSection(key) })
        AnimatedVisibility(
            !folded,
            enter = expandVertically(spring(0.85f, 400f)) + fadeIn(tween(180)),
            exit = shrinkVertically(spring(1f, 500f)) + fadeOut(tween(120)),
        ) { EntryGroup(entries) }
    }
}

/** Плитка раздела, как в Напоминаниях: фигурный значок, справа крупно количество, снизу название и размер. */
@Composable
private fun KindTile(kind: LibKind, stat: Library.Stat?, modifier: Modifier, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val (bg, fg) = kind.accent()
    val src = remember { MutableInteractionSource() }
    val r = pressCorner(src, 28.dp, 16.dp)
    Column(
        modifier.clip(RoundedCornerShape(r)).background(cs.surfaceContainerHigh)
            .clickable(interactionSource = src, indication = LocalIndication.current, onClick = onClick)
            .height(116.dp).padding(start = 14.dp, end = 16.dp, top = 14.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(46.dp).clip(kind.badgeShape()).background(bg), contentAlignment = Alignment.Center) {
                Icon(kind.icon(), null, Modifier.size(23.dp), tint = fg)
            }
            Text(
                stat?.let { String.format(java.util.Locale.getDefault(), "%,d", it.count) }.orEmpty(),
                fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold, color = cs.onSurface,
                textAlign = TextAlign.End, maxLines = 1, modifier = Modifier.weight(1f),
            )
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(kind.label, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = cs.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            if (stat != null && stat.bytes > 0) {
                Text(formatSize(stat.bytes), fontSize = 13.sp, color = cs.onSurfaceVariant, maxLines = 1)
            }
        }
    }
}

// ======================= Недавние =======================

/** Ячейка недавнего файла: ведёт себя как файл в папке (долгое нажатие — выделить). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RecentCell(item: FileItem, selected: Boolean, modifier: Modifier, onClick: () -> Unit, onLongClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val src = remember { MutableInteractionSource() }
    val r = pressCorner(src, 24.dp, 14.dp)
    Column(
        modifier.clip(RoundedCornerShape(r))
            .background(if (selected) cs.primaryContainer else Color.Transparent)
            .combinedClickable(interactionSource = src, indication = LocalIndication.current, onClick = onClick, onLongClick = onLongClick)
            .padding(bottom = 8.dp),
    ) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(r)).background(cs.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            val full = selected || item.kind == Kind.IMAGE || item.kind == Kind.VIDEO || item.kind == Kind.AUDIO
            FileIcon(item, selected, if (full) Modifier.fillMaxSize() else Modifier.size(54.dp), iconSize = 34.dp)
        }
        Text(
            item.name, fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            color = if (selected) cs.onPrimaryContainer else cs.onSurface, modifier = Modifier.padding(start = 6.dp, end = 6.dp, top = 6.dp),
        )
        Text(
            formatSize(item.size), fontSize = 12.sp, lineHeight = 15.sp,
            color = if (selected) cs.onPrimaryContainer.copy(alpha = 0.8f) else cs.onSurfaceVariant, modifier = Modifier.padding(horizontal = 6.dp),
        )
    }
}

/** Недавние по дням: сегодня, вчера, последние 7 дней, раньше. Порядок файлов внутри сохраняется. */
private fun groupByDay(files: List<FileItem>): List<Pair<String, List<FileItem>>> {
    val today = LocalDate.now()
    val zone = ZoneId.systemDefault()
    return files.groupBy { f ->
        val day = Instant.ofEpochMilli(f.modified).atZone(zone).toLocalDate()
        when {
            !day.isBefore(today) -> "Сегодня"
            day == today.minusDays(1) -> "Вчера"
            day.isAfter(today.minusDays(7)) -> "За неделю"
            else -> "Раньше"
        }
    }.toList()
}

@Composable
private fun RecentPage(vm: ExplorerViewModel, wide: Boolean, pad: PaddingValues, show: (Dlg?) -> Unit, onSettings: () -> Unit) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val grid = rememberLazyGridState()
    val groups = remember(vm.recent) { groupByDay(vm.recent) }
    val side = pad.calculateLeftPadding(androidx.compose.ui.unit.LayoutDirection.Ltr)

    PageFrame("Недавние", vm, wide, side, { if (grid.firstVisibleItemIndex > 0) Int.MAX_VALUE else grid.firstVisibleItemScrollOffset }, onSettings) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(if (wide) 136.dp else 104.dp), state = grid,
            modifier = Modifier.fillMaxSize(), contentPadding = pad,
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            item(key = "title", span = { GridItemSpan(maxLineSpan) }) { LargeTitle("Недавние") }
            if (groups.isEmpty()) {
                item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                    Column(Modifier.fillMaxWidth().padding(top = 120.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Rounded.History, null, Modifier.size(56.dp), tint = cs.onSurfaceVariant.copy(alpha = 0.6f))
                        Spacer(Modifier.height(12.dp))
                        Text("За две недели новых файлов нет", fontSize = 16.sp, color = cs.onSurfaceVariant, textAlign = TextAlign.Center)
                    }
                }
            }
            groups.forEachIndexed { gi, (label, files) ->
                item(key = "day:$label", span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        label, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = cs.onSurface,
                        modifier = Modifier.padding(start = 4.dp, top = if (gi == 0) 0.dp else 16.dp, bottom = 6.dp),
                    )
                }
                items(files.size, key = { files[it].path }) { i ->
                    val f = files[i]
                    RecentCell(
                        f, f.path in vm.selected, Modifier.fillMaxWidth(),
                        onClick = { openOrToggle(ctx, vm, f, show) },
                        onLongClick = { longPress(vm, f) },
                    )
                }
            }
        }
    }
}

// ======================= Память =======================

@Composable
private fun StoragePage(vm: ExplorerViewModel, wide: Boolean, pad: PaddingValues, onSettings: () -> Unit) {
    val scroll = rememberScrollState()
    val side = pad.calculateLeftPadding(androidx.compose.ui.unit.LayoutDirection.Ltr)
    val actions = listOf(
        Entry("Крупные файлы", Icons.Rounded.Storage, "от 10 МБ") { vm.openLarge(back = Route.Home) },
        Entry("Программы", Icons.Rounded.Android) { vm.openApps() },
    )
    PageFrame("Память", vm, wide, side, { scroll.value }, onSettings) {
        Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(pad)) {
            LargeTitle("Память")
            if (wide) {
                Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    Column(Modifier.weight(1f)) {
                        StorageCard(vm)
                        Spacer(Modifier.height(12.dp))
                        CleanButton { vm.openClean() }
                    }
                    Column(Modifier.weight(1f)) {
                        EntryGroup(actions)
                        Spacer(Modifier.height(12.dp))
                        RamCard(vm)
                    }
                }
            } else {
                StorageCard(vm)
                Spacer(Modifier.height(12.dp))
                CleanButton { vm.openClean() }
                Spacer(Modifier.height(20.dp))
                EntryGroup(actions)
                Spacer(Modifier.height(20.dp))
                RamCard(vm)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CleanButton(onClick: () -> Unit) {
    Button(onClick = onClick, shapes = ButtonDefaults.shapes(), modifier = Modifier.fillMaxWidth().height(56.dp)) {
        Icon(Icons.Rounded.CleaningServices, null, Modifier.size(22.dp))
        Spacer(Modifier.width(10.dp))
        Text("Освободить место", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** Карточка памяти: сколько свободно, полоса по разделам и подписи к ней. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StorageCard(vm: ExplorerViewModel) {
    val cs = MaterialTheme.colorScheme
    val known = kindOrder.map { k -> Triple(k.label, vm.media[k]?.bytes ?: 0L, k.accent().first) }
    val other = (vm.usedBytes - known.sumOf { it.second }).coerceAtLeast(0)
    val parts = (known + Triple("Другое", other, cs.onSurfaceVariant.copy(alpha = 0.55f))).filter { it.second > 0 }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(cs.surfaceContainerHigh).padding(20.dp)) {
        Text("Свободно", fontSize = 15.sp, color = cs.onSurfaceVariant)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                if (vm.totalBytes > 0) formatGbWhole((vm.totalBytes - vm.usedBytes).coerceAtLeast(0)) else " ",
                fontSize = 44.sp, lineHeight = 52.sp, fontWeight = FontWeight.Bold, color = cs.onSurface, maxLines = 1,
            )
            if (vm.totalBytes > 0) {
                Text("из ${formatGbWhole(vm.totalBytes)}", fontSize = 17.sp, color = cs.onSurfaceVariant, modifier = Modifier.padding(start = 8.dp, bottom = 8.dp))
            }
        }
        Spacer(Modifier.height(14.dp))
        SegmentBar(parts.map { it.second to it.third }, vm.totalBytes)
        Spacer(Modifier.height(14.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            parts.forEach { (label, bytes, color) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(color))
                    Spacer(Modifier.width(6.dp))
                    Text(label, fontSize = 14.sp, color = cs.onSurface)
                    Spacer(Modifier.width(5.dp))
                    Text(formatSize(bytes), fontSize = 14.sp, color = cs.onSurfaceVariant)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun RamCard(vm: ExplorerViewModel) {
    val cs = MaterialTheme.colorScheme
    val target = if (vm.ramTotal > 0) (vm.ramUsed.toFloat() / vm.ramTotal).coerceIn(0f, 1f) else 0f
    val fraction by animateFloatAsState(target, tween(900), label = "ram")
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(cs.surfaceContainerHigh).padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Оперативная", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = cs.onSurface, modifier = Modifier.weight(1f))
            if (vm.ramTotal > 0) Text("${formatSize(vm.ramUsed)} из ${formatSize(vm.ramTotal)}", fontSize = 15.sp, color = cs.onSurfaceVariant)
        }
        Spacer(Modifier.height(14.dp))
        LinearWavyProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth(), color = cs.tertiary, trackColor = cs.onSurface.copy(alpha = 0.12f))
    }
}

/** Полоса из сегментов с зазорами и скруглёнными краями. */
@Composable
private fun SegmentBar(parts: List<Pair<Long, Color>>, total: Long) {
    val cs = MaterialTheme.colorScheme
    val rest = (total - parts.sumOf { it.first }).coerceAtLeast(0)
    Row(Modifier.fillMaxWidth().height(20.dp).clip(RoundedCornerShape(10.dp)), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        parts.forEach { (v, c) ->
            // слишком узкие сегменты расширяем до читаемого минимума
            Box(Modifier.weight(max(v.toFloat(), total * 0.015f).coerceAtLeast(1f)).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(c))
        }
        if (rest > 0 || parts.isEmpty()) {
            Box(Modifier.weight(max(rest.toFloat(), 1f)).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(cs.onSurface.copy(alpha = 0.12f)))
        }
    }
}

// ======================= Навигация: вкладки (телефон) и боковое меню (планшет) =======================

private class NavTab(val label: String, val icon: ImageVector)

private val navTabs = listOf(
    NavTab("Обзор", Icons.Rounded.SpaceDashboard),
    NavTab("Недавние", Icons.Rounded.History),
    NavTab("Память", Icons.Rounded.PieChart),
)

/** Плавающие вкладки и отдельная круглая кнопка поиска. Подсветка вкладки едет вслед за свайпом страницы. */
@Composable
fun HomeTabBar(vm: ExplorerViewModel, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val density = LocalDensity.current
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        BoxWithConstraints(
            Modifier.weight(1f).height(64.dp).shadow(8.dp, CircleShape).clip(CircleShape).background(cs.surfaceContainerHigh).padding(4.dp),
        ) {
            val slot = maxWidth / navTabs.size
            val p = vm.homePos.coerceIn(0f, (navTabs.size - 1).toFloat())
            // между вкладками подсветка чуть вытягивается
            val extra = slot * (abs(p - Math.round(p)) * 0.4f)
            val x = slot * p - extra / 2
            Box(
                Modifier.offset { IntOffset(with(density) { x.roundToPx() }, 0) }
                    .width(slot + extra).fillMaxHeight().clip(CircleShape).background(cs.secondaryContainer)
            )
            Row(Modifier.fillMaxSize()) {
                navTabs.forEachIndexed { i, t ->
                    val on = Math.round(p) == i
                    val fg by animateColorAsState(if (on) cs.onSecondaryContainer else cs.onSurfaceVariant, tween(200), label = "navFg")
                    Column(
                        Modifier.weight(1f).fillMaxHeight().clip(CircleShape)
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { vm.openHomeTab(i) },
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(t.icon, null, Modifier.size(24.dp), tint = fg)
                        Text(t.label, fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold, color = fg, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
        RoundButton(
            Icons.Rounded.Search, "Поиск", 64.dp, bg = cs.primaryContainer, fg = cs.onPrimaryContainer,
            modifier = Modifier.shadow(8.dp, CircleShape),
        ) { vm.searchEverywhere() }
    }
}

/**
 * Боковое меню планшета: плавающая панель, как в Finder — поиск, вкладки, места, медиа, избранное
 * и мини-плеер внизу ([mini]). Видна на всех экранах, скрывается кнопкой.
 */
@Composable
fun SideMenu(vm: ExplorerViewModel, mini: @Composable () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val route = vm.route
    val tab = when (route) {
        Route.Home -> Math.round(vm.homePos.coerceIn(0f, 2f))
        Route.Clean -> TAB_STORAGE
        else -> -1
    }
    // папка, открытая сейчас: подсвечивается самое точное из мест
    val dir = if (route == Route.Files && vm.virtualTitle == null) vm.dir.path else null
    fun inside(root: File) = dir != null && (dir == root.path || dir.startsWith(root.path + File.separator))
    val bookmark = vm.bookmarks.filter { inside(File(it)) }.maxByOrNull { it.length }
    val inDownloads = bookmark == null && inside(vm.downloadsDir)
    val storage = if (bookmark == null && !inDownloads) vm.roots.firstOrNull { inside(it.file) } else null
    val libKind = (route as? Route.Library)?.kind ?: vm.virtualKind.takeIf { route == Route.Files && vm.virtualTitle != null }

    Column(
        Modifier.fillMaxHeight().width(292.dp).statusBarsPadding().navigationBarsPadding()
            .padding(start = 12.dp, top = 8.dp, bottom = 12.dp)
            .clip(RoundedCornerShape(28.dp)).background(cs.surfaceContainer).padding(12.dp),
    ) {
        Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Файлы", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = cs.onSurface, modifier = Modifier.weight(1f).padding(start = 8.dp))
            RoundButton(Icons.Rounded.ChevronLeft, "Скрыть меню", 40.dp) { vm.toggleSidebar() }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.fillMaxWidth().height(44.dp).clip(CircleShape).background(cs.surfaceContainerHighest)
                .clickable { vm.searchEverywhere() }.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Search, null, Modifier.size(22.dp), tint = cs.onSurfaceVariant)
            Spacer(Modifier.width(10.dp))
            Text("Поиск", fontSize = 16.sp, color = cs.onSurfaceVariant)
        }
        Column(Modifier.weight(1f).padding(top = 10.dp).clip(RoundedCornerShape(16.dp)).verticalScroll(rememberScrollState())) {
            navTabs.forEachIndexed { i, t -> SideItem(t.icon, t.label, tab == i) { vm.openHomeTab(i) } }
            SideLabel("Места")
            vm.roots.forEachIndexed { i, r ->
                SideItem(if (i == 0) Icons.Rounded.PhoneAndroid else Icons.Rounded.SdStorage, if (i == 0) "Основная память" else r.name, storage == r) { vm.navigate(r.file) }
            }
            SideItem(Icons.Rounded.Download, "Загрузки", inDownloads) { vm.openShortcut(vm.downloadsDir) }
            SideItem(Icons.Rounded.Android, "Программы", route == Route.Apps) { vm.openApps() }
            SideItem(Icons.Rounded.Memory, "Система", dir != null && bookmark == null && !inDownloads && storage == null) { vm.navigate(File("/")) }
            SideLabel("Медиа")
            kindOrder.forEach { k -> SideItem(k.icon(), k.label, libKind == k) { vm.openLibrary(k) } }
            if (vm.bookmarks.isNotEmpty()) {
                SideLabel("Избранное")
                vm.bookmarks.forEach { path ->
                    val f = File(path)
                    SideItem(Icons.Rounded.Star, f.name.ifEmpty { path }, bookmark == path) { vm.openShortcut(f) }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        mini()
    }
}

@Composable
private fun SideLabel(text: String) {
    Text(
        text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 14.dp, top = 16.dp, bottom = 4.dp),
    )
}

@Composable
private fun SideItem(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val bg by animateColorAsState(if (selected) cs.secondaryContainer else Color.Transparent, tween(220), label = "sideBg")
    val fg by animateColorAsState(if (selected) cs.onSecondaryContainer else cs.onSurface, tween(220), label = "sideFg")
    Row(
        Modifier.fillMaxWidth().height(44.dp).clip(CircleShape).background(bg).clickable(onClick = onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = if (selected) fg else cs.primary)
        Spacer(Modifier.width(14.dp))
        Text(label, fontSize = 16.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Язычок у левого края, когда боковое меню скрыто. */
@Composable
fun SideMenuHandle(vm: ExplorerViewModel, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    Box(
        modifier.width(24.dp).height(72.dp)
            .clip(RoundedCornerShape(topEnd = 18.dp, bottomEnd = 18.dp)).background(cs.secondaryContainer)
            .clickable { vm.toggleSidebar() }.semantics { contentDescription = "Показать меню" },
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.Rounded.ChevronRight, null, tint = cs.onSecondaryContainer) }
}
