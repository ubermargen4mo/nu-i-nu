package dev.myfiles

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.core.content.FileProvider
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object FileOps {

    // ---------- Хранилища ----------

    fun storageRoots(context: Context): List<StorageRoot> {
        val internal = Environment.getExternalStorageDirectory()
        val result = mutableListOf(StorageRoot("Внутренняя память", internal))
        context.getExternalFilesDirs(null)
            .mapNotNull { it?.absolutePath?.substringBefore("/Android/") }
            .distinct()
            .map { File(it) }
            .filter { it.path != internal.path && it.canRead() }
            .forEachIndexed { i, f ->
                result += StorageRoot(if (i == 0) "Карта памяти" else "Карта памяти ${i + 1}", f)
            }
        return result
    }

    // ---------- Листинг и поиск ----------

    internal fun toItem(f: File) = FileItem(
        file = f,
        name = f.name,
        isDir = f.isDirectory,
        size = if (f.isDirectory) 0L else f.length(),
        modified = f.lastModified(),
    )

    private fun comparator(sortBy: SortBy, ascending: Boolean): Comparator<FileItem> {
        val base: Comparator<FileItem> = when (sortBy) {
            SortBy.NAME -> compareBy<FileItem, String>(String.CASE_INSENSITIVE_ORDER) { it.name }
            SortBy.SIZE -> compareBy<FileItem> { it.size }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }
            SortBy.DATE -> compareBy<FileItem> { it.modified }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }
            SortBy.TYPE -> compareBy<FileItem> { it.ext }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }
        }
        // Папки всегда сверху, остальное — строго по выбранной сортировке
        return compareByDescending<FileItem> { it.isDir }.then(if (ascending) base else base.reversed())
    }

    fun list(dir: File, showHidden: Boolean, sortBy: SortBy, ascending: Boolean): List<FileItem> {
        val items: List<FileItem> = if (Root.use(dir)) {
            Root.list(dir) ?: dir.listFiles()?.map(::toItem).orEmpty()
        } else {
            (dir.listFiles() ?: return emptyList()).map(::toItem)
        }
        return items.asSequence()
            .filter { showHidden || !it.name.startsWith(".") }
            .sortedWith(comparator(sortBy, ascending))
            .toList()
    }

    /** Только файлы нужного раздела библиотеки из одной папки. */
    fun listKind(dir: File, kind: LibKind, showHidden: Boolean, sortBy: SortBy, ascending: Boolean): List<FileItem> {
        val files = dir.listFiles() ?: return emptyList()
        return files.asSequence()
            .filter { it.isFile && (showHidden || !it.name.startsWith(".")) && kind.matches(it.name) }
            .map(::toItem)
            .sortedWith(comparator(sortBy, ascending))
            .toList()
    }

    suspend fun search(root: File, query: String, showHidden: Boolean, limit: Int = 300): List<FileItem> {
        val out = ArrayList<FileItem>()
        val walk = root.walkTopDown().onEnter { it == root || showHidden || !it.name.startsWith(".") }
        var n = 0
        for (f in walk) {
            if (++n % 64 == 0) currentCoroutineContext().ensureActive()
            if (f == root) continue
            if (!showHidden && f.name.startsWith(".")) continue
            if (f.name.contains(query, ignoreCase = true)) {
                out += toItem(f)
                if (out.size >= limit) break
            }
        }
        return out
    }

    // ---------- Операции ----------

    internal fun uniqueTarget(dir: File, name: String): File {
        var t = File(dir, name)
        if (!t.exists()) return t
        val dot = name.lastIndexOf('.')
        val base = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        var i = 1
        while (true) {
            t = File(dir, "$base ($i)$ext")
            if (!t.exists()) return t
            i++
        }
    }

    private fun isSameOrInside(child: File, parent: File): Boolean {
        val c = child.canonicalPath
        val p = parent.canonicalPath
        return c == p || c.startsWith(p + File.separator)
    }

    private fun copyInto(src: File, target: File) {
        if (src.isDirectory) {
            if (!src.copyRecursively(target, overwrite = false)) {
                throw IOException("Не удалось скопировать «${src.name}»")
            }
        } else {
            src.copyTo(target, overwrite = false)
        }
    }

    fun copy(src: File, dstDir: File): File {
        if (src.isDirectory && isSameOrInside(dstDir, src)) {
            throw IOException("Нельзя копировать папку «${src.name}» в саму себя")
        }
        if (Root.use(src) || Root.use(dstDir)) {
            val name = uniqueRootName(dstDir, src.name)
            return Root.copy(src, dstDir, name)
        }
        val target = uniqueTarget(dstDir, src.name)
        copyInto(src, target)
        return target
    }

    /** Имя без конфликта в каталоге, доступном только через root. */
    private fun uniqueRootName(dir: File, name: String): String {
        if (!Root.exists(File(dir, name))) return name
        val dot = name.lastIndexOf('.')
        val base = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        var i = 1
        while (Root.exists(File(dir, "$base ($i)$ext"))) i++
        return "$base ($i)$ext"
    }

    fun move(src: File, dstDir: File): File {
        if (src.parentFile?.canonicalPath == dstDir.canonicalPath) return src
        if (src.isDirectory && isSameOrInside(dstDir, src)) {
            throw IOException("Нельзя переместить папку «${src.name}» в саму себя")
        }
        if (Root.use(src) || Root.use(dstDir)) {
            val target = File(dstDir, uniqueRootName(dstDir, src.name))
            Root.move(src, target)
            return target
        }
        val target = uniqueTarget(dstDir, src.name)
        if (src.renameTo(target)) return target
        // Другой раздел: копируем и удаляем оригинал
        copyInto(src, target)
        if (!src.deleteRecursively()) throw IOException("Скопировано, но не удалось удалить «${src.name}»")
        return target
    }

    /** Переместить ровно в [target] (имя уже подобрано вызывающим). */
    fun moveTo(src: File, target: File) {
        if (Root.use(src) || Root.use(target)) { Root.move(src, target); return }
        target.parentFile?.mkdirs()
        if (src.renameTo(target)) return
        copyInto(src, target)
        if (!src.deleteRecursively()) throw IOException("Скопировано, но не удалось удалить «${src.name}»")
    }

    fun delete(f: File) {
        if (Root.use(f)) { Root.delete(f); return }
        if (!f.deleteRecursively()) throw IOException("Не удалось удалить «${f.name}»")
    }

    private fun checkName(name: String): String {
        val n = name.trim()
        require(n.isNotEmpty() && '/' !in n && n != "." && n != "..") { "Недопустимое имя" }
        return n
    }

    fun rename(f: File, newName: String): File {
        val t = File(f.parentFile, checkName(newName))
        if (Root.use(f)) {
            if (Root.exists(t)) throw IOException("Файл с таким именем уже существует")
            Root.move(f, t)
            return t
        }
        if (t.exists()) throw IOException("Файл с таким именем уже существует")
        if (!f.renameTo(t)) throw IOException("Не удалось переименовать")
        return t
    }

    fun makeFolder(parent: File, name: String): File {
        val t = File(parent, checkName(name))
        if (Root.use(parent)) {
            if (Root.exists(t)) throw IOException("Файл с таким именем уже существует")
            Root.mkdir(t)
            return t
        }
        if (t.exists()) throw IOException("Файл с таким именем уже существует")
        if (!t.mkdirs()) throw IOException("Не удалось создать папку")
        return t
    }

    fun archiveBaseName(name: String): String {
        val lower = name.lowercase()
        for (suffix in listOf(".tar.gz", ".tar.bz2", ".tar.xz")) {
            if (lower.endsWith(suffix)) return name.dropLast(suffix.length)
        }
        return name.substringBeforeLast('.', name)
    }

    fun checksums(f: File): Map<String, String> {
        val digests = listOf("MD5", "SHA-1", "SHA-256").associateWith { MessageDigest.getInstance(it) }
        f.inputStream().buffered().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                digests.values.forEach { it.update(buf, 0, n) }
            }
        }
        return digests.mapValues { (_, d) -> d.digest().joinToString("") { "%02x".format(it) } }
    }

    // ---------- Открыть / поделиться ----------

    fun uriFor(ctx: Context, f: File): Uri =
        FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", f)

    private fun mimeOf(f: File): String =
        MimeTypeMap.getSingleton().getMimeTypeFromExtension(f.extension.lowercase()) ?: "*/*"

    fun openFile(ctx: Context, f: File) {
        if (OpenWith.launchSaved(ctx, f)) return
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uriFor(ctx, f), mimeOf(f))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try {
            ctx.startActivity(Intent.createChooser(intent, f.name))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(ctx, "Нет приложения для открытия этого файла", Toast.LENGTH_SHORT).show()
        }
    }

    /** Установка APK системным установщиком; при отсутствии разрешения открывает его настройку. */
    fun installApk(ctx: Context, f: File) {
        val pm = ctx.packageManager
        if (android.os.Build.VERSION.SDK_INT >= 26 && !pm.canRequestPackageInstalls()) {
            Toast.makeText(ctx, "Разрешите установку из этого приложения", Toast.LENGTH_LONG).show()
            ctx.startActivity(
                Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, android.net.Uri.parse("package:${ctx.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return
        }
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uriFor(ctx, f), "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            ctx.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(ctx, "Установщик не найден", Toast.LENGTH_SHORT).show()
        }
    }

    fun setAsWallpaper(ctx: Context, f: File) {
        val intent = Intent(Intent.ACTION_ATTACH_DATA)
            .setDataAndType(uriFor(ctx, f), mimeOf(f))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try {
            ctx.startActivity(Intent.createChooser(intent, "Установить как"))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(ctx, "Нет приложения для установки обоев", Toast.LENGTH_SHORT).show()
        }
    }

    fun shareFiles(ctx: Context, files: List<File>) {
        if (files.isEmpty()) return
        val uris = ArrayList(files.map { uriFor(ctx, it) })
        val base = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND)
                .setType(mimeOf(files[0]))
                .putExtra(Intent.EXTRA_STREAM, uris[0])
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE)
                .setType("*/*")
                .putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        }
        val intent = base.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try {
            ctx.startActivity(Intent.createChooser(intent, null))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(ctx, "Нечем поделиться", Toast.LENGTH_SHORT).show()
        }
    }
}

// ---------- Форматирование ----------

fun formatSize(bytes: Long): String {
    if (bytes < 1024) return "$bytes Б"
    val units = arrayOf("КБ", "МБ", "ГБ", "ТБ")
    var v = bytes / 1024.0
    var i = 0
    while (v >= 1024 && i < units.lastIndex) {
        v /= 1024
        i++
    }
    return String.format(Locale.getDefault(), if (v >= 100) "%.0f %s" else "%.1f %s", v, units[i])
}

/** Целые гигабайты в десятичной системе, как в системных настройках («71 ГБ / 256 ГБ»). */
fun formatGbWhole(bytes: Long): String = "${Math.round(bytes / 1e9)} ГБ"

fun formatDate(ms: Long): String =
    SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(Date(ms))
