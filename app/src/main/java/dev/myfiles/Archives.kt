package dev.myfiles

import com.github.junrar.Archive
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.exception.ZipException
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.AesKeyStrength
import net.lingala.zip4j.model.enums.EncryptionMethod
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.charset.Charset

data class ArchiveEntry(val path: String, val isDir: Boolean, val size: Long, val modified: Long)

class PasswordRequiredException : IOException("Архив защищён паролем")
class WrongPasswordException(message: String = "Неверный пароль") : IOException(message)

/** Чтение, распаковка и создание архивов: zip (с паролем), 7z, rar (RAR4), tar(.gz/.bz2/.xz). */
object Archives {

    fun isZip(archive: File) = archive.name.lowercase().endsWith(".zip")

    fun list(archive: File, password: String?): List<ArchiveEntry> {
        val n = archive.name.lowercase()
        val all = when {
            n.endsWith(".zip") -> listZip(archive)
            n.endsWith(".7z") -> list7z(archive, password)
            n.endsWith(".rar") -> listRar(archive, password)
            isTar(n) -> listTar(archive)
            else -> throw IOException("Этот формат архива не поддерживается")
        }
        return all.filter { it.path.isNotEmpty() }
    }

    /**
     * only == null — распаковать всё; иначе только указанные пути (папки целиком).
     * avoidOverwrite — не затирать существующие файлы, а добавлять « (1)» к имени.
     */
    fun extract(archive: File, dest: File, only: Set<String>?, password: String?, avoidOverwrite: Boolean) {
        dest.mkdirs()
        val n = archive.name.lowercase()
        when {
            n.endsWith(".zip") -> extractZip(archive, dest, only, password, avoidOverwrite)
            n.endsWith(".7z") -> extract7z(archive, dest, only, password, avoidOverwrite)
            n.endsWith(".rar") -> extractRar(archive, dest, only, password, avoidOverwrite)
            isTar(n) -> extractTar(archive, dest, only, avoidOverwrite)
            else -> throw IOException("Этот формат архива не поддерживается")
        }
    }

    /** Создаёт zip; при непустом пароле шифрует AES-256. */
    fun compress(files: List<File>, target: File, password: String?) {
        val pw = password?.takeIf { it.isNotEmpty() }
        val params = ZipParameters()
        if (pw != null) {
            params.isEncryptFiles = true
            params.encryptionMethod = EncryptionMethod.AES
            params.aesKeyStrength = AesKeyStrength.KEY_STRENGTH_256
        }
        val z = ZipFile(target, pw?.toCharArray())
        try {
            for (f in files) {
                if (f.isDirectory) z.addFolder(f, params) else z.addFile(f, params)
            }
        } catch (e: Exception) {
            z.close()
            target.delete()
            throw e
        }
        z.close()
    }

    /** Удаляет записи (папки целиком) из zip. */
    fun deleteFromZip(archive: File, paths: Set<String>, password: String?) {
        openZip(archive, password).use { z ->
            val names = z.fileHeaders.filter { wanted(norm(it.fileName), paths) }.map { it.fileName }
            if (names.isNotEmpty()) z.removeFiles(names)
        }
    }

    /** Добавляет файлы и папки в zip внутрь папки [folder] архива ("" — в корень). Одноимённые записи заменяются. */
    fun addFiles(archive: File, files: List<File>, folder: String, password: String?) {
        openZip(archive, password).use { z ->
            val pw = password?.takeIf { it.isNotEmpty() }
            val encrypted = z.fileHeaders.any { it.isEncrypted }
            val params = ZipParameters()
            if (folder.isNotEmpty()) params.rootFolderNameInZip = folder
            if (encrypted && pw != null) {
                params.isEncryptFiles = true
                params.encryptionMethod = EncryptionMethod.AES
                params.aesKeyStrength = AesKeyStrength.KEY_STRENGTH_256
            }
            try {
                for (f in files) if (f.isDirectory) z.addFolder(f, params) else z.addFile(f, params)
            } catch (e: ZipException) {
                throw mapZip(e, password)
            }
        }
    }

    /** Создаёт пустую папку [name] внутри папки [parent] архива. */
    fun createFolder(archive: File, parent: String, name: String, password: String?) {
        val base = java.nio.file.Files.createTempDirectory("zipdir").toFile()
        try {
            val d = File(base, name)
            d.mkdirs()
            addFiles(archive, listOf(d), parent, password)
        } finally {
            base.deleteRecursively()
        }
    }

