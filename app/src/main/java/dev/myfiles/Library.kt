package dev.myfiles

import android.content.Context
import android.os.StatFs
import android.provider.MediaStore
import java.io.File

/** Запросы к MediaStore для вкладки «Библиотека» и сводки на главном экране. */
object Library {

    data class Folder(val dir: File, val count: Int, val cover: File, val newest: Long)

    private val filesUri get() = MediaStore.Files.getContentUri("external")
    private const val DATA = MediaStore.Files.FileColumns.DATA
    private const val SIZE = MediaStore.Files.FileColumns.SIZE
    private const val MODIFIED = MediaStore.Files.FileColumns.DATE_MODIFIED
    private const val MEDIA_TYPE = MediaStore.Files.FileColumns.MEDIA_TYPE
    private const val MIME = MediaStore.Files.FileColumns.MIME_TYPE

    /** Путь содержит скрытую папку или файл (сегмент, начинающийся с точки). */
    private fun isHidden(path: String) = path.contains("/.")

    /**
     * (занято, всего). Для основной памяти берём то же, что показывает системная «Память»:
     * заводской объём (256 ГБ, а не размер раздела данных) и «занято = всего − свободно».
     */
    fun storageStats(ctx: Context, root: File): Pair<Long, Long> {
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            runCatching {
                val m = ctx.getSystemService(Context.STORAGE_STATS_SERVICE) as android.app.usage.StorageStatsManager
                val total = m.getTotalBytes(android.os.storage.StorageManager.UUID_DEFAULT)
                val free = m.getFreeBytes(android.os.storage.StorageManager.UUID_DEFAULT)
                if (total > 0) return (total - free).coerceAtLeast(0L) to total
            }
        }
        return runCatching {
            val st = StatFs(root.path)
            val total = st.blockCountLong * st.blockSizeLong
            val free = st.availableBlocksLong * st.blockSizeLong
            (total - free) to total
        }.getOrDefault(0L to 0L)
    }

    /** Сколько файлов раздела и сколько они занимают (скрытые не считаются — их нет и в самом разделе). */
    data class Stat(val count: Int, val bytes: Long)

    fun stat(ctx: Context, kind: LibKind): Stat {
        val (selection, args) = filterFor(kind)
        var count = 0
        var bytes = 0L
        runCatching {
            ctx.contentResolver.query(filesUri, arrayOf(DATA, SIZE), selection, args, null)?.use { c ->
                while (c.moveToNext()) {
                    val path = c.getString(0) ?: continue
                    if (isHidden(path)) continue
                    count++
                    bytes += c.getLong(1)
                }
            }
        }
        return Stat(count, bytes)
    }

    private fun filterFor(kind: LibKind): Pair<String, Array<String>> = when (kind) {
        LibKind.PHOTO -> "$MEDIA_TYPE=?" to arrayOf(MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE.toString())
        LibKind.AUDIO -> "$MEDIA_TYPE=?" to arrayOf(MediaStore.Files.FileColumns.MEDIA_TYPE_AUDIO.toString())
        LibKind.VIDEO -> "$MEDIA_TYPE=?" to arrayOf(MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO.toString())
        LibKind.DOCS -> {
            val exts = LibKind.docExts.toList()
            exts.joinToString(" OR ") { "$DATA LIKE ?" } to exts.map { "%.$it" }.toTypedArray()
        }
    }

    private fun kindFiles(ctx: Context, kind: LibKind): List<Pair<File, Long>> {
        val (selection, args) = filterFor(kind)
        val out = ArrayList<Pair<File, Long>>()
        runCatching {
            ctx.contentResolver.query(filesUri, arrayOf(DATA, MODIFIED), selection, args, null)?.use { c ->
                while (c.moveToNext()) {
                    val path = c.getString(0) ?: continue
                    if (isHidden(path)) continue
                    out += File(path) to c.getLong(1) * 1000
                }
            }
        }
        return out
    }

    /** Папки с файлами раздела; сверху — те, где файлы менялись последними. */
    fun folders(ctx: Context, kind: LibKind): List<Folder> =
        kindFiles(ctx, kind)
            .groupBy { it.first.parentFile ?: File("/") }
            .map { (dir, list) ->
                val newest = list.maxBy { it.second }
                Folder(dir, list.size, newest.first, newest.second)
            }
            .sortedByDescending { it.newest }

    private fun query(
        ctx: Context,
        selection: String,
        args: Array<String>,
        order: String,
        limit: Int,
    ): List<FileItem> {
        val out = ArrayList<FileItem>()
        runCatching {
            ctx.contentResolver.query(filesUri, arrayOf(DATA), selection, args, order)?.use { c ->
                while (c.moveToNext() && out.size < limit) {
                    val path = c.getString(0) ?: continue
                    if (isHidden(path)) continue
                    val f = File(path)
                    if (f.isFile) out += FileOps.toItem(f)
                }
            }
        }
        return out
    }

    /** Файлы, изменённые за последние [days] дней (без служебных данных приложений). */
    fun recent(ctx: Context, days: Int = 14, limit: Int = 300): List<FileItem> {
        val since = System.currentTimeMillis() / 1000 - days * 86400L
        return query(
            ctx,
            "$MODIFIED>? AND $MIME IS NOT NULL AND $DATA NOT LIKE ?",
            arrayOf(since.toString(), "%/Android/%"),
            "$MODIFIED DESC",
            limit,
        )
    }

    /** Самые большие файлы (от 10 МБ) — кандидаты на очистку. */
    fun large(ctx: Context, minBytes: Long = 10L * 1024 * 1024, limit: Int = 100): List<FileItem> =
        query(
            ctx,
            "$SIZE>? AND $MIME IS NOT NULL AND $DATA NOT LIKE ?",
            arrayOf(minBytes.toString(), "%/Android/%"),
            "$SIZE DESC",
            limit,
        )
}
