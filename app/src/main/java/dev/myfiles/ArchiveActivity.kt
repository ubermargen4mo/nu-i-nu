package dev.myfiles

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class ArchiveActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        edgeToEdgeDark()
        super.onCreate(savedInstanceState)
        val path = intent.getStringExtra(Viewers.EXTRA_PATH)
        if (path == null) {
            finish()
            return
        }
        val archive = File(path)
        setContent {
            FilesTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    ArchiveScreen(archive) { finish() }
                }
            }
        }
    }
}

/** Прямые потомки папки [cwd] из плоского списка записей архива. */
private fun children(all: List<ArchiveEntry>, cwd: String): List<ArchiveEntry> {
    val prefix = if (cwd.isEmpty()) "" else "$cwd/"
    val map = LinkedHashMap<String, ArchiveEntry>()
    for (e in all) {
        if (!e.path.startsWith(prefix) || e.path == cwd) continue
        val rest = e.path.removePrefix(prefix)
        val first = rest.substringBefore('/')
        val isDir = e.isDir || rest.contains('/')
        val childPath = prefix + first
        val existing = map[childPath]
        if (existing == null || (isDir && !existing.isDir)) {
            map[childPath] = if (isDir) ArchiveEntry(childPath, true, 0L, e.modified) else e.copy(path = childPath)
        }
    }
    return map.values.sortedWith(
        compareByDescending<ArchiveEntry> { it.isDir }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.path }
    )
}