    /** Переименовывает запись (папку вместе с содержимым) в zip. */
    fun renameInZip(archive: File, path: String, newName: String, password: String?) {
        if (newName.isBlank() || '/' in newName) throw IOException("Недопустимое имя")
        openZip(archive, password).use { z ->
            val parent = path.substringBeforeLast('/', "")
            val newPath = if (parent.isEmpty()) newName else "$parent/$newName"
            val map = LinkedHashMap<String, String>()
            for (h in z.fileHeaders) {
                val p = norm(h.fileName)
                if (p == path || p.startsWith("$path/")) {
                    val renamed = newPath + p.removePrefix(path)
                    map[h.fileName] = if (h.isDirectory) "$renamed/" else renamed
                }
            }
            if (map.isEmpty()) throw IOException("Запись не найдена")
            if (z.fileHeaders.any { norm(it.fileName) == newPath }) throw IOException("«$newName» уже есть в архиве")
            z.renameFiles(map)
        }
    }

    // ---------- общее ----------

    private fun isTar(lowerName: String) = listOf(".tar", ".tar.gz", ".tgz", ".tar.bz2", ".tbz2", ".tar.xz", ".txz")
        .any { lowerName.endsWith(it) }

    private fun norm(p: String): String = p.replace('\\', '/').trim('/')

    private fun wanted(path: String, only: Set<String>?): Boolean =
        only == null || only.any { path == it || path.startsWith("$it/") }

    private fun writeEntry(
        dest: File,
        path: String,
        isDir: Boolean,
        modified: Long,
        avoidOverwrite: Boolean,
        produce: ((OutputStream) -> Unit)?,
    ) {
        var target = File(dest, path)
        // Защита от путей вида ../../x внутри архива (zip-slip)
        if (!target.canonicalPath.startsWith(dest.canonicalPath + File.separator)) {
            throw IOException("Небезопасный путь в архиве: $path")
        }
        if (isDir) {
            target.mkdirs()
            return
        }
        target.parentFile?.mkdirs()
        if (avoidOverwrite && target.exists()) {
            target = FileOps.uniqueTarget(target.parentFile ?: dest, target.name)
        }
        FileOutputStream(target).use { out -> produce?.invoke(out) }
        if (modified > 0) target.setLastModified(modified)
    }

    // ---------- zip (zip4j) ----------

    /** Старые архивы из Windows часто хранят имена в cp866: если в UTF-8 есть «�», читаем как IBM866. */
    private fun openZip(f: File, password: String?): ZipFile {
        val probe = ZipFile(f)
        val garbled = try {
            probe.fileHeaders.any { '�' in it.fileName }
        } finally {
            probe.close()
        }
        val z = ZipFile(f, password?.toCharArray())
        if (garbled) z.charset = Charset.forName("IBM866")
        return z
    }

    private fun mapZip(e: ZipException, password: String?): Exception = when {
        e.type == ZipException.Type.WRONG_PASSWORD -> WrongPasswordException()
        password != null && e.type == ZipException.Type.CHECKSUM_MISMATCH -> WrongPasswordException()
        else -> e
    }

    private fun listZip(f: File): List<ArchiveEntry> = openZip(f, null).use { z ->
        z.fileHeaders.map { h ->
            ArchiveEntry(
                norm(h.fileName),
                h.isDirectory,
                h.uncompressedSize.coerceAtLeast(0L),
                h.lastModifiedTimeEpoch.coerceAtLeast(0L),
            )
        }
    }

    private fun extractZip(f: File, dest: File, only: Set<String>?, password: String?, avoid: Boolean) {
        openZip(f, password).use { z ->
            val headers = z.fileHeaders
            val needsPassword = headers.any { it.isEncrypted && !it.isDirectory && wanted(norm(it.fileName), only) }
            if (needsPassword && password == null) throw PasswordRequiredException()
            try {
                for (h in headers) {
                    val p = norm(h.fileName)
                    if (p.isEmpty() || !wanted(p, only)) continue
                    if (h.isDirectory) {
                        writeEntry(dest, p, true, 0L, avoid, null)
                    } else {
                        writeEntry(dest, p, false, h.lastModifiedTimeEpoch, avoid) { out ->
                            z.getInputStream(h).use { it.copyTo(out) }
                        }
                    }
                }
            } catch (e: ZipException) {
                throw mapZip(e, password)
            }
        }
    }

    // ---------- 7z ----------

    private fun open7z(f: File, password: String?): SevenZFile = try {
        if (password == null) SevenZFile(f) else SevenZFile(f, password.toCharArray())
    } catch (e: org.apache.commons.compress.PasswordRequiredException) {
        throw PasswordRequiredException()
    } catch (e: IOException) {
        if (password != null) throw WrongPasswordException("Неверный пароль или повреждённый архив") else throw e
    }

