package dev.myfiles

import android.content.ClipData
import android.content.Intent
import android.webkit.MimeTypeMap
import java.io.File

/** Запрос выбора файла от другого приложения (ACTION_GET_CONTENT / OPEN_DOCUMENT / PICK). */
class PickRequest(val multiple: Boolean, private val patterns: List<String>, val tree: Boolean = false) {

    fun accepts(file: File): Boolean = acceptsName(file.name)

    fun acceptsName(name: String): Boolean {
        if (patterns.isEmpty() || patterns.any { it == "*/*" || it == "*" }) return true
        val ext = name.substringAfterLast('.', "").lowercase()
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: return false
        return patterns.any { p ->
            if (p.endsWith("/*")) mime.startsWith(p.dropLast(1)) else mime.equals(p, ignoreCase = true)
        }
    }

    companion object {
        fun from(intent: Intent?): PickRequest? {
            val action = intent?.action ?: return null
            if (action == Intent.ACTION_OPEN_DOCUMENT_TREE) return PickRequest(false, emptyList(), tree = true)
            if (action != Intent.ACTION_GET_CONTENT && action != Intent.ACTION_OPEN_DOCUMENT && action != Intent.ACTION_PICK) {
                return null
            }
            val list = ArrayList<String>()
            intent.getStringArrayExtra(Intent.EXTRA_MIME_TYPES)?.let { list += it }
            if (list.isEmpty()) intent.type?.let { list += it.split(',', ' ').filter { s -> s.isNotBlank() } }
            return PickRequest(intent.getBooleanExtra(Intent.EXTRA_ALLOW_MULTIPLE, false), list)
        }

        /** Результат для вызывающего приложения: content:// через FileProvider с временным доступом. */
        fun resultIntent(ctx: android.content.Context, files: List<File>): Intent {
            val uris = files.map {
                androidx.core.content.FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", it)
            }
            val data = Intent()
            data.data = uris.first()
            val clip = ClipData.newRawUri("files", uris.first())
            uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
            data.clipData = clip
            data.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            return data
        }

        /** Результат выбора папки: дерево нашего DocumentsProvider с доступом на чтение и запись. */
        fun treeResult(ctx: android.content.Context, dir: File): Intent {
            val uri = android.provider.DocumentsContract.buildTreeDocumentUri(
                "${ctx.packageName}.documents", dir.absolutePath,
            )
            return Intent().setData(uri).addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or Intent.FLAG_GRANT_PREFIX_URI_PERMISSION,
            )
        }
    }
}
