package dev.myfiles

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Значок приложения для папок вида Android/data/<пакет>, Android/obb/<пакет>, Android/media/<пакет>.
 */
object AppIcons {
    private val cache = LruCache<String, Any>(400)
    private val NONE = Any()

    private fun isAppDataParent(parent: File?): Boolean {
        val p = parent?.absolutePath ?: return false
        return p.endsWith("/Android/data") || p.endsWith("/Android/obb") || p.endsWith("/Android/media")
    }

    suspend fun forFolder(ctx: Context, dir: File): ImageBitmap? {
        if (!isAppDataParent(dir.parentFile)) return null
        val pkg = dir.name
        if ('.' !in pkg) return null
        return forPackage(ctx, pkg)
    }

    suspend fun forPackage(ctx: Context, pkg: String): ImageBitmap? {
        cache.get(pkg)?.let { return it as? ImageBitmap }
        val bmp = withContext(Dispatchers.IO) {
            runCatching {
                val d = ctx.packageManager.getApplicationIcon(pkg)
                val size = 96
                val b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
                val c = Canvas(b)
                d.setBounds(0, 0, size, size)
                d.draw(c)
                b.asImageBitmap()
            }.getOrNull()
        }
        cache.put(pkg, bmp ?: NONE)
        return bmp
    }

    /** Значок приложения из самого APK-файла. */
    suspend fun forApk(ctx: Context, file: File): ImageBitmap? {
        val key = "apk:${file.absolutePath}:${file.lastModified()}"
        cache.get(key)?.let { return it as? ImageBitmap }
        val bmp = withContext(Dispatchers.IO) {
            runCatching {
                val pm = ctx.packageManager
                val info = pm.getPackageArchiveInfo(file.absolutePath, 0) ?: return@runCatching null
                val ai = info.applicationInfo ?: return@runCatching null
                ai.sourceDir = file.absolutePath
                ai.publicSourceDir = file.absolutePath
                val d = ai.loadIcon(pm)
                val size = 96
                val b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
                d.setBounds(0, 0, size, size)
                d.draw(Canvas(b))
                b.asImageBitmap()
            }.getOrNull()
        }
        cache.put(key, bmp ?: NONE)
        return bmp
    }

    /** Обложка трека: встроенная в файл, иначе cover/folder/front.jpg|png рядом. */
    suspend fun forAudio(file: File): ImageBitmap? {
        val key = "aud:${file.absolutePath}:${file.lastModified()}"
        cache.get(key)?.let { return it as? ImageBitmap }
        val bmp = withContext(Dispatchers.IO) {
            runCatching {
                var bytes: ByteArray? = null
                val r = android.media.MediaMetadataRetriever()
                try {
                    r.setDataSource(file.absolutePath)
                    bytes = r.embeddedPicture
                } finally {
                    runCatching { r.release() }
                }
                if (bytes == null) {
                    val dir = file.parentFile
                    val names = listOf("cover", "folder", "front", "album", "albumart")
                    val exts = listOf("jpg", "jpeg", "png", "webp")
                    outer@ for (n in names) for (e in exts) for (v in listOf(n, n.replaceFirstChar { it.uppercase() })) {
                        val f = File(dir, "$v.$e")
                        if (f.isFile && f.length() < 8_000_000) { bytes = f.readBytes(); break@outer }
                    }
                }
                val data = bytes ?: return@runCatching null
                val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                android.graphics.BitmapFactory.decodeByteArray(data, 0, data.size, o)
                var sample = 1
                while (o.outWidth / sample > 256 || o.outHeight / sample > 256) sample *= 2
                android.graphics.BitmapFactory.decodeByteArray(
                    data, 0, data.size,
                    android.graphics.BitmapFactory.Options().apply { inSampleSize = sample },
                )?.asImageBitmap()
            }.getOrNull()
        }
        cache.put(key, bmp ?: NONE)
        return bmp
    }
}
