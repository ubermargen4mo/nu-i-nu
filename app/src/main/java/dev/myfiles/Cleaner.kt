package dev.myfiles

import android.app.AppOpsManager
import android.app.usage.StorageStatsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Process
import android.os.UserHandle
import android.os.storage.StorageManager
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Сбор данных для экрана «Очистка» и сама очистка кэша. */
object Cleaner {
    class AppInfo(val pkg: String, val name: String, val size: Long, val cache: Long, val lastUsed: Long, val user: Boolean)

    class Cats(val photo: Long, val video: Long, val audio: Long, val docs: Long, val archives: Long, val other: Long)

    class Data(
        val free: Long,
        val total: Long,
        val cats: Cats,
        /** null — нет доступа к статистике использования. */
        val apps: List<AppInfo>?,
        val large: List<FileItem>,
        val largeTotal: Long,
    )

    const val UNUSED_DAYS = 30

    fun hasUsageAccess(ctx: Context): Boolean = runCatching {
        val ops = ctx.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName) ==
            AppOpsManager.MODE_ALLOWED
    }.getOrDefault(false)

    suspend fun scan(ctx: Context, root: File): Data = withContext(Dispatchers.IO) {
        val (used, total) = Library.storageStats(ctx, root)
        val large = Library.large(ctx)
        Data(
            free = (total - used).coerceAtLeast(0L),
            total = total,
            cats = categories(ctx),
            apps = if (hasUsageAccess(ctx)) apps(ctx) else null,
            large = large,
            largeTotal = large.sumOf { it.size },
        )
    }

    private fun categories(ctx: Context): Cats {
        var photo = 0L; var video = 0L; var audio = 0L; var docs = 0L; var archives = 0L; var other = 0L
        runCatching {
            val uri = MediaStore.Files.getContentUri("external")
            ctx.contentResolver.query(
                uri,
                arrayOf(
                    MediaStore.Files.FileColumns.DATA,
                    MediaStore.Files.FileColumns.SIZE,
                    MediaStore.Files.FileColumns.MEDIA_TYPE,
                ),
                "${MediaStore.Files.FileColumns.SIZE}>0", null, null,
            )?.use { c ->
                while (c.moveToNext()) {
                    val path = c.getString(0) ?: continue
                    if (path.contains("/Android/")) continue
                    val size = c.getLong(1)
                    when (c.getInt(2)) {
                        MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE -> photo += size
                        MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO -> video += size
                        MediaStore.Files.FileColumns.MEDIA_TYPE_AUDIO -> audio += size
                        else -> {
                            val name = path.substringAfterLast('/')
                            when {
                                Kind.fromName(name) == Kind.ARCHIVE -> archives += size
                                LibKind.DOCS.matches(name) -> docs += size
                                else -> other += size
                            }
                        }
                    }
                }
            }
        }
        return Cats(photo, video, audio, docs, archives, other)
    }

    private fun apps(ctx: Context): List<AppInfo> {
        val pm = ctx.packageManager
        val stats = ctx.getSystemService(Context.STORAGE_STATS_SERVICE) as StorageStatsManager
        val usage = ctx.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val now = System.currentTimeMillis()
        val last = runCatching { usage.queryAndAggregateUsageStats(now - 365L * 86_400_000, now) }.getOrNull().orEmpty()
        val out = ArrayList<AppInfo>()
        for (ai in pm.getInstalledApplications(0)) {
            if (ai.packageName == ctx.packageName) continue
            val st = runCatching {
                stats.queryStatsForPackage(StorageManager.UUID_DEFAULT, ai.packageName, UserHandle.getUserHandleForUid(ai.uid))
            }.getOrNull() ?: continue
            val sys = ai.flags and ApplicationInfo.FLAG_SYSTEM != 0
            val updated = ai.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP != 0
            out += AppInfo(
                pkg = ai.packageName,
                name = pm.getApplicationLabel(ai).toString(),
                size = st.appBytes + st.dataBytes,
                cache = st.cacheBytes,
                lastUsed = last[ai.packageName]?.lastTimeUsed ?: 0L,
                user = !sys || updated,
            )
        }
        return out
    }

    /** Очищает кэш. Чужие кэши — только через root; свой — всегда. Возвращает true, если чистили и чужое. */
    suspend fun clearCaches(ctx: Context): Boolean = withContext(Dispatchers.IO) {
        ctx.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
        ctx.externalCacheDir?.listFiles()?.forEach { it.deleteRecursively() }
        if (!Root.enabled) return@withContext false
        // Системная очистка кэшей всех приложений; запасной вариант — удалить каталоги cache напрямую
        val r = Root.exec("pm trim-caches 1000000000000", 120)
        if (!r.ok) {
            Root.exec(
                "rm -rf /data/data/*/cache/* /data/data/*/code_cache/* " +
                    "/storage/emulated/0/Android/data/*/cache/*",
                120,
            )
        }
        true
    }
}