    private fun list7z(f: File, password: String?): List<ArchiveEntry> = open7z(f, password).use { sz ->
        val out = mutableListOf<ArchiveEntry>()
        var e = sz.nextEntry
        while (e != null) {
            val mod = if (e.hasLastModifiedDate) e.lastModifiedDate.time else 0L
            out += ArchiveEntry(norm(e.name), e.isDirectory, e.size.coerceAtLeast(0L), mod)
            e = sz.nextEntry
        }
        out
    }

    private fun extract7z(f: File, dest: File, only: Set<String>?, password: String?, avoid: Boolean) {
        open7z(f, password).use { sz ->
            try {
                var e = sz.nextEntry
                while (e != null) {
                    val entry = e
                    val p = norm(entry.name)
                    if (p.isNotEmpty() && wanted(p, only)) {
                        val mod = if (entry.hasLastModifiedDate) entry.lastModifiedDate.time else 0L
                        if (entry.isDirectory) {
                            writeEntry(dest, p, true, mod, avoid, null)
                        } else {
                            writeEntry(dest, p, false, mod, avoid) { out ->
                                sz.getInputStream(entry).use { it.copyTo(out) }
                            }
                        }
                    }
                    e = sz.nextEntry
                }
            } catch (e: org.apache.commons.compress.PasswordRequiredException) {
                throw PasswordRequiredException()
            } catch (e: PasswordRequiredException) {
                throw e
            } catch (e: IOException) {
                if (password != null) throw WrongPasswordException("Неверный пароль или повреждённый архив") else throw e
            }
        }
    }

    // ---------- tar ----------

    private fun tarStream(f: File): TarArchiveInputStream {
        val raw = BufferedInputStream(FileInputStream(f))
        val n = f.name.lowercase()
        val s: InputStream = when {
            n.endsWith(".gz") || n.endsWith(".tgz") -> GzipCompressorInputStream(raw)
            n.endsWith(".bz2") || n.endsWith(".tbz2") -> BZip2CompressorInputStream(raw)
            n.endsWith(".xz") || n.endsWith(".txz") -> XZCompressorInputStream(raw)
            else -> raw
        }
        return TarArchiveInputStream(s)
    }

    private fun listTar(f: File): List<ArchiveEntry> = tarStream(f).use { t ->
        val out = mutableListOf<ArchiveEntry>()
        var e = t.nextEntry
        while (e != null) {
            if (e.isDirectory || e.isFile) {
                out += ArchiveEntry(norm(e.name), e.isDirectory, e.size.coerceAtLeast(0L), e.modTime?.time ?: 0L)
            }
            e = t.nextEntry
        }
        out
    }

    private fun extractTar(f: File, dest: File, only: Set<String>?, avoid: Boolean) {
        tarStream(f).use { t ->
            var e = t.nextEntry
            while (e != null) {
                val p = norm(e.name)
                if (p.isNotEmpty() && wanted(p, only)) {
                    val mod = e.modTime?.time ?: 0L
                    when {
                        e.isDirectory -> writeEntry(dest, p, true, mod, avoid, null)
                        e.isFile -> writeEntry(dest, p, false, mod, avoid) { out -> t.copyTo(out) }
                    }
                }
                e = t.nextEntry
            }
        }
    }

    // ---------- rar (junrar поддерживает RAR4, но не RAR5) ----------

    private fun <T> rar(f: File, password: String?, block: (Archive) -> T): T {
        try {
            val archive = if (password == null) Archive(f) else Archive(f, password)
            return archive.use(block)
        } catch (e: IOException) {
            throw e
        } catch (e: Exception) {
            val msg = e.message.orEmpty()
            if (e.javaClass.simpleName.contains("V5")) throw IOException("Формат RAR5 не поддерживается")
            if (msg.contains("assword", ignoreCase = true)) {
                throw if (password == null) PasswordRequiredException() else WrongPasswordException()
            }
            throw IOException(msg.ifEmpty { e.javaClass.simpleName })
        }
    }

    private fun listRar(f: File, password: String?): List<ArchiveEntry> = rar(f, password) { a ->
        a.fileHeaders.map { h ->
            ArchiveEntry(norm(h.fileName), h.isDirectory, h.fullUnpackSize.coerceAtLeast(0L), h.mTime?.time ?: 0L)
        }
    }

    private fun extractRar(f: File, dest: File, only: Set<String>?, password: String?, avoid: Boolean) {
        rar(f, password) { a ->
            for (h in a.fileHeaders) {
                val p = norm(h.fileName)
                if (p.isEmpty() || !wanted(p, only)) continue
                val mod = h.mTime?.time ?: 0L
                if (h.isDirectory) {
                    writeEntry(dest, p, true, mod, avoid, null)
                } else {
                    writeEntry(dest, p, false, mod, avoid) { out -> a.extractFile(h, out) }
                }
            }
        }
    }
}
