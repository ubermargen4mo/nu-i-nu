package dev.myfiles

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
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

    init { Root.init(app) }

    val roots: List<StorageRoot> = FileOps.storageRoots(app)

    var dir by mutableStateOf(roots.first().file); private set
    var items by mutableStateOf<List<FileItem>>(emptyList()); private set
    var loading by mutableStateOf(false); private set
    var selected by mutableStateOf<Set<String>>(emptySet()); private set

    private var baseSort by mutableStateOf(
        SortBy.entries.firstOrNull { it.name == prefs.getString("sort", null) } ?: SortBy.NAME
    )
    private var baseAsc by mutableStateOf(prefs.getBoolean("asc", true))

    // Загрузки сортируются отдельно: по умолчанию по дате, новые сверху
    private val downloadsPath: String =
        android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS).absolutePath
    private var dlSort by mutableStateOf(
        SortBy.entries.firstOrNull { it.name == prefs.getString("dl_sort", null) } ?: SortBy.DATE
    )
    private var dlAsc by mutableStateOf(prefs.getBoolean("dl_asc", false))

    // Корень основной памяти — тоже своя сортировка: по умолчанию по имени
    private val rootPath: String = FileOps.storageRoots(app).first().file.absolutePath
    private var rootSort by mutableStateOf(
        SortBy.entries.firstOrNull { it.name == prefs.getString("root_sort", null) } ?: SortBy.NAME
    )
    private var rootAsc by mutableStateOf(prefs.getBoolean("root_asc", true))

    private enum class Scope { BASE, DOWNLOADS, ROOT }

    private val scope: Scope
        get() = when {
            route != Route.Files || virtualLoader != null -> Scope.BASE
            dir.absolutePath == downloadsPath -> Scope.DOWNLOADS
            dir.absolutePath == rootPath -> Scope.ROOT
            else -> Scope.BASE
        }

    /** Сортировка текущей папки: у «Загрузок» и корня основной памяти своя, у остальных общая. */
    val sortBy: SortBy
        get() = when (scope) { Scope.DOWNLOADS -> dlSort; Scope.ROOT -> rootSort; Scope.BASE -> baseSort }
    val ascending: Boolean
        get() = when (scope) { Scope.DOWNLOADS -> dlAsc; Scope.ROOT -> rootAsc; Scope.BASE -> baseAsc }
    var showHidden by mutableStateOf(prefs.getBoolean("hidden", false)); private set
    var grid by mutableStateOf(prefs.getBoolean("grid", false)); private set

    var searchQuery by mutableStateOf<String?>(null); private set
    var searchResults by mutableStateOf<List<FileItem>?>(null); private set
    var searching by mutableStateOf(false); private set

    // буфер общий для всего приложения (им пользуется и просмотр архива)
    val clipboard: List<File> get() = Clip.files
    val clipboardCut: Boolean get() = Clip.cut

    var bookmarks by mutableStateOf(loadBookmarks()); private set
    var message by mutableStateOf<String?>(null); private set

    /** Открыта защищённая папка (Android/data, obb), а root не включён — нужно предложить доступ. */
    var accessPrompt by mutableStateOf(false); private set
    var rootBusy by mutableStateOf(false); private set

    // ---------- Главный экран и разделы ----------

    var route by mutableStateOf<Route>(Route.Home); private set
    /** Вкладка главного экрана (0 — локально, 1 — библиотека): возвращаемся туда же, откуда ушли. */
    var homeTab by mutableIntStateOf(0)
    /** Положение страницы главной с долей свайпа (для плавной подсветки в нижней пилюле и боковом меню). */
    var homePos by mutableFloatStateOf(0f)
    /** Запрос «перейти на вкладку»: пилюля и боковое меню пишут сюда, главный экран листает страницу и сбрасывает в -1. */
    var homeGoto by mutableIntStateOf(-1)

    /** Боковое меню планшета: показано или скрыто (запоминается). */
    var sidebarOpen by mutableStateOf(prefs.getBoolean("sidebar", true)); private set
    fun toggleSidebar() {
        sidebarOpen = !sidebarOpen
        prefs.edit().putBoolean("sidebar", sidebarOpen).apply()
    }

    /** Открыть вкладку главной (Главная / Библиотека / Файлы) с любого экрана. */
    fun openHomeTab(i: Int) {
        if (route == Route.Home) {
            homeGoto = i
        } else {
            homeTab = i
            homePos = i.toFloat()
            goHome()
        }
    }
    /** Папка, открытая ярлыком с главного экрана: путь в шапке начинается с неё, «назад» ведёт на главную. */
    var shortcutRoot by mutableStateOf<File?>(null); private set
    val downloadsDir: File get() = File(downloadsPath)
    var virtualTitle by mutableStateOf<String?>(null); private set
    /** Раздел библиотеки, из которого открыта виртуальная папка (для фото и видео — всегда плитки). */
    var virtualKind by mutableStateOf<LibKind?>(null); private set
    val forceGrid: Boolean get() = virtualTitle != null && (virtualKind == LibKind.PHOTO || virtualKind == LibKind.VIDEO)
    private var virtualLoader: ((Boolean, SortBy, Boolean) -> List<FileItem>)? = null
    private var returnTo: Route = Route.Home

    val trashDir: File = File(roots.first().file, ".trash_files")

    var usedBytes by mutableStateOf(0L); private set
    var totalBytes by mutableStateOf(0L); private set
    var photoBytes by mutableStateOf(0L); private set
    var audioBytes by mutableStateOf(0L); private set
    var videoBytes by mutableStateOf(0L); private set
    var trashBytes by mutableStateOf(0L); private set
    var ramUsed by mutableStateOf(0L); private set
    var ramTotal by mutableStateOf(0L); private set

    val storagePercent: Int
        get() = if (totalBytes > 0) ((usedBytes * 100) / totalBytes).toInt() else 0

    private var listJob: Job? = null
    private var searchJob: Job? = null

    // ---------- Производные значения ----------

    /** Не null, если приложение открыто для выбора файла другим приложением. */
    var pick: PickRequest? = null

    val visibleItems: List<FileItem>
        get() {
            if (route == Route.Home) return recent
            val all = if (searchQuery.isNullOrBlank()) items else (searchResults ?: emptyList())
            val p = pick ?: return all
            return if (p.tree) all.filter { it.isDir } else all.filter { it.isDir || p.accepts(it.file) }
        }

    fun currentRoot(): StorageRoot = roots.firstOrNull {
        dir.path == it.file.path || dir.path.startsWith(it.file.path + File.separator)
    } ?: roots.first()

    val atRoot: Boolean
        get() = virtualTitle != null || roots.any { it.file.path == dir.path } || dir.parentFile == null

    private val inTrashTree: Boolean
        get() = route == Route.Files && virtualTitle == null &&
            (dir.path == trashDir.path || dir.path.startsWith(trashDir.path + File.separator))
    val inTrash: Boolean get() = inTrashTree

    /** Корень для хлебных крошек: хранилище либо «Система» (/). */
    fun crumbRoot(): StorageRoot = roots.firstOrNull {
        dir.path == it.file.path || dir.path.startsWith(it.file.path + File.separator)
    } ?: StorageRoot("Система", File("/"))

    val title: String
        get() = when {
            virtualTitle != null -> virtualTitle!!
            dir.path == trashDir.path -> "Корзина"
            dir.path == "/" -> "Система"
            atRoot -> currentRoot().name
            else -> dir.name
        }

    val isBookmarked: Boolean get() = dir.path in bookmarks

    /** При выборе для другого приложения отмеченное копится по разным папкам, поэтому берём всё, а не только видимое. */
    fun selectedFiles(): List<File> =
        if (pick != null) selected.map { File(it) }.filter { it.isFile }
        else visibleItems.filter { it.path in selected }.map { it.file }

    /** Сброс выделения при переходе на другой экран; при выборе для другого приложения отмеченное сохраняется. */
    private fun dropSelection() {
        if (pick == null) selected = emptySet()
    }

    /** Недавние файлы на главном экране. */
    var recent by mutableStateOf<List<FileItem>>(emptyList()); private set
    private var recentJob: Job? = null

    fun loadRecent() {
        val p = pick
        if (p?.tree == true) return
        val ctx = getApplication<Application>()
        recentJob?.cancel()
        recentJob = viewModelScope.launch {
            recent = withContext(Dispatchers.IO) {
                runCatching {
                    Library.recent(ctx, limit = if (p == null) 60 else 300)
                        .filter { !it.isDir && (p == null || p.accepts(it.file)) }
                        .take(14)
                }.getOrDefault(emptyList())
            }
            // файл мог исчезнуть, пока приложение было свёрнуто: не держим его в счётчике
            if (pick == null && route == Route.Home) selected = selected.intersect(recent.mapTo(HashSet()) { it.path })
        }
    }

    /** На экране подборка файлов из разных папок, а не содержимое одной папки. */
    val inCollection: Boolean
        get() = route == Route.Home || (virtualTitle != null && virtualKind == null)

    // ---------- Навигация ----------

    /** Открыть папку ярлыком с главного экрана. */
    fun openShortcut(target: File) {
        shortcutRoot = target
        navigate(target)
    }

    fun navigate(target: File) {
        shortcutRoot?.let { sc ->
            if (target.path != sc.path && !target.path.startsWith(sc.path + File.separator)) shortcutRoot = null
        }
        closeSearch()
        dropSelection()
        virtualLoader = null
        virtualTitle = null
        route = Route.Files
        dir = target
        accessPrompt = !Root.enabled && Root.isRestricted(target)
        refresh()
    }

    fun dismissAccessPrompt() { accessPrompt = false }

    /** Запрашивает root; при успехе режим сохраняется и папка перечитывается. */
    fun enableRoot() {
        viewModelScope.launch {
            rootBusy = true
            val ok = withContext(Dispatchers.IO) { Root.enable() }
            rootBusy = false
            accessPrompt = false
            message = if (ok) "Root-доступ включён" else "Root не выдан. Разрешите доступ в менеджере прав (Magisk, KernelSU…)"
            if (ok) refresh()
        }
    }

    private fun openVirtual(title: String, back: Route, loader: (Boolean, SortBy, Boolean) -> List<FileItem>) {
        closeSearch()
        dropSelection()
        virtualTitle = title
        virtualLoader = loader
        virtualKind = (back as? Route.Library)?.kind
        returnTo = back
        items = emptyList()
        route = Route.Files
        refresh()
    }

    fun openTrash() {
        trashDir.mkdirs()
        runCatching { File(trashDir, ".nomedia").createNewFile() }
        navigate(trashDir)
    }

    fun goHome() {
        shortcutRoot = null
        closeSearch()
        dropSelection()
        virtualTitle = null
        virtualLoader = null
        route = Route.Home
    }

    fun openApps() { dropSelection(); route = Route.Apps }
    fun openClean() { dropSelection(); route = Route.Clean }
    fun openLibrary(kind: LibKind) { dropSelection(); route = Route.Library(kind) }

    /** Старая сетка папок раздела (для музыки — из кнопки «Папки»). */
    fun openLibraryFolders(kind: LibKind) { route = Route.Library(kind, folders = true) }

    fun openLibraryFolder(kind: LibKind, folder: File) {
        if (pick?.tree == true) { navigate(folder); return } // выбирают папку, а не файлы в ней
        dir = folder
        openVirtual(folder.name.ifEmpty { kind.label }, Route.Library(kind, folders = kind == LibKind.AUDIO)) { hidden, sort, asc ->
            FileOps.listKind(folder, kind, hidden, sort, asc)
        }
    }

    fun openRecent() {
        val ctx = getApplication<Application>()
        openVirtual("Новые файлы", Route.Home) { _, _, _ -> Library.recent(ctx) }
    }

    fun openLarge() {
        val ctx = getApplication<Application>()
        openVirtual("Крупные файлы", Route.Clean) { _, _, _ -> Library.large(ctx) }
    }

    /** Кнопка «назад»: выделение → поиск → вверх по папкам → главный экран. */
    fun back() {
        when {
            // при выборе для другого приложения «назад» ходит по папкам, не теряя отмеченное
            selected.isNotEmpty() && (pick == null || route == Route.Home) -> clearSelection()
            searchQuery != null -> closeSearch()
            pick == null && route.let { it is Route.Library && it.folders } -> route = Route.Library((route as Route.Library).kind)
            route != Route.Files -> goHome()
            virtualTitle != null -> {
                val r = returnTo
                virtualTitle = null
                virtualLoader = null
                route = r
            }
            dir.path == trashDir.path || atRoot || dir.path == shortcutRoot?.path -> goHome()
            else -> goUp()
        }
    }

    fun loadStats() {
        val ctx = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            val st = Library.storageStats(ctx, roots.first().file)
            usedBytes = st.first
            totalBytes = st.second
            photoBytes = Library.mediaSize(ctx, android.provider.MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE)
            audioBytes = Library.mediaSize(ctx, android.provider.MediaStore.Files.FileColumns.MEDIA_TYPE_AUDIO)
            videoBytes = Library.mediaSize(ctx, android.provider.MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO)
            val am = ctx.getSystemService(android.content.Context.ACTIVITY_SERVICE) as android.app.ActivityManager
            val mi = android.app.ActivityManager.MemoryInfo()
            am.getMemoryInfo(mi)
            ramTotal = mi.totalMem
            ramUsed = mi.totalMem - mi.availMem
            trashBytes = trashDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        }
    }

    fun goUp() {
        if (dir.path == shortcutRoot?.path) { goHome(); return }
        dir.parentFile?.let { navigate(it) }
    }

    fun refresh() {
        if (route == Route.Home) { loading = false; loadRecent(); return }
        listJob?.cancel()
        val d = dir
        val hidden = showHidden
        val sort = sortBy
        val asc = ascending
        val loader = virtualLoader
        val trash = d.path == trashDir.path
        listJob = viewModelScope.launch {
            loading = true
            val result = withContext(Dispatchers.IO) {
                when {
                    loader != null -> loader(hidden, sort, asc)
                    trash -> FileOps.list(d, true, sort, asc).filter { it.name != ".nomedia" }
                    else -> FileOps.list(d, hidden, sort, asc)
                }
            }
            items = result
            loading = false
            // файлы могли исчезнуть (удалены в другом приложении): убираем их из счётчика выделения
            if (pick == null && searchQuery == null && route == Route.Files) selected = selected.intersect(result.mapTo(HashSet()) { it.path })
        }
    }

    // ---------- Выделение ----------

    fun toggleSelect(path: String) {
        selected = if (path in selected) selected - path else selected + path
    }

    fun selectAll() {
        if (pick != null) selected = selected + visibleItems.filter { !it.isDir }.map { it.path }
        else selected = visibleItems.mapTo(LinkedHashSet()) { it.path }
    }

    fun clearSelection() {
        selected = emptySet()
    }

    // ---------- Буфер обмена ----------

    fun copySelected(cut: Boolean) {
        val files = selectedFiles()
        Clip.set(files, cut)
        selected = emptySet()
        message = (if (cut) "Вырезано: " else "Скопировано: ") + files.size
    }

    fun clearClipboard() {
        Clip.clear()
    }

    fun paste() {
        val files = clipboard
        val cut = clipboardCut
        val target = dir
        val after = Clip.after
        if (cut) Clip.clear()
        runOp {
            var ok = 0
            val changed = mutableListOf<File>()
            val errors = mutableListOf<String>()
            for (f in files) {
                try {
                    val out = if (cut) FileOps.move(f, target) else FileOps.copy(f, target)
                    if (cut) { PlayerBridge.pathChanged(f, out); changed += f }
                    changed += out
                    ok++
                } catch (e: Exception) {
                    errors += e.message ?: f.name
                }
            }
            scan(changed)
            if (errors.isEmpty() && cut) after?.invoke(emptySet())
            if (errors.isEmpty()) "Готово: $ok" else "Готово: $ok, ошибок: ${errors.size}. ${errors.first()}"
        }
    }

    // ---------- Изменение файлов ----------

    fun deleteSelected(permanent: Boolean = true) {
        val files = selectedFiles()
        selected = emptySet()
        val toTrash = !permanent && !inTrashTree
        runOp {
            var ok = 0
            val errors = mutableListOf<String>()
            val index = if (toTrash) readTrash() else null
            for (f in files) {
                try {
                    if (toTrash) {
                        trashDir.mkdirs()
                        runCatching { File(trashDir, ".nomedia").createNewFile() }
                        val target = FileOps.uniqueTarget(trashDir, f.name)
                        FileOps.moveTo(f, target)
                        index!![target.path] = f.path
                    } else {
                        FileOps.delete(f)
                    }
                    ok++
                } catch (e: Exception) {
                    errors += e.message ?: f.name
                }
            }
            if (index != null) writeTrash(index)
            val what = if (toTrash) "В корзину" else "Удалено"
            if (errors.isEmpty()) "$what: $ok" else "$what: $ok, ошибок: ${errors.size}. ${errors.first()}"
        }
    }

    private fun readTrash(): MutableMap<String, String> =
        (prefs.getStringSet("trash", emptySet()) ?: emptySet()).mapNotNull { e ->
            e.split('\t', limit = 2).takeIf { it.size == 2 }?.let { it[0] to it[1] }
        }.toMap().toMutableMap()

    private fun writeTrash(m: Map<String, String>) {
        prefs.edit().putStringSet("trash", m.map { "${it.key}\t${it.value}" }.toSet()).apply()
    }

    fun restoreSelected() {
        val files = selectedFiles()
        selected = emptySet()
        runOp {
            val index = readTrash()
            var ok = 0
            for (f in files) {
                val orig = index[f.path]?.let { File(it) }
                val folder = orig?.parentFile ?: roots.first().file
                folder.mkdirs()
                val target = FileOps.uniqueTarget(folder, orig?.name ?: f.name)
                FileOps.moveTo(f, target)
                index.remove(f.path)
                ok++
            }
            writeTrash(index)
            "Восстановлено: $ok"
        }
    }

    fun emptyTrash() {
        runOp {
            trashDir.listFiles()?.filter { it.name != ".nomedia" }?.forEach { it.deleteRecursively() }
            writeTrash(emptyMap())
            "Корзина очищена"
        }
    }

    fun compressSelected(name: String, password: String?) {
        val files = selectedFiles()
        if (files.isEmpty()) return
        // в подборках («Недавние», «Новые файлы», «Крупные файлы») своей папки нет: архив кладём рядом с первым файлом
        val target = if (inCollection) files.first().parentFile ?: dir else dir
        selected = emptySet()
        runOp {
            val fileName = if (name.endsWith(".zip", ignoreCase = true)) name else "$name.zip"
            val out = FileOps.uniqueTarget(target, fileName)
            Archives.compress(files, out, password)
            scan(listOf(out))
            "Создан архив: ${out.name}"
        }
    }

    fun rename(item: FileItem, newName: String) {
        selected = emptySet()
        runOp {
            val renamed = FileOps.rename(item.file, newName)
            PlayerBridge.pathChanged(item.file, renamed)
            scan(listOf(item.file, renamed))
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

    /** Сообщаем системному индексу об изменениях, чтобы файлы не пропадали из «Недавних» и библиотеки. */
    private fun scan(files: List<File>) {
        val paths = files.filter { !Root.use(it) }.map { it.path }
        if (paths.isNotEmpty()) {
            runCatching { android.media.MediaScannerConnection.scanFile(getApplication(), paths.toTypedArray(), null, null) }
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
        if (virtualTitle != null) return
        dropSelection()
        searchQuery = ""
    }

    /** Поиск с главного экрана: открывает основную память и сразу включает строку поиска. */
    fun searchEverywhere() {
        if (route != Route.Files || virtualTitle != null) navigate(roots.first().file)
        startSearch()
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
        when (scope) {
            Scope.DOWNLOADS -> {
                dlSort = by; dlAsc = asc
                prefs.edit().putString("dl_sort", by.name).putBoolean("dl_asc", asc).apply()
            }
            Scope.ROOT -> {
                rootSort = by; rootAsc = asc
                prefs.edit().putString("root_sort", by.name).putBoolean("root_asc", asc).apply()
            }
            Scope.BASE -> {
                baseSort = by; baseAsc = asc
                prefs.edit().putString("sort", by.name).putBoolean("asc", asc).apply()
            }
        }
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
