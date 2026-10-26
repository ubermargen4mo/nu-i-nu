package dev.myfiles

import android.database.Cursor
import android.database.MatrixCursor
import android.os.CancellationSignal
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.os.StatFs
import android.provider.DocumentsContract.Document
import android.provider.DocumentsContract.Root
import android.provider.DocumentsProvider
import android.webkit.MimeTypeMap
import java.io.File
import java.io.FileNotFoundException

/**
 * Показывает память устройства в системном окне выбора файлов (браузеры, мессенджеры и т. д.).
 * Идентификатор документа — абсолютный путь. Вызывать провайдер может только система (MANAGE_DOCUMENTS).
 */
class ExplorerDocumentsProvider : DocumentsProvider() {

    private val base: File get() = Environment.getExternalStorageDirectory()

    private val rootColumns = arrayOf(
        Root.COLUMN_ROOT_ID, Root.COLUMN_FLAGS, Root.COLUMN_ICON, Root.COLUMN_TITLE, Root.COLUMN_SUMMARY,
        Root.COLUMN_DOCUMENT_ID, Root.COLUMN_AVAILABLE_BYTES, Root.COLUMN_MIME_TYPES,
    )
    private val docColumns = arrayOf(
        Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_SIZE,
        Document.COLUMN_MIME_TYPE, Document.COLUMN_LAST_MODIFIED, Document.COLUMN_FLAGS,
    )

    override fun onCreate(): Boolean = true

    override fun queryRoots(projection: Array<out String>?): Cursor {
        val c = MatrixCursor(projection ?: rootColumns)
        val root = base
        c.newRow().apply {
            add(Root.COLUMN_ROOT_ID, "files")
            add(Root.COLUMN_FLAGS, Root.FLAG_LOCAL_ONLY or Root.FLAG_SUPPORTS_CREATE or Root.FLAG_SUPPORTS_IS_CHILD)
            add(Root.COLUMN_ICON, R.mipmap.ic_launcher)
            add(Root.COLUMN_TITLE, "Файлы")
            add(Root.COLUMN_SUMMARY, "Память устройства")
            add(Root.COLUMN_DOCUMENT_ID, root.absolutePath)
            add(Root.COLUMN_AVAILABLE_BYTES, runCatching { StatFs(root.path).availableBytes }.getOrDefault(0L))
            add(Root.COLUMN_MIME_TYPES, "*/*")
        }
        return c
    }

    /** Файл по идентификатору; всё за пределами хранилища недоступно. */
    private fun fileOf(id: String): File {
        val f = File(id).canonicalFile
        val root = base.canonicalFile
        if (f.path != root.path && !f.path.startsWith(root.path + File.separator)) {
            throw FileNotFoundException("Вне хранилища: $id")
        }
        return f
    }

    private fun mimeOf(f: File): String {
        if (f.isDirectory) return Document.MIME_TYPE_DIR
        val ext = f.name.substringAfterLast('.', "").lowercase()
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
    }

    private fun addDoc(c: MatrixCursor, f: File) {
        var flags = 0
        if (f.isDirectory) {
            if (f.canWrite()) flags = flags or Document.FLAG_DIR_SUPPORTS_CREATE
        } else if (f.canWrite()) {
            flags = flags or Document.FLAG_SUPPORTS_WRITE
        }
        if (f.canWrite() && f.path != base.path) flags = flags or Document.FLAG_SUPPORTS_DELETE
        c.newRow().apply {
            add(Document.COLUMN_DOCUMENT_ID, f.absolutePath)
            add(Document.COLUMN_DISPLAY_NAME, f.name.ifEmpty { "Память устройства" })
            add(Document.COLUMN_SIZE, if (f.isFile) f.length() else null)
            add(Document.COLUMN_MIME_TYPE, mimeOf(f))
            add(Document.COLUMN_LAST_MODIFIED, f.lastModified())
            add(Document.COLUMN_FLAGS, flags)
        }
    }

    override fun queryDocument(documentId: String, projection: Array<out String>?): Cursor {
        val c = MatrixCursor(projection ?: docColumns)
        addDoc(c, fileOf(documentId))
        return c
    }

    override fun queryChildDocuments(parentDocumentId: String, projection: Array<out String>?, sortOrder: String?): Cursor {
        val c = MatrixCursor(projection ?: docColumns)
        val dir = fileOf(parentDocumentId)
        dir.listFiles()
            ?.filter { !it.name.startsWith(".trash_") }
            ?.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
            ?.forEach { addDoc(c, it) }
        return c
    }

    override fun isChildDocument(parentDocumentId: String, documentId: String): Boolean = runCatching {
        val p = fileOf(parentDocumentId).path
        val d = fileOf(documentId).path
        d == p || d.startsWith(p + File.separator)
    }.getOrDefault(false)

    override fun openDocument(documentId: String, mode: String, signal: CancellationSignal?): ParcelFileDescriptor {
        val f = fileOf(documentId)
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.parseMode(mode))
    }

    override fun createDocument(parentDocumentId: String, mimeType: String, displayName: String): String {
        val dir = fileOf(parentDocumentId)
        val safe = displayName.replace('/', '_').ifBlank { "file" }
        var target = File(dir, safe)
        var n = 1
        val stem = safe.substringBeforeLast('.', safe)
        val ext = safe.substringAfterLast('.', "").let { if (it.isEmpty() || it == safe) "" else ".$it" }
        while (target.exists()) target = File(dir, "$stem ($n)$ext").also { n++ }
        val ok = if (mimeType == Document.MIME_TYPE_DIR) target.mkdir() else target.createNewFile()
        if (!ok) throw FileNotFoundException("Не удалось создать $safe")
        return target.absolutePath
    }

    override fun deleteDocument(documentId: String) {
        val f = fileOf(documentId)
        if (f.path == base.canonicalPath) throw FileNotFoundException("Корень удалять нельзя")
        if (!f.deleteRecursively()) throw FileNotFoundException("Не удалось удалить")
    }
}