/** Операция, которая не удалась из-за пароля и будет повторена после его ввода. */
private class PasswordRequest(val wrong: Boolean, val op: suspend (String?) -> Unit)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun ArchiveScreen(archive: File, onClose: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var all by remember { mutableStateOf<List<ArchiveEntry>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var cwd by rememberSaveable { mutableStateOf("") }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var password by remember { mutableStateOf<String?>(null) }
    var pwRequest by remember { mutableStateOf<PasswordRequest?>(null) }
    var extractMenu by remember { mutableStateOf(false) }
    var pickFolder by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<String?>(null) }
    var newFolder by remember { mutableStateOf(false) }
    val writable = Archives.isZip(archive)

    val list = remember(all, cwd) { children(all, cwd) }
    val parentDir = archive.parentFile ?: archive

    fun toast(msg: String) {
        scope.launch { snackbar.showSnackbar(msg) }
    }

    /** Запускает операцию; если нужен пароль — спрашивает его и повторяет. */
    fun launchOp(op: suspend (String?) -> Unit) {
        scope.launch {
            busy = true
            try {
                op(password)
            } catch (e: PasswordRequiredException) {
                pwRequest = PasswordRequest(false, op)
            } catch (e: WrongPasswordException) {
                password = null
                pwRequest = PasswordRequest(true, op)
            } catch (e: Exception) {
                val msg = e.message ?: e.javaClass.simpleName
                if (loading) {
                    error = msg
                    loading = false
                } else {
                    toast("Ошибка: $msg")
                }
            } finally {
                busy = false
            }
        }
    }

    fun reload() = launchOp { pw ->
        all = withContext(Dispatchers.IO) { Archives.list(archive, pw) }
        loading = false
    }

    LaunchedEffect(archive) { reload() }

    fun extractTo(dest: File, only: Set<String>?, avoidOverwrite: Boolean) = launchOp { pw ->
        withContext(Dispatchers.IO) { Archives.extract(archive, dest, only, pw, avoidOverwrite) }
        selected = emptySet()
        toast("Распаковано в «${dest.name.ifEmpty { dest.path }}»")
    }

    fun openEntry(e: ArchiveEntry) = launchOp { pw ->
        val f = withContext(Dispatchers.IO) {
            val tmp = File(context.cacheDir, "archive_tmp")
            tmp.deleteRecursively()
            tmp.mkdirs()
            Archives.extract(archive, tmp, setOf(e.path), pw, false)
            File(tmp, e.path)
        }
        if (f.exists()) Viewers.open(context, f, SortBy.NAME, true, true) else toast("Файл не найден")
    }

    fun deleteSelected() = launchOp { pw ->
        val paths = selected
        withContext(Dispatchers.IO) { Archives.deleteFromZip(archive, paths, pw) }
        all = withContext(Dispatchers.IO) { Archives.list(archive, pw) }
        selected = emptySet()
        toast("Удалено из архива")
    }

    /** Копирование/вырезание: выбранное распаковывается во временную папку и кладётся в общий буфер. */
    fun copySel(cut: Boolean) = launchOp { pw ->
        val paths = selected
        val files = withContext(Dispatchers.IO) {
            val tmp = File(context.cacheDir, "archive_clip")
            tmp.deleteRecursively()
            tmp.mkdirs()
            Archives.extract(archive, tmp, paths, pw, false)
            paths.map { File(tmp, it) }.filter { it.exists() }
        }
        Clip.set(files, cut)
        if (cut) Clip.after = { keep -> Archives.deleteFromZip(archive, paths - keep, pw) }
        selected = emptySet()
        toast((if (cut) "Вырезано: " else "Скопировано: ") + files.size)
    }

    fun paste() = launchOp { pw ->
        val files = Clip.files
        val cut = Clip.cut
        val after = Clip.after
        val keep = files.map { if (cwd.isEmpty()) it.name else cwd + "/" + it.name }.toSet()
        all = withContext(Dispatchers.IO) {
            Archives.addFiles(archive, files, cwd, pw)
            if (cut) {
                if (after != null) after(keep) else files.forEach { runCatching { FileOps.delete(it) } }
            }
            Archives.list(archive, pw)
        }
        if (cut) Clip.clear()
        toast("Вставлено: ${files.size}")
    }

    fun rename(path: String, name: String) = launchOp { pw ->
        all = withContext(Dispatchers.IO) {
            Archives.renameInZip(archive, path, name.trim(), pw)
            Archives.list(archive, pw)
        }
        selected = emptySet()
    }

    fun makeFolder(name: String) = launchOp { pw ->
        all = withContext(Dispatchers.IO) {
            Archives.createFolder(archive, cwd, name.trim(), pw)
            Archives.list(archive, pw)
        }
    }

    BackHandler {
        when {
            selected.isNotEmpty() -> selected = emptySet()
            cwd.isNotEmpty() -> cwd = cwd.substringBeforeLast('/', "")
            else -> onClose()
        }
    }

    Scaffold(
        containerColor = cs.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            if (selected.isNotEmpty()) "Выбрано: ${selected.size}" else archive.name,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            "/" + cwd,
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { if (selected.isNotEmpty()) selected = emptySet() else onClose() }) {
                        if (selected.isNotEmpty()) Icon(Icons.Rounded.Close, contentDescription = "Снять выделение")
                        else Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Назад")
                    }
                },
                actions = {
                    if (selected.isNotEmpty()) {
                        IconButton(onClick = { selected = list.mapTo(LinkedHashSet()) { it.path } }) {
                            Icon(Icons.Rounded.SelectAll, contentDescription = "Выбрать всё")
                        }
                    } else if (writable) {
                        IconButton(enabled = !busy && !loading && error == null, onClick = { newFolder = true }) {
                            Icon(Icons.Rounded.CreateNewFolder, contentDescription = "Новая папка")
                        }
                    }
                    Box {
                        IconButton(
                            enabled = !busy && !loading && error == null,
                            onClick = { extractMenu = true },
                        ) {
                            Icon(Icons.Rounded.Unarchive, contentDescription = "Распаковать")
                        }
                        DropdownMenu(expanded = extractMenu, onDismissRequest = { extractMenu = false }) {
                            val only = if (selected.isEmpty()) null else selected
                            DropdownMenuItem(
                                text = { Text("Распаковать сюда") },
                                onClick = { extractMenu = false; extractTo(parentDir, only, true) },
                            )
                            DropdownMenuItem(
                                text = { Text("Распаковать в «${FileOps.archiveBaseName(archive.name)}»") },
                                onClick = {
                                    extractMenu = false
                                    extractTo(
                                        FileOps.uniqueTarget(parentDir, FileOps.archiveBaseName(archive.name)),
                                        only,
                                        false,
                                    )
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Распаковать в…") },
                                onClick = { extractMenu = false; pickFolder = true },
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = if (selected.isNotEmpty()) cs.surfaceContainerHigh else cs.background,
                ),
            )
        },
        floatingActionButton = {
            if (writable && Clip.files.isNotEmpty() && selected.isEmpty() && !loading && error == null) {
                ExtendedFloatingActionButton(
                    text = { Text("Вставить (${Clip.files.size})") },
                    icon = { Icon(Icons.Rounded.ContentPaste, null) },
                    onClick = { if (!busy) paste() },
                    shape = RoundedCornerShape(20.dp),
                )
            }
        },
        bottomBar = {
            if (selected.isNotEmpty()) {
                Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 12.dp), contentAlignment = Alignment.Center) {
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(32.dp))
                            .background(cs.surfaceContainerHigh)
                            .padding(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(enabled = !busy, onClick = { copySel(false) }) { Icon(Icons.Rounded.ContentCopy, "Копировать") }
                        if (writable) {
                            IconButton(enabled = !busy, onClick = { copySel(true) }) { Icon(Icons.Rounded.ContentCut, "Вырезать") }
                            if (selected.size == 1) {
                                IconButton(enabled = !busy, onClick = { renaming = selected.first() }) { Icon(Icons.Rounded.Edit, "Переименовать") }
                            }
                            IconButton(enabled = !busy, onClick = { confirmDelete = true }) { Icon(Icons.Rounded.Delete, "Удалить из архива") }
                        }
                    }
                }
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            val err = error
            when {
                loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    if (pwRequest == null) CircularProgressIndicator()
                }
                err != null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(err, color = cs.onSurfaceVariant, modifier = Modifier.padding(32.dp))
                }
                list.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Пусто", color = cs.onSurfaceVariant)
                }
                else -> LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                    items(list, key = { it.path }) { e ->
                        EntryRow(
                            e = e,
                            selected = e.path in selected,
                            onClick = {
                                when {
                                    selected.isNotEmpty() ->
                                        selected = if (e.path in selected) selected - e.path else selected + e.path
                                    e.isDir -> cwd = e.path
                                    else -> openEntry(e)
                                }
                            },
                            onLongClick = {
                                selected = if (e.path in selected) selected - e.path else selected + e.path
                            },
                        )
                    }
                }
            }
        }
    }

    pwRequest?.let { req ->
        PasswordDialog(
            wrong = req.wrong,
            onConfirm = { pw ->
                password = pw
                pwRequest = null
                launchOp(req.op)
            },
            onDismiss = {
                pwRequest = null
                if (loading) {
                    error = "Архив защищён паролем"
                    loading = false
                }
            },
        )
    }

    if (pickFolder) {
        FolderPickerDialog(
            start = parentDir,
            onPick = { dest ->
                pickFolder = false
                extractTo(dest, if (selected.isEmpty()) null else selected, true)
            },
            onDismiss = { pickFolder = false },
        )
    }

    renaming?.let { path ->
        var text by remember(path) { mutableStateOf(path.substringAfterLast('/')) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("Переименовать") },
            text = { OutlinedTextField(text, { text = it }, singleLine = true) },
            confirmButton = {
                TextButton(enabled = text.isNotBlank(), onClick = { renaming = null; rename(path, text) }) { Text("Готово") }
            },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("Отмена") } },
        )
    }
    if (newFolder) {
        var text by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { newFolder = false },
            title = { Text("Новая папка") },
            text = { OutlinedTextField(text, { text = it }, singleLine = true, placeholder = { Text("Название") }) },
            confirmButton = {
                TextButton(enabled = text.isNotBlank() && '/' !in text, onClick = { newFolder = false; makeFolder(text) }) { Text("Создать") }
            },
            dismissButton = { TextButton(onClick = { newFolder = false }) { Text("Отмена") } },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Удалить из архива (${selected.size})?") },
            text = { Text("Архив будет перезаписан без выбранных элементов.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; deleteSelected() }) { Text("Удалить") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Отмена") } },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EntryRow(e: ArchiveEntry, selected: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val name = e.path.substringAfterLast('/')
    val kind = if (e.isDir) Kind.FOLDER else Kind.fromName(name)
    val color = kindColor(kind, cs.onSurfaceVariant)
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
        Box(
            Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (selected) cs.primary else color.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) Icon(Icons.Rounded.Check, null, tint = cs.onPrimary)
            else Icon(kindIcon(kind), null, tint = color)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!e.isDir) {
                Text(formatSize(e.size), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
        }
    }
}
