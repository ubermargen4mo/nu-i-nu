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
}
