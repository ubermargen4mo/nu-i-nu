package dev.myfiles

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import java.io.File

/** Выбор встроенного просмотрщика по типу файла и общие помощники для них. */
object Viewers {
    const val EXTRA_PATH = "dev.myfiles.path"
    private const val EXTRA_SORT = "dev.myfiles.sort"
    private const val EXTRA_ASC = "dev.myfiles.asc"
    private const val EXTRA_HIDDEN = "dev.myfiles.hidden"

    /** Есть ли для файла включённый встроенный просмотрщик. */
    fun hasInternal(ctx: Context, kind: Kind): Boolean = when (kind) {
        Kind.ARCHIVE -> true
        Kind.IMAGE, Kind.VIDEO, Kind.AUDIO, Kind.TEXT -> ViewerPrefs.useInternal(ctx, kind)
        else -> false
    }

    /** Открывает файл во встроенном просмотрщике, а если такого нет — в стороннем приложении. */
    fun open(ctx: Context, file: File, sortBy: SortBy, ascending: Boolean, showHidden: Boolean) {
        if (Root.use(file)) {
            // файл в защищённом каталоге: копируем в кэш через root и открываем копию
            var staged: File? = null
            Root.runBackground({ staged = Root.stage(ctx, file) ?: error("stage") }) { ok ->
                val f = staged
                if (ok && f != null) open(ctx, f, sortBy, ascending, showHidden)
                else android.widget.Toast.makeText(ctx, "Не удалось прочитать файл через root", android.widget.Toast.LENGTH_SHORT).show()
            }
            return
        }
        val kind = Kind.fromName(file.name)
        if (kind != Kind.ARCHIVE && !ViewerPrefs.useInternal(ctx, kind)) {
            FileOps.openFile(ctx, file)
            return
        }
        val target: Class<*>? = when (kind) {
            Kind.IMAGE -> ImageViewerActivity::class.java
            Kind.VIDEO -> VideoPlayerActivity::class.java
            Kind.AUDIO -> MusicPlayerActivity::class.java
            Kind.TEXT -> TextEditorActivity::class.java
            Kind.ARCHIVE -> ArchiveActivity::class.java
            else -> null
        }
        if (target == null) {
            FileOps.openFile(ctx, file)
            return
        }
        ctx.startActivity(
            Intent(ctx, target)
                .putExtra(EXTRA_PATH, file.absolutePath)
                .putExtra(EXTRA_SORT, sortBy.name)
                .putExtra(EXTRA_ASC, ascending)
                .putExtra(EXTRA_HIDDEN, showHidden)
        )
    }

    class Playlist(val files: List<File>, val index: Int)

    /** Файлы того же типа из той же папки в том же порядке, что и в проводнике. */
    fun playlist(intent: Intent, kind: Kind): Playlist? {
        val path = intent.getStringExtra(EXTRA_PATH) ?: return null
        val file = File(path)
        val sort = SortBy.entries.firstOrNull { it.name == intent.getStringExtra(EXTRA_SORT) } ?: SortBy.NAME
        val asc = intent.getBooleanExtra(EXTRA_ASC, true)
        val hidden = intent.getBooleanExtra(EXTRA_HIDDEN, false)
        val dir = file.parentFile ?: return Playlist(listOf(file), 0)
        val list = FileOps.list(dir, hidden, sort, asc).filter { it.kind == kind }.map { it.file }
        val idx = list.indexOfFirst { it.path == file.path }
        return if (idx < 0) Playlist(listOf(file), 0) else Playlist(list, idx)
    }

    fun mediaItem(f: File): MediaItem =
        MediaItem.Builder()
            .setUri(Uri.fromFile(f))
            .setMediaId(f.absolutePath)
            .setMediaMetadata(MediaMetadata.Builder().setTitle(f.nameWithoutExtension).build())
            .build()

    fun setImmersive(activity: Activity, on: Boolean) {
        val c = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
        c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (on) c.hide(WindowInsetsCompat.Type.systemBars()) else c.show(WindowInsetsCompat.Type.systemBars())
    }
}

fun formatTime(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}
