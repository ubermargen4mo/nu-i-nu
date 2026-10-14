package dev.myfiles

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
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SdStorage
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material3.AlertDialog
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

private sealed interface Dlg {
    data object NewFolder : Dlg
    data class Rename(val item: FileItem) : Dlg
    data object Delete : Dlg
    data object Sort : Dlg
    data object Settings : Dlg
    data class Properties(val file: File) : Dlg
    data class Compress(val initialName: String) : Dlg
}

// ======================= Экран =======================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExplorerScreen(vm: ExplorerViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val snackbar = remember { SnackbarHostState() }
    var dialog by remember { mutableStateOf<Dlg?>(null) }

    LifecycleResumeEffect(Unit) {
        vm.refresh()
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

    BackHandler(enabled = selecting || searching || !vm.atRoot) {
        when {
            selecting -> vm.clearSelection()
            searching -> vm.closeSearch()
            else -> vm.goUp()
        }
    }
    BackHandler(enabled = drawerState.isOpen) { scope.launch { drawerState.close() } }

    val onItemClick: (FileItem) -> Unit = { item ->
        when {
            selecting -> vm.toggleSelect(item.path)
            item.isDir -> vm.navigate(item.file)
            else -> Viewers.open(context, item.file, vm.sortBy, vm.ascending, vm.showHidden)
        }
    }
    val onItemLong: (FileItem) -> Unit = { item -> vm.toggleSelect(item.path) }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = !selecting,
        drawerContent = {
            DrawerContent(vm) { target ->
                scope.launch { drawerState.close() }
                vm.navigate(target)
            }
        },
    ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbar) },
            topBar = {
                when {
                    selecting -> SelectionBar(
                        vm,
                        onRename = {
                            vm.visibleItems.firstOrNull { it.path in vm.selected }?.let { dialog = Dlg.Rename(it) }
                        },
                        onDelete = { dialog = Dlg.Delete },
                        onShare = { FileOps.shareFiles(context, vm.selectedFiles().filter { it.isFile }) },
                        onCompress = {
                            val sel = vm.selectedFiles()
                            val initial = if (sel.size == 1) sel[0].nameWithoutExtension.ifEmpty { sel[0].name }
                            else vm.dir.name.ifEmpty { "archive" }
                            dialog = Dlg.Compress(initial)
                        },
                        onProperties = {
                            vm.selectedFiles().firstOrNull()?.let { dialog = Dlg.Properties(it) }
                        },
                        onOpenWith = {
                            vm.selectedFiles().firstOrNull()?.takeIf { it.isFile }?.let { FileOps.openFile(context, it) }
                        },
                    )
                    searching -> SearchBar(vm)
                    else -> NormalBar(
                        vm,
                        onMenu = { scope.launch { drawerState.open() } },
                        onNewFolder = { dialog = Dlg.NewFolder },
                        onSort = { dialog = Dlg.Sort },
                        onSettings = { dialog = Dlg.Settings },
                    )
                }
            },
            floatingActionButton = {
                if (vm.clipboard.isNotEmpty() && !selecting) {
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SmallFloatingActionButton(onClick = { vm.clearClipboard() }) {
                            Icon(Icons.Default.Close, contentDescription = "Отмена")
                        }
                        ExtendedFloatingActionButton(
                            text = { Text("Вставить (${vm.clipboard.size})") },
                            icon = { Icon(Icons.Default.ContentPaste, contentDescription = null) },
                            onClick = { vm.paste() },
                        )
                    }
                }
            },
        ) { padding ->
            Column(Modifier.padding(padding).fillMaxSize()) {
                if (!searching) Breadcrumb(vm)

                val list = vm.visibleItems
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    when {
                        list.isEmpty() && (vm.loading || vm.searching) ->
                            CircularProgressIndicator(Modifier.align(Alignment.Center))
                        list.isEmpty() -> EmptyState(
                            if (searching && !vm.searchQuery.isNullOrBlank()) "Ничего не найдено" else "Папка пуста"
                        )
                        vm.grid -> LazyVerticalGrid(
                            columns = GridCells.Adaptive(104.dp),
                            contentPadding = PaddingValues(8.dp, 4.dp, 8.dp, 96.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            gridItems(list, key = { it.path }) { item ->
                                FileCell(
                                    item = item,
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
                                    showParent = searching,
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

    when (val d = dialog) {
        null -> Unit
        Dlg.NewFolder -> TextInputDialog(
            title = "Новая папка", initial = "", confirm = "Создать",
            onDismiss = { dialog = null },
            onConfirm = { vm.makeFolder(it); dialog = null },
        )
        is Dlg.Rename -> TextInputDialog(
            title = "Переименовать", initial = d.item.name, confirm = "OK",
            onDismiss = { dialog = null },
            onConfirm = { vm.rename(d.item, it); dialog = null },
        )
        Dlg.Delete -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text("Удалить выбранное (${vm.selected.size})?") },
            text = { Text("Файлы будут удалены без возможности восстановления.") },
            confirmButton = { TextButton(onClick = { vm.deleteSelected(); dialog = null }) { Text("Удалить") } },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text("Отмена") } },
        )
        Dlg.Sort -> SortDialog(vm) { dialog = null }
        Dlg.Settings -> SettingsDialog { dialog = null }
        is Dlg.Properties -> PropertiesDialog(d.file) { dialog = null }
        is Dlg.Compress -> CompressDialog(
            initialName = d.initialName,
            onConfirm = { name, password -> vm.compressSelected(name, password); dialog = null },
            onDismiss = { dialog = null },
        )
    }
}

// ======================= Верхние панели =======================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NormalBar(
    vm: ExplorerViewModel,
    onMenu: () -> Unit,
    onNewFolder: () -> Unit,
    onSort: () -> Unit,
    onSettings: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    TopAppBar(
        title = {
            Text(
                if (vm.atRoot) vm.currentRoot().name else vm.dir.name,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        navigationIcon = {
            IconButton(onClick = onMenu) { Icon(Icons.Default.Menu, contentDescription = "Меню") }
        },
        actions = {
            IconButton(onClick = { vm.startSearch() }) { Icon(Icons.Default.Search, contentDescription = "Поиск") }
            IconButton(onClick = { vm.toggleGrid() }) {
                Icon(
                    if (vm.grid) Icons.Default.ViewList else Icons.Default.GridView,
                    contentDescription = "Вид",
                )
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "Ещё")
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("Новая папка") },
                        leadingIcon = { Icon(Icons.Default.CreateNewFolder, null) },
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
                        trailingIcon = { Checkbox(checked = vm.showHidden, onCheckedChange = null) },
                        onClick = { vm.toggleHidden() },
                    )
                    DropdownMenuItem(
                        text = { Text(if (vm.isBookmarked) "Убрать из закладок" else "В закладки") },
                        leadingIcon = {
                            Icon(if (vm.isBookmarked) Icons.Default.Star else Icons.Default.StarBorder, null)
                        },
                        onClick = { menuOpen = false; vm.toggleBookmark() },
                    )
                    DropdownMenuItem(
                        text = { Text("Обновить") },
                        leadingIcon = { Icon(Icons.Default.Refresh, null) },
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
private fun SelectionBar(
    vm: ExplorerViewModel,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onShare: () -> Unit,
    onCompress: () -> Unit,
    onProperties: () -> Unit,
    onOpenWith: () -> Unit,
) {
    var more by remember { mutableStateOf(false) }
    TopAppBar(
        title = { Text("Выбрано: ${vm.selected.size}") },
        navigationIcon = {
            IconButton(onClick = { vm.clearSelection() }) { Icon(Icons.Default.Close, contentDescription = "Снять выделение") }
        },
        actions = {
            IconButton(onClick = { vm.selectAll() }) { Icon(Icons.Default.SelectAll, contentDescription = "Выбрать всё") }
            IconButton(onClick = { vm.copySelected(cut = false) }) { Icon(Icons.Default.ContentCopy, contentDescription = "Копировать") }
            IconButton(onClick = { vm.copySelected(cut = true) }) { Icon(Icons.Default.ContentCut, contentDescription = "Вырезать") }
            IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, contentDescription = "Удалить") }
            Box {
                IconButton(onClick = { more = true }) { Icon(Icons.Default.MoreVert, contentDescription = "Ещё") }
                DropdownMenu(expanded = more, onDismissRequest = { more = false }) {
                    if (vm.selected.size == 1) {
                        DropdownMenuItem(
                            text = { Text("Переименовать") },
                            leadingIcon = { Icon(Icons.Default.Edit, null) },
                            onClick = { more = false; onRename() },
                        )
                    }
                    if (vm.selected.size == 1) {
                        DropdownMenuItem(
                            text = { Text("Открыть в приложении…") },
                            leadingIcon = { Icon(Icons.Default.OpenInNew, null) },
                            onClick = { more = false; onOpenWith() },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Сжать в ZIP…") },
                        leadingIcon = { Icon(Icons.Default.FolderZip, null) },
                        onClick = { more = false; onCompress() },
                    )
                    if (vm.selected.size == 1) {
                        DropdownMenuItem(
                            text = { Text("Свойства") },
                            onClick = { more = false; onProperties() },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Поделиться") },
                        leadingIcon = { Icon(Icons.Default.Share, null) },
                        onClick = { more = false; onShare() },
                    )
                }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    )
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
            IconButton(onClick = { vm.closeSearch() }) { Icon(Icons.Default.Close, contentDescription = "Закрыть поиск") }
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
    val root = vm.currentRoot()
    val segments = remember(vm.dir, root) {
        runCatching {
            val rel = vm.dir.relativeTo(root.file).path
            if (rel.isEmpty()) emptyList() else rel.split(File.separatorChar)
        }.getOrDefault(emptyList())
    }
    val scroll = rememberScrollState()
    LaunchedEffect(vm.dir) { scroll.scrollTo(scroll.maxValue) }

    Row(
        Modifier.fillMaxWidth().horizontalScroll(scroll).padding(horizontal = 12.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Crumb(root.name, last = segments.isEmpty()) { vm.navigate(root.file) }
        var acc = root.file
        segments.forEachIndexed { i, s ->
            acc = File(acc, s)
            val target = acc
            Icon(
                Icons.Default.ChevronRight, null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Crumb(s, last = i == segments.lastIndex) { vm.navigate(target) }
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
    Kind.FOLDER -> Icons.Default.Folder
    Kind.IMAGE -> Icons.Default.Image
    Kind.VIDEO -> Icons.Default.Movie
    Kind.AUDIO -> Icons.Default.MusicNote
    Kind.ARCHIVE -> Icons.Default.FolderZip
    Kind.TEXT -> Icons.Default.Description
    Kind.APK -> Icons.Default.Android
    Kind.PDF -> Icons.Default.PictureAsPdf
    Kind.OTHER -> Icons.Default.InsertDriveFile
}

@Composable
private fun FileIcon(item: FileItem, selected: Boolean, modifier: Modifier, iconSize: Dp = 26.dp) {
    val cs = MaterialTheme.colorScheme
    val color = kindColor(item.kind, cs.onSurfaceVariant)
    Box(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) cs.primary else color.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
    ) {
        when {
            selected -> Icon(Icons.Default.Check, null, Modifier.size(iconSize), tint = cs.onPrimary)
            item.kind == Kind.IMAGE -> AsyncImage(
                model = item.file,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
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
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val subtitle = when {
        showParent -> item.file.parent ?: ""
        item.isDir -> formatDate(item.modified)
        else -> "${formatSize(item.size)} · ${formatDate(item.modified)}"
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) cs.primaryContainer else Color.Transparent)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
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
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileCell(item: FileItem, selected: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(
        Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) cs.primaryContainer else Color.Transparent)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        FileIcon(item, selected, Modifier.size(72.dp), iconSize = 34.dp)
        Spacer(Modifier.height(6.dp))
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
            Icons.Default.FolderOpen, null,
            Modifier.size(64.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
        )
        Spacer(Modifier.height(12.dp))
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ======================= Боковое меню =======================

@Composable
private fun DrawerContent(vm: ExplorerViewModel, onNavigate: (File) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val itemColors = NavigationDrawerItemDefaults.colors(
        selectedContainerColor = cs.primaryContainer,
        selectedIconColor = cs.onPrimaryContainer,
        selectedTextColor = cs.onPrimaryContainer,
        unselectedContainerColor = Color.Transparent,
    )
    val quick = remember {
        listOf(
            Triple("Загрузки", Environment.DIRECTORY_DOWNLOADS, Icons.Default.Download),
            Triple("Камера", Environment.DIRECTORY_DCIM, Icons.Default.CameraAlt),
            Triple("Изображения", Environment.DIRECTORY_PICTURES, Icons.Default.Image),
            Triple("Видео", Environment.DIRECTORY_MOVIES, Icons.Default.Movie),
            Triple("Музыка", Environment.DIRECTORY_MUSIC, Icons.Default.MusicNote),
            Triple("Документы", Environment.DIRECTORY_DOCUMENTS, Icons.Default.Description),
        ).map { (label, type, icon) ->
            Triple(label, Environment.getExternalStoragePublicDirectory(type), icon)
        }.filter { it.second.exists() }
    }

    ModalDrawerSheet(drawerContainerColor = cs.surfaceContainer) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
            Text(
                "Файлы",
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(start = 16.dp, top = 28.dp, bottom = 16.dp),
            )
            vm.roots.forEachIndexed { i, r ->
                NavigationDrawerItem(
                    label = { Text(r.name) },
                    icon = { Icon(if (i == 0) Icons.Default.PhoneAndroid else Icons.Default.SdStorage, null) },
                    selected = vm.currentRoot().file == r.file && vm.atRoot,
                    onClick = { onNavigate(r.file) },
                    colors = itemColors,
                )
            }

            if (quick.isNotEmpty()) {
                DrawerSection("Быстрый доступ")
                quick.forEach { (label, file, icon) ->
                    NavigationDrawerItem(
                        label = { Text(label) },
                        icon = { Icon(icon, null) },
                        selected = vm.dir.path == file.path,
                        onClick = { onNavigate(file) },
                        colors = itemColors,
                    )
                }
            }

            if (vm.bookmarks.isNotEmpty()) {
                DrawerSection("Закладки")
                vm.bookmarks.forEach { path ->
                    val f = File(path)
                    NavigationDrawerItem(
                        label = { Text(f.name.ifEmpty { path }, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        icon = { Icon(Icons.Default.Star, null) },
                        selected = vm.dir.path == path,
                        onClick = { onNavigate(f) },
                        colors = itemColors,
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun DrawerSection(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 20.dp, bottom = 8.dp),
    )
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
