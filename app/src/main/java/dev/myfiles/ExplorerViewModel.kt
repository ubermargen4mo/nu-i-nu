package dev.myfiles

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class ExplorerViewModel(app: Application) : AndroidViewModel(app) {

    private val prefs = app.getSharedPreferences("files_prefs", Context.MODE_PRIVATE)

    val roots: List<StorageRoot> = FileOps.storageRoots(app)

    var dir by mutableStateOf(roots.first().file); private set
    var items by mutableStateOf<List<FileItem>>(emptyList()); private set
    var loading by mutableStateOf(false); private set
    var selected by mutableStateOf<Set<String>>(emptySet()); private set

    var sortBy by mutableStateOf(
        SortBy.entries.firstOrNull { it.name == prefs.getString("sort", null) } ?: SortBy.NAME
    ); private set
    var ascending by mutableStateOf(prefs.getBoolean("asc", true)); private set
    var showHidden by mutableStateOf(prefs.getBoolean("hidden", false)); private set
    var grid by mutableStateOf(prefs.getBoolean("grid", false)); private set

    var searchQuery by mutableStateOf<String?>(null); private set
    var searchResults by mutableStateOf<List<FileItem>?>(null); private set
    var searching by mutableStateOf(false); private set

    var clipboard by mutableStateOf<List<File>>(emptyList()); private set
    var clipboardCut by mutableStateOf(false); private set

    var bookmarks by mutableStateOf(loadBookmarks()); private set
    var message by mutableStateOf<String?>(null); private set

    private var listJob: Job? = null
    private var searchJob: Job? = null

    // ---------- Производные значения ----------

    val visibleItems: List<FileItem>
        get() = if (searchQuery.isNullOrBlank()) items else (searchResults ?: emptyList())

    fun currentRoot(): StorageRoot = roots.firstOrNull {
        dir.path == it.file.path || dir.path.startsWith(it.file.path + File.separator)
    } ?: roots.first()

    val atRoot: Boolean
        get() = roots.any { it.file.path == dir.path } || dir.parentFile == null

    val isBookmarked: Boolean get() = dir.path in bookmarks

    fun selectedFiles(): List<File> = visibleItems.filter { it.path in selected }.map { it.file }

    // ---------- Навигация ----------

    fun navigate(target: File) {
        closeSearch()
        selected = emptySet()
        dir = target
        refresh()
    }

    fun goUp() {
        dir.parentFile?.let { navigate(it) }
    }

    fun refresh() {
        listJob?.cancel()
        val d = dir
        val hidden = showHidden
        val sort = sortBy
        val asc = ascending
        listJob = viewModelScope.launch {
            loading = true
            val result = withContext(Dispatchers.IO) { FileOps.list(d, hidden, sort, asc) }
            items = result
            loading = false
        }
    }

    // ---------- Выделение ----------

    fun toggleSelect(path: String) {
        selected = if (path in selected) selected - path else selected + path
    }

    fun selectAll() {
        selected = visibleItems.mapTo(LinkedHashSet()) { it.path }
    }

    fun clearSelection() {
        selected = emptySet()
    }

    // ---------- Буфер обмена ----------

    fun copySelected(cut: Boolean) {
        val files = selectedFiles()
        clipboard = files
        clipboardCut = cut
        selected = emptySet()
        message = (if (cut) "Вырезано: " else "Скопировано: ") + files.size
    }

    fun clearClipboard() {
        clipboard = emptyList()
    }

    fun paste() {
        val files = clipboard
        val cut = clipboardCut
        val target = dir
        if (cut) clipboard = emptyList()
        runOp {
            var ok = 0
            val errors = mutableListOf<String>()
            for (f in files) {
                try {
                    if (cut) FileOps.move(f, target) else FileOps.copy(f, target)
                    ok++
                } catch (e: Exception) {
                    errors += e.message ?: f.name
                }
            }
            if (errors.isEmpty()) "Готово: $ok" else "Готово: $ok, ошибок: ${errors.size}. ${errors.first()}"
        }
    }

    // ---------- Изменение файлов ----------

    fun deleteSelected() {
        val files = selectedFiles()
        selected = emptySet()
        runOp {
            var ok = 0
            val errors = mutableListOf<String>()
            for (f in files) {
                try {
                    FileOps.delete(f)
                    ok++
                } catch (e: Exception) {
                    errors += e.message ?: f.name
                }
            }
            if (errors.isEmpty()) "Удалено: $ok" else "Удалено: $ok, ошибок: ${errors.size}. ${errors.first()}"
        }
    }

    fun compressSelected(name: String, password: String?) {
        val files = selectedFiles()
        val target = dir
        selected = emptySet()
        runOp {
            val fileName = if (name.endsWith(".zip", ignoreCase = true)) name else "$name.zip"
            val out = FileOps.uniqueTarget(target, fileName)
            Archives.compress(files, out, password)
            "Создан архив: ${out.name}"
        }
    }

    fun rename(item: FileItem, newName: String) {
        selected = emptySet()
        runOp {
            FileOps.rename(item.file, newName)
            "Переименовано"
        }
    }

    fun makeFolder(name: String) {
        val parent = dir
        runOp {
            FileOps.makeFolder(parent, name)
            "Папка создана"
        }
    }

    private fun runOp(block: suspend () -> String) {
        viewModelScope.launch {
            loading = true
            message = withContext(Dispatchers.IO) {
                try {
                    block()
                } catch (e: Exception) {
                    "Ошибка: ${e.message}"
                }
            }
            closeSearch()
            refresh()
        }
    }

    // ---------- Поиск ----------

    fun startSearch() {
        selected = emptySet()
        searchQuery = ""
    }

    fun updateQuery(q: String) {
        searchQuery = q
        searchJob?.cancel()
        if (q.isBlank()) {
            searchResults = null
            searching = false
            return
        }
        val root = dir
        val hidden = showHidden
        searchJob = viewModelScope.launch {
            delay(300)
            searching = true
            val r = withContext(Dispatchers.IO) { FileOps.search(root, q.trim(), hidden) }
            searchResults = r
            searching = false
        }
    }

    fun closeSearch() {
        searchJob?.cancel()
        searchQuery = null
        searchResults = null
        searching = false
    }

    // ---------- Настройки вида ----------

    fun setSort(by: SortBy, asc: Boolean) {
        sortBy = by
        ascending = asc
        prefs.edit().putString("sort", by.name).putBoolean("asc", asc).apply()
        refresh()
    }

    fun toggleHidden() {
        showHidden = !showHidden
        prefs.edit().putBoolean("hidden", showHidden).apply()
        refresh()
    }

    fun toggleGrid() {
        grid = !grid
        prefs.edit().putBoolean("grid", grid).apply()
    }

    // ---------- Закладки ----------

    private fun loadBookmarks(): List<String> =
        (prefs.getStringSet("bookmarks", emptySet()) ?: emptySet()).sorted()

    fun toggleBookmark() {
        val set = bookmarks.toMutableSet()
        if (!set.add(dir.path)) set.remove(dir.path)
        prefs.edit().putStringSet("bookmarks", set).apply()
        bookmarks = set.sorted()
    }

    fun consumeMessage() {
        message = null
    }
}
