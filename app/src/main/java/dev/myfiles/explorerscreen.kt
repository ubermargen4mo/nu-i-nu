package dev.myfiles

import android.content.Context
import android.widget.Toast
import android.os.Environment
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.foundation.border
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.runtime.produceState
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.draw.shadow
import androidx.compose.material3.LoadingIndicator
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.LocalIndication
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Image
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import coil.compose.AsyncImage
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import java.io.File

internal sealed interface Dlg {
    data object NewFolder : Dlg
    data class Rename(val item: FileItem) : Dlg
    data object Delete : Dlg
    data object EmptyTrash : Dlg
    data object Sort : Dlg
    data object Settings : Dlg
    data class Properties(val file: File) : Dlg
    data class Apk(val file: File) : Dlg
    data class OpenWith(val file: File) : Dlg
    data class Compress(val initialName: String) : Dlg
}

// ======================= Экран =======================

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExplorerScreen(vm: ExplorerViewModel) {
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    var dialog by remember { mutableStateOf<Dlg?>(null) }

    LifecycleResumeEffect(Unit) {
        vm.refresh()
        vm.loadStats()
        onPauseOrDispose { }
    }

    LaunchedEffect(Unit) {
        snapshotFlow { vm.message }.filterNotNull().collect { m ->
            vm.consumeMessage()
            snackbar.showSnackbar(m)
        }
    }

    val selecting = vm.selected.isNotEmpty()
    val searching = vm.searchQuery != null

    val pick = vm.pick
    val onItemClick: (FileItem) -> Unit = { item -> openOrToggle(context, vm, item) { dialog = it } }
    val onItemLong: (FileItem) -> Unit = { item -> longPress(vm, item) }

    run {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbar) },
            topBar = {
                when {
                    // при выборе для другого приложения нужны обычная шапка и «назад»: счётчик — в нижней панели
                    selecting && pick == null -> SelectionBar(vm)
                    searching -> SearchBar(vm)
                    else -> NormalBar(
                        vm,
                        onEmptyTrash = { dialog = Dlg.EmptyTrash },
                        onNewFolder = { dialog = Dlg.NewFolder },
                        onSort = { dialog = Dlg.Sort },
                        onSettings = { dialog = Dlg.Settings },
                    )
                }
            },
            bottomBar = {
                if (pick != null && pick.tree) {
                    if (vm.virtualTitle == null && vm.route == Route.Files) {
                        Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp), contentAlignment = Alignment.Center) {
                            ExtendedFloatingActionButton(
                                text = { Text("Выбрать эту папку") },
                                icon = { Icon(Icons.Rounded.Check, contentDescription = null) },
                                onClick = { (context as? MainActivity)?.finishTree(vm.dir) },
                                shape = RoundedCornerShape(20.dp),
                            )
                        }
                    }
                } else if (selecting && pick == null) {
                    SelectionActions(vm) { dialog = it }
                }
            },
            floatingActionButton = {
                if (vm.clipboard.isNotEmpty() && !selecting && pick == null && !vm.inCollection) {
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SmallFloatingActionButton(onClick = { vm.clearClipboard() }, shape = RoundedCornerShape(16.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = "Отмена")
                        }
                        ExtendedFloatingActionButton(
                            text = { Text("Вставить (${vm.clipboard.size})") },
                            icon = { Icon(Icons.Rounded.ContentPaste, contentDescription = null) },
                            onClick = { vm.paste() },
                            shape = RoundedCornerShape(20.dp),
                        )
                    }
                }
            },
        ) { padding ->
            Column(Modifier.padding(padding).fillMaxSize()) {
                if (pick != null) {
                    Text(
                        if (pick.tree) "Откройте нужную папку и нажмите «Выбрать эту папку»" else if (pick.multiple) "Отметьте нужные файлы, можно в разных папках" else "Выберите файл",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 20.dp, top = 4.dp, end = 20.dp, bottom = 2.dp),
                    )
                }
                if (!searching && vm.virtualTitle == null && vm.dir.path != vm.trashDir.path) Breadcrumb(vm)

                val list = vm.visibleItems
                var pulling by remember { mutableStateOf(false) }
                LaunchedEffect(vm.loading) { if (!vm.loading) pulling = false }
                PullToRefreshBox(
                    isRefreshing = pulling && vm.loading,
                    onRefresh = { pulling = true; vm.refresh() },
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                ) {
                    when {
                        list.isEmpty() && (vm.loading || vm.searching) ->
                            LoadingIndicator(Modifier.align(Alignment.Center))
                        list.isEmpty() -> EmptyState(
                            if (searching && !vm.searchQuery.isNullOrBlank()) "Ничего не найдено" else "Папка пуста"
                        )
                        vm.grid || vm.forceGrid -> LazyVerticalGrid(
                            columns = GridCells.Adaptive(if (vm.forceGrid) 136.dp else 104.dp),
                            contentPadding = PaddingValues(if (vm.forceGrid) 4.dp else 8.dp, 4.dp, if (vm.forceGrid) 4.dp else 8.dp, 96.dp),
                            horizontalArrangement = Arrangement.spacedBy(if (vm.forceGrid) 2.dp else 4.dp),
                            verticalArrangement = Arrangement.spacedBy(if (vm.forceGrid) 2.dp else 4.dp),
                        ) {
                            gridItems(list, key = { it.path }) { item ->
                                FileCell(
                                    item = item,
                                    big = vm.forceGrid,
                                    selected = item.path in vm.selected,
                                    onClick = { onItemClick(item) },
                                    onLongClick = { onItemLong(item) },
                                )
                            }
                        }
                        else -> LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
                            items(list, key = { it.path }) { item ->
                                FileRow(
                                    item = item,
                                    selected = item.path in vm.selected,
                                    showParent = searching || vm.virtualTitle != null,
                                    checkable = pick == null || (pick.multiple && !item.isDir),
                                    onClick = { onItemClick(item) },
                                    onLongClick = { onItemLong(item) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (vm.accessPrompt) {
        AlertDialog(
            onDismissRequest = { vm.dismissAccessPrompt() },
            title = { Text("Нужен доступ") },
            text = {
                Text(
                    "Android не даёт обычным приложениям читать папки Android/data и Android/obb. " +
                        "Чтобы увидеть и изменять их содержимое, предоставьте приложению root-доступ " +
                        "(Magisk, KernelSU или аналог). Режим можно отключить в настройках."
                )
            },
            confirmButton = {
                TextButton(onClick = { vm.enableRoot() }, enabled = !vm.rootBusy) { Text("Дать root-доступ") }
            },
            dismissButton = { TextButton(onClick = { vm.dismissAccessPrompt() }) { Text("Не сейчас") } },
        )
    }

    FileDialogs(vm, dialog) { dialog = it }
}

// ======================= Общее для папок и «Недавних» на главной =======================

/** Нажатие на файл или папку: выбор для другого приложения, отметка в режиме выделения или открытие. */
internal fun openOrToggle(context: Context, vm: ExplorerViewModel, item: FileItem, show: (Dlg?) -> Unit) {
    val pick = vm.pick
    // у подборки на главной сортировки нет: для листания соседних файлов берём «сначала новые»
    val home = vm.route == Route.Home
    val sort = if (home) SortBy.DATE else vm.sortBy
    val asc = if (home) false else vm.ascending
    when {
        pick != null && item.isDir -> vm.navigate(item.file)
        pick != null && pick.tree -> Unit
        pick != null && pick.multiple -> vm.toggleSelect(item.path)
        pick != null -> (context as? MainActivity)?.finishPick(listOf(item.file))
        vm.selected.isNotEmpty() -> vm.toggleSelect(item.path)
        item.isDir -> vm.navigate(item.file)
        item.kind == Kind.APK -> show(Dlg.Apk(item.file))
        !Root.use(item.file) && !Viewers.hasInternalFile(context, item.file) && OpenWith.saved(context, item.file) == null ->
            show(Dlg.OpenWith(item.file))
        else -> Viewers.open(context, item.file, sort, asc, vm.showHidden)
    }
}

/** Долгое нажатие: начать или продолжить выделение. */
internal fun longPress(vm: ExplorerViewModel, item: FileItem) {
    val pick = vm.pick
    if (pick == null || (pick.multiple && !item.isDir)) vm.toggleSelect(item.path)
}

/** Панель действий над выделенными файлами. */
@Composable
internal fun SelectionActions(vm: ExplorerViewModel, show: (Dlg?) -> Unit) {
    val context = LocalContext.current
    SelectionToolbar(
        vm,
        onRename = {
            vm.visibleItems.firstOrNull { it.path in vm.selected }?.let { show(Dlg.Rename(it)) }
        },
        onDelete = { show(Dlg.Delete) },
        onShare = {
            val files = vm.selectedFiles().filter { it.isFile }
            if (files.isEmpty()) Toast.makeText(context, "Папками поделиться нельзя, выберите файлы", Toast.LENGTH_SHORT).show()
            else FileOps.shareFiles(context, files)
        },
        onCompress = {
            val sel = vm.selectedFiles()
            val initial = if (sel.size == 1) sel[0].nameWithoutExtension.ifEmpty { sel[0].name }
            else if (vm.inCollection) "archive"
            else vm.dir.name.ifEmpty { "archive" }
            show(Dlg.Compress(initial))
        },
        onProperties = {
            vm.selectedFiles().firstOrNull()?.let { show(Dlg.Properties(it)) }
        },
        onOpenWith = {
            vm.selectedFiles().firstOrNull()?.takeIf { it.isFile }?.let { f -> vm.clearSelection(); show(Dlg.OpenWith(f)) }
        },
        onBrowse = vm.selectedFiles().singleOrNull()
            ?.takeIf { it.isFile && Kind.fromName(it.name) == Kind.ARCHIVE }
            ?.let { f -> { vm.clearSelection(); Viewers.open(context, f, vm.sortBy, vm.ascending, vm.showHidden, browseArchive = true) } },
    )
}

/** Нижняя панель выбора нескольких файлов для другого приложения: сбросить, отдать, отметить всё. */
@Composable
internal fun PickBar(vm: ExplorerViewModel, modifier: Modifier = Modifier, onDone: () -> Unit) {
    Row(
        modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = { vm.clearSelection() }) { Icon(Icons.Rounded.Close, contentDescription = "Снять выделение") }
        Button(onClick = onDone, modifier = Modifier.height(52.dp)) {
            Icon(Icons.Rounded.Check, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Выбрать (${vm.selected.size})")
        }
        if (vm.route == Route.Files) {
            IconButton(onClick = { vm.selectAll() }) { Icon(Icons.Rounded.SelectAll, contentDescription = "Выбрать всё") }
        } else Spacer(Modifier.size(48.dp))
    }
}

/** Диалоги действий над файлами. */
@Composable
internal fun FileDialogs(vm: ExplorerViewModel, dialog: Dlg?, show: (Dlg?) -> Unit) {
    val context = LocalContext.current
    when (val d = dialog) {
        null -> Unit
        Dlg.NewFolder -> TextInputDialog(
            title = "Новая папка", initial = "", confirm = "Создать",
            onDismiss = { show(null) },
            onConfirm = { vm.makeFolder(it); show(null) },
        )
        is Dlg.Rename -> TextInputDialog(
            title = "Переименовать", initial = d.item.name, confirm = "OK",
            onDismiss = { show(null) },
            onConfirm = { vm.rename(d.item, it); show(null) },
        )
        Dlg.Delete -> AlertDialog(
            onDismissRequest = { show(null) },
            title = { Text("Удалить выбранное (${vm.selected.size})?") },
            text = { Text("Файлы будут удалены без возможности восстановления.") },
            confirmButton = {
                TextButton(onClick = { vm.deleteSelected(permanent = true); show(null) }) { Text("Удалить") }
            },
            dismissButton = { TextButton(onClick = { show(null) }) { Text("Отмена") } },
        )
        Dlg.EmptyTrash -> AlertDialog(
            onDismissRequest = { show(null) },
            title = { Text("Очистить корзину?") },
            text = { Text("Все файлы в корзине будут удалены без возможности восстановления.") },
            confirmButton = { TextButton(onClick = { vm.emptyTrash(); show(null) }) { Text("Очистить") } },
            dismissButton = { TextButton(onClick = { show(null) }) { Text("Отмена") } },
        )
        Dlg.Sort -> SortDialog(vm) { show(null) }
        Dlg.Settings -> SettingsDialog { show(null) }
        is Dlg.Properties -> PropertiesDialog(d.file) { show(null) }
        is Dlg.OpenWith -> {
            OpenWithDialog(
                d.file,
                builtIn = if (Viewers.hasInternalFile(context, d.file)) {
                    { Viewers.open(context, d.file, vm.sortBy, vm.ascending, vm.showHidden) }
                } else null,
                onDismiss = { show(null) },
            )
        }
        is Dlg.Apk -> ApkDialog(d.file, onInstall = { FileOps.installApk(context, d.file); show(null) }, onDismiss = { show(null) })
        is Dlg.Compress -> CompressDialog(
            initialName = d.initialName,
            onConfirm = { name, password -> vm.compressSelected(name, password); show(null) },
            onDismiss = { show(null) },
        )
    }
}

// ======================= Верхние панели =======================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NormalBar(
    vm: ExplorerViewModel,
    onEmptyTrash: () -> Unit,
    onNewFolder: () -> Unit,
    onSort: () -> Unit,
    onSettings: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    TopAppBar(
        title = {
            Text(vm.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        navigationIcon = {
            IconButton(onClick = { vm.back() }) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Назад")
            }
        },
        actions = {
            if (vm.virtualTitle == null) {
                IconButton(onClick = { vm.startSearch() }) { Icon(Icons.Rounded.Search, contentDescription = "Поиск") }
            }
            IconButton(onClick = { vm.toggleGrid() }) {
                Icon(
                    if (vm.grid) Icons.Rounded.ViewList else Icons.Rounded.GridView,
                    contentDescription = "Вид",
                )
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "Ещё")
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    if (vm.inTrash) {
                        DropdownMenuItem(
                            text = { Text("Очистить корзину") },
                            leadingIcon = { Icon(Icons.Rounded.DeleteForever, null) },
                            onClick = { menuOpen = false; onEmptyTrash() },
                        )
                    } else if (vm.virtualTitle == null) DropdownMenuItem(
                        text = { Text("Новая папка") },
                        leadingIcon = { Icon(Icons.Rounded.CreateNewFolder, null) },
                        onClick = { menuOpen = false; onNewFolder() },
                    )
                    DropdownMenuItem(
                        text = { Text("Сортировка") },
                        onClick = { menuOpen = false; onSort() },
                    )
                    DropdownMenuItem(
                        text = { Text("Настройки просмотрщиков") },
                        onClick = { menuOpen = false; onSettings() },
                    )
                    DropdownMenuItem(
                        text = { Text("Скрытые файлы") },
                        leadingIcon = { Checkbox(checked = vm.showHidden, onCheckedChange = null) },
                        onClick = { vm.toggleHidden() },
                    )
                    if (vm.virtualTitle == null && !vm.inTrash) DropdownMenuItem(
                        text = { Text(if (vm.isBookmarked) "Убрать из закладок" else "В закладки") },
                        leadingIcon = {
                            Icon(if (vm.isBookmarked) Icons.Rounded.Star else Icons.Rounded.StarBorder, null)
                        },
                        onClick = { menuOpen = false; vm.toggleBookmark() },
                    )
                    DropdownMenuItem(
                        text = { Text("Обновить") },
                        leadingIcon = { Icon(Icons.Rounded.Refresh, null) },
                        onClick = { menuOpen = false; vm.refresh() },
                    )
                }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SelectionBar(vm: ExplorerViewModel) {
    TopAppBar(
        title = { Text("Выбрано: ${vm.selected.size}") },
        navigationIcon = {
            IconButton(onClick = { vm.clearSelection() }) { Icon(Icons.Rounded.Close, contentDescription = "Снять выделение") }
        },
        actions = {
            IconButton(onClick = { vm.selectAll() }) { Icon(Icons.Rounded.SelectAll, contentDescription = "Выбрать всё") }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    )
}

/** Плавающая панель действий (M3E): капсула над нижним краем с действиями над выбранным. */
@Composable
private fun SelectionToolbar(
    vm: ExplorerViewModel,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onShare: () -> Unit,
    onCompress: () -> Unit,
    onProperties: () -> Unit,
    onOpenWith: () -> Unit,
    onBrowse: (() -> Unit)? = null,
) {
    val cs = MaterialTheme.colorScheme
    var more by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 12.dp), contentAlignment = Alignment.Center) {
        Row(
            Modifier
                .shadow(6.dp, RoundedCornerShape(32.dp))
                .clip(RoundedCornerShape(32.dp))
                .background(cs.surfaceContainerHigh)
                .padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (vm.inTrash) {
                ToolbarButton(Icons.Rounded.Restore, "Восстановить") { vm.restoreSelected() }
                ToolbarButton(Icons.Rounded.DeleteForever, "Удалить навсегда", onClick = onDelete)
                return@Row
            }
            ToolbarButton(Icons.Rounded.ContentCopy, "Копировать") { vm.copySelected(cut = false) }
            ToolbarButton(Icons.Rounded.ContentCut, "Вырезать") { vm.copySelected(cut = true) }
            ToolbarButton(Icons.Rounded.Delete, "Удалить", onClick = onDelete)
            ToolbarButton(Icons.Rounded.Share, "Поделиться", onClick = onShare)
            if (onBrowse != null) ToolbarButton(Icons.Rounded.FolderOpen, "Просмотр архива", onClick = onBrowse)
            Box {
                ToolbarButton(Icons.Rounded.MoreVert, "Ещё") { more = true }
                DropdownMenu(expanded = more, onDismissRequest = { more = false }) {
                    if (vm.selected.size == 1) {
                        DropdownMenuItem(
                            text = { Text("Переименовать") },
                            leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                            onClick = { more = false; onRename() },
                        )
                        DropdownMenuItem(
                            text = { Text("Открыть в приложении…") },
                            leadingIcon = { Icon(Icons.Rounded.OpenInNew, null) },
                            onClick = { more = false; onOpenWith() },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Сжать в ZIP…") },
                        leadingIcon = { Icon(Icons.Rounded.FolderZip, null) },
                        onClick = { more = false; onCompress() },
                    )
                    if (vm.selected.size == 1) {
                        DropdownMenuItem(
                            text = { Text("Свойства") },
                            onClick = { more = false; onProperties() },
                        )
                    }
                }
            }
        }
    }
}

/** Кнопка панели: круглая, при нажатии «сжимается» в скруглённый квадрат. */
@Composable
private fun ToolbarButton(icon: ImageVector, desc: String, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val r by animateDpAsState(if (pressed) 14.dp else 24.dp, spring(0.55f, 520f), label = "tb")
    Box(
        Modifier.size(48.dp).clip(RoundedCornerShape(r)).clickable(interactionSource = src, indication = LocalIndication.current, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, desc, tint = MaterialTheme.colorScheme.onSurface)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchBar(vm: ExplorerViewModel) {
    val focus = remember { FocusRequester() }
    TopAppBar(
        title = {
            TextField(
                value = vm.searchQuery ?: "",
                onValueChange = { vm.updateQuery(it) },
                singleLine = true,
                placeholder = { Text("Поиск в «${vm.dir.name.ifEmpty { "/" }}»") },
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        },
        navigationIcon = {
            IconButton(onClick = { vm.closeSearch() }) { Icon(Icons.Rounded.Close, contentDescription = "Закрыть поиск") }
        },
        actions = {
            if (vm.searching) {
                CircularProgressIndicator(Modifier.padding(end = 16.dp).size(20.dp), strokeWidth = 2.dp)
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
    )
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
}

// ======================= Хлебные крошки =======================

@Composable
private fun Breadcrumb(vm: ExplorerViewModel) {
    val shortcut = vm.shortcutRoot
    val root = if (shortcut != null) StorageRoot(shortcut.name, shortcut) else vm.crumbRoot()
    val segments = remember(vm.dir, root) {
        runCatching {
            val rel = vm.dir.relativeTo(root.file).path
            if (rel.isEmpty()) emptyList() else rel.split(File.separatorChar)
        }.getOrDefault(emptyList())
    }
    val scroll = rememberScrollState()
    LaunchedEffect(vm.dir) { scroll.scrollTo(scroll.maxValue) }
    val cs = MaterialTheme.colorScheme
    val chev = @Composable {
        Icon(Icons.Rounded.ChevronRight, null, modifier = Modifier.size(18.dp), tint = cs.onSurfaceVariant)
    }

    Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 12.dp, top = 2.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).horizontalScroll(scroll), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { vm.goHome() }, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Rounded.Home, contentDescription = "Главный экран", tint = cs.onSurface)
            }
            chev()
            IconButton(onClick = { vm.navigate(root.file) }, modifier = Modifier.size(40.dp)) {
                Icon(
                    when {
                        shortcut != null -> if (shortcut.path == vm.downloadsDir.path) Icons.Rounded.Download else Icons.Rounded.Star
                        root.file.path == "/" -> Icons.Rounded.Memory
                        root.file == vm.roots.first().file -> Icons.Rounded.PhoneAndroid
                        else -> Icons.Rounded.SdStorage
                    },
                    contentDescription = root.name,
                    tint = if (segments.isEmpty()) cs.primary else cs.onSurface,
                )
            }
            var acc = root.file
            segments.forEachIndexed { i, seg ->
                acc = File(acc, seg)
                val target = acc
                chev()
                Crumb(seg, last = i == segments.lastIndex) { vm.navigate(target) }
            }
        }
        if (vm.totalBytes > 0) {
            Row(
                Modifier
                    .padding(start = 8.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .border(1.dp, cs.outline, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.PieChart, null, Modifier.size(18.dp), tint = cs.onSurface)
                Spacer(Modifier.width(6.dp))
                Text("${vm.storagePercent}%", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun Crumb(text: String, last: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = if (last) cs.primary else cs.onSurfaceVariant,
        maxLines = 1,
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 8.dp),
    )
}

// ======================= Элементы списка =======================

internal fun kindColor(kind: Kind, fallback: Color): Color = when (kind) {
    Kind.FOLDER -> Color(0xFFF5B83D)
    Kind.IMAGE -> Color(0xFF34D399)
    Kind.VIDEO -> Color(0xFFF472B6)
    Kind.AUDIO -> Color(0xFFA78BFA)
    Kind.ARCHIVE -> Color(0xFFFB923C)
    Kind.TEXT -> Color(0xFF60A5FA)
    Kind.APK -> Color(0xFF4ADE80)
    Kind.PDF -> Color(0xFFF87171)
    Kind.OTHER -> fallback
}

internal fun kindIcon(kind: Kind): ImageVector = when (kind) {
    Kind.FOLDER -> Icons.Rounded.Folder
    Kind.IMAGE -> Icons.Rounded.Image
    Kind.VIDEO -> Icons.Rounded.Movie
    Kind.AUDIO -> Icons.Rounded.MusicNote
    Kind.ARCHIVE -> Icons.Rounded.FolderZip
    Kind.TEXT -> Icons.Rounded.Description
    Kind.APK -> Icons.Rounded.Android
    Kind.PDF -> Icons.Rounded.PictureAsPdf
    Kind.OTHER -> Icons.Rounded.InsertDriveFile
}

private fun folderIcon(name: String): ImageVector = when (name.lowercase()) {
    "dcim", "camera" -> Icons.Rounded.CameraAlt
    "download", "downloads" -> Icons.Rounded.Download
    "pictures", "screenshots" -> Icons.Rounded.Image
    "movies", "dcim_video" -> Icons.Rounded.Movie
    "music" -> Icons.Rounded.MusicNote
    "documents" -> Icons.Rounded.Description
    else -> Icons.Rounded.Folder
}

private fun folderInner(name: String): ImageVector? = when (name.lowercase()) {
    "dcim", "camera" -> Icons.Rounded.CameraAlt
    "download", "downloads" -> Icons.Rounded.Download
    "pictures", "screenshots" -> Icons.Rounded.Image
    "movies" -> Icons.Rounded.Movie
    "music" -> Icons.Rounded.MusicNote
    "documents" -> Icons.Rounded.Description
    else -> null
}

@Composable
internal fun FileIcon(item: FileItem, selected: Boolean, modifier: Modifier, iconSize: Dp = 26.dp) {
    val cs = MaterialTheme.colorScheme
    val color = kindColor(item.kind, cs.onSurfaceVariant)
    val context = LocalContext.current
    if (item.isDir && !selected) {
        // Непустая папка рисуется «с бумагами», пустая — гладкая
        val filled by produceState(false, item.path) {
            value = withContext(Dispatchers.IO) {
                if (Root.use(item.file)) (Root.cachedCount(item.path) ?: 0) > 0
                else runCatching {
                    java.nio.file.Files.newDirectoryStream(item.file.toPath()).use { it.iterator().hasNext() }
                }.getOrDefault(false)
            }
        }
        Box(modifier, contentAlignment = Alignment.Center) {
            if (filled) {
                Canvas(Modifier.fillMaxSize()) {
                    val w = size.width
                    val r = CornerRadius(w * 0.035f)
                    drawRoundRect(Color(0xFFD9D9D9), Offset(w * 0.42f, w * 0.15f), Size(w * 0.46f, w * 0.40f), r)
                    drawRoundRect(Color(0xFFF4F4F4), Offset(w * 0.47f, w * 0.10f), Size(w * 0.42f, w * 0.40f), r)
                }
            }
            Icon(Icons.Rounded.Folder, null, Modifier.fillMaxSize(), tint = color)
            val appIcon by produceState<ImageBitmap?>(null, item.path) {
                value = AppIcons.forFolder(context, item.file)
            }
            val inner = folderInner(item.name)
            if (appIcon != null) {
                Image(
                    appIcon!!, null,
                    Modifier.fillMaxSize(0.46f).padding(top = 3.dp).clip(RoundedCornerShape(4.dp)),
                )
            } else if (inner != null) {
                Icon(inner, null, Modifier.fillMaxSize(0.34f).padding(top = 4.dp), tint = Color(0xFF8A6100))
            }
        }
        return
    }
    if (!selected && !item.isDir) {
        when (item.kind) {
            // APK — просто значок приложения, без фона; пока читается или если не вышло — обычная иконка
            Kind.APK -> {
                val art by produceState<ImageBitmap?>(null, item.path, item.modified) { value = AppIcons.forApk(context, item.file) }
                val img = art
                if (img != null) {
                    Image(img, null, modifier, contentScale = ContentScale.Fit)
                    return
                }
            }
            Kind.IMAGE, Kind.VIDEO, Kind.AUDIO -> {}
            else -> {
                // документы, архивы, код и прочее: значок по расширению
                // документы, архивы, код и прочее: значок по расширению (для неизвестных — общий значок файла)
                FileBadgeIcon(badgeOrGeneric(item.ext), modifier)
                return
            }
        }
    }
    Box(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) cs.primary else color.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
    ) {
        when {
            selected -> Icon(Icons.Rounded.Check, null, Modifier.size(iconSize), tint = cs.onPrimary)
            item.kind == Kind.IMAGE -> AsyncImage(
                model = item.file,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            item.kind == Kind.VIDEO -> AsyncImage(
                model = item.file,
                imageLoader = Loaders.video(LocalContext.current),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            item.isDir -> Icon(folderIcon(item.name), null, Modifier.size(iconSize), tint = color)
            item.kind == Kind.AUDIO -> {
                val art by produceState<ImageBitmap?>(null, item.path, item.modified) { value = AppIcons.forAudio(item.file) }
                val img = art
                if (img != null) Image(img, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                else Icon(kindIcon(item.kind), null, Modifier.size(iconSize), tint = color)
            }
            else -> Icon(kindIcon(item.kind), null, Modifier.size(iconSize), tint = color)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileRow(
    item: FileItem,
    selected: Boolean,
    showParent: Boolean,
    checkable: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val count by produceState<Int?>(null, item.path) {
        value = if (item.isDir) withContext(Dispatchers.IO) {
            if (Root.use(item.file)) Root.cachedCount(item.path) ?: item.file.list()?.size
            else item.file.list()?.size
        } else null
    }
    val subtitle = when {
        showParent -> item.file.parent ?: ""
        item.isDir -> count?.let { "$it ${plural(it, "объект", "объекта", "объектов")}" } ?: ""
        else -> "${formatSize(item.size)} · ${formatDate(item.modified)}"
    }
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val corner by animateDpAsState(if (pressed) 12.dp else if (selected) 28.dp else 20.dp, spring(0.6f, 500f), label = "rowCorner")
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(corner))
            .background(if (selected) cs.primaryContainer else Color.Transparent)
            .combinedClickable(interactionSource = src, indication = LocalIndication.current, onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FileIcon(item, selected, Modifier.size(48.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(item.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (checkable) Checkbox(checked = selected, onCheckedChange = { onLongClick() })
    }
}

internal fun plural(n: Int, one: String, few: String, many: String): String {
    val m100 = n % 100
    val m10 = n % 10
    return when {
        m100 in 11..14 -> many
        m10 == 1 -> one
        m10 in 2..4 -> few
        else -> many
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileCell(item: FileItem, selected: Boolean, onClick: () -> Unit, onLongClick: () -> Unit, big: Boolean = false) {
    val cs = MaterialTheme.colorScheme
    Column(
        Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) cs.primaryContainer else Color.Transparent)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(if (big) 3.dp else 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (big) FileIcon(item, selected, Modifier.fillMaxWidth().aspectRatio(1f), iconSize = 40.dp)
        else FileIcon(item, selected, Modifier.size(72.dp), iconSize = 34.dp)
        Spacer(Modifier.height(if (big) 4.dp else 6.dp))
        Text(
            item.name,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun EmptyState(text: String) {
    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            Icons.Rounded.FolderOpen, null,
            Modifier.size(64.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
        )
        Spacer(Modifier.height(12.dp))
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ======================= Диалоги =======================

@Composable
private fun TextInputDialog(
    title: String,
    initial: String,
    confirm: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var text by remember {
        mutableStateOf(TextFieldValue(initial, selection = TextRange(0, initial.substringBeforeLast('.', initial).length)))
    }
    val focus = remember { FocusRequester() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(text.text) }, enabled = text.text.isNotBlank()) { Text(confirm) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
}

@Composable
private fun SortDialog(vm: ExplorerViewModel, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Сортировка") },
        text = {
            Column {
                SortBy.entries.forEach { s ->
                    Row(
                        Modifier.fillMaxWidth().clickable { vm.setSort(s, vm.ascending) }.padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = vm.sortBy == s, onClick = { vm.setSort(s, vm.ascending) })
                        Text(s.label)
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("По возрастанию", Modifier.weight(1f))
                    Switch(checked = vm.ascending, onCheckedChange = { vm.setSort(vm.sortBy, it) })
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Готово") } },
    )
}
