package dev.myfiles

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.MediaStore
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.concurrent.Executors

/** Одна песня из индекса MediaStore: название, исполнитель и альбом берутся из тегов, а не из имени файла. */
data class Song(
    val path: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val added: Long,
    /** Номер трека из тегов (у многодисковых — диск*1000+трек), 0 — не указан. */
    val track: Int = 0,
)

object MusicLibrary {
    private fun clean(s: String?): String =
        s?.trim()?.takeIf { it.isNotEmpty() && it != "<unknown>" }.orEmpty()

    /** Вся музыка устройства; новые файлы сверху. */
    suspend fun scan(ctx: Context): List<Song> = withContext(Dispatchers.IO) {
        val out = ArrayList<Song>()
        val a = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val proj = arrayOf(
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.TRACK,
        )
        runCatching {
            ctx.contentResolver.query(
                a, proj, "${MediaStore.Audio.Media.IS_MUSIC}!=0", null,
                "${MediaStore.Audio.Media.DATE_ADDED} DESC",
            )?.use { c ->
                while (c.moveToNext()) {
                    val path = c.getString(0) ?: continue
                    if (path.contains("/.") || path.contains("/Android/")) continue
                    val f = File(path)
                    if (!f.isFile) continue
                    out += Song(
                        path = path,
                        title = clean(c.getString(1)).ifEmpty { f.nameWithoutExtension },
                        artist = clean(c.getString(2)),
                        album = clean(c.getString(3)),
                        durationMs = c.getLong(4),
                        added = c.getLong(5),
                        track = c.getInt(6),
                    )
                }
            }
        }
        out
    }

    /** Песня по пути, если файла нет в индексе (например, только что скопирован). */
    fun fallback(path: String): Song? {
        val f = File(path)
        if (!f.isFile) return null
        return Song(path, f.nameWithoutExtension, "", "", 0L, f.lastModified() / 1000)
    }

    /** Альбомы из тегов: от двух треков, папки-«альбомы» (название = имя папки) не считаются. Внутри — по номеру трека. */
    fun tagAlbums(songs: List<Song>): List<Pair<String, List<Song>>> =
        songs.filter { it.album.isNotEmpty() }
            .groupBy { it.album }
            .filter { (name, list) ->
                list.size >= 2 &&
                    list.any { it.artist.isNotEmpty() } &&
                    !list.all { File(it.path).parentFile?.name == name }
            }
            .map { it.key to byTrack(it.value) }
            .sortedBy { it.first.lowercase() }

    private fun byTrack(list: List<Song>): List<Song> =
        if (list.none { it.track > 0 }) list
        else list.sortedWith(compareBy({ if (it.track > 0) it.track else Int.MAX_VALUE }, { it.title.lowercase() }))
}

/**
 * Альбом пользователя. Хранит только ПУТИ к файлам — сами треки не копируются:
 * один и тот же файл может лежать в любом числе альбомов.
 */
data class UserAlbum(
    val id: String,
    val name: String,
    val description: String,
    /** Путь к своей обложке (копия картинки во внутренней папке приложения) или null. */
    val cover: String?,
    val tracks: List<String>,
    /** Меняется при любой правке — сбрасывает кэш обложки. */
    val rev: Long,
)

object Albums {
    private val lock = Any()
    private val io = Executors.newSingleThreadExecutor()
    @Volatile private var app: Context? = null

    fun attach(ctx: Context) { app = ctx.applicationContext }

    private fun file(ctx: Context) = File(ctx.filesDir, "albums.json")
    private fun coverDir(ctx: Context) = File(ctx.filesDir, "album_covers").also { it.mkdirs() }

    fun newId(): String = UUID.randomUUID().toString().take(12)

    fun load(ctx: Context): List<UserAlbum> = synchronized(lock) {
        runCatching {
            val f = file(ctx)
            if (!f.isFile) return@runCatching emptyList<UserAlbum>()
            val arr = JSONArray(f.readText())
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val t = o.optJSONArray("tracks") ?: JSONArray()
                UserAlbum(
                    id = o.getString("id"),
                    name = o.optString("name"),
                    description = o.optString("description"),
                    cover = o.optString("cover").takeIf { it.isNotEmpty() },
                    tracks = (0 until t.length()).map { t.getString(it) },
                    rev = o.optLong("rev", 0L),
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun write(ctx: Context, list: List<UserAlbum>) {
        val arr = JSONArray()
        for (a in list) {
            arr.put(
                JSONObject()
                    .put("id", a.id)
                    .put("name", a.name)
                    .put("description", a.description)
                    .put("cover", a.cover ?: "")
                    .put("rev", a.rev)
                    .put("tracks", JSONArray(a.tracks)),
            )
        }
        val tmp = File(ctx.filesDir, "albums.json.tmp")
        tmp.writeText(arr.toString())
        tmp.renameTo(file(ctx))
    }

    /** Запись в фоне, строго по очереди — чтобы старое состояние не затёрло новое. */
    fun save(ctx: Context, list: List<UserAlbum>) {
        io.execute { synchronized(lock) { runCatching { write(ctx, list) } } }
    }

    /** Файл переименован или перемещён (в том числе папкой целиком) — обновляем ссылки в альбомах. */
    fun remap(oldPath: String, newPath: String) {
        val ctx = app ?: return
        TagAlbums.remap(ctx, oldPath, newPath)
        io.execute {
            synchronized(lock) {
                runCatching {
                    val list = load(ctx)
                    var changed = false
                    val out = list.map { a ->
                        if (a.tracks.none { it == oldPath || it.startsWith("$oldPath/") }) return@map a
                        changed = true
                        a.copy(
                            tracks = a.tracks.map {
                                if (it == oldPath || it.startsWith("$oldPath/")) newPath + it.removePrefix(oldPath) else it
                            },
                            rev = System.currentTimeMillis(),
                        )
                    }
                    if (changed) write(ctx, out)
                }
            }
        }
    }

    /** Копирует выбранную картинку во внутреннюю папку (уменьшив до 1024 px) и возвращает путь. */
    suspend fun saveCover(ctx: Context, albumId: String, uri: Uri, previous: String?): String? =
        withContext(Dispatchers.IO) {
            runCatching {
                val cr = ctx.contentResolver
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                var sample = 1
                while (bounds.outWidth / sample > 2048 || bounds.outHeight / sample > 2048) sample *= 2
                val bmp = cr.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
                } ?: return@runCatching null
                val scaled = if (maxOf(bmp.width, bmp.height) > 1024) {
                    val k = 1024f / maxOf(bmp.width, bmp.height)
                    Bitmap.createScaledBitmap(bmp, (bmp.width * k).toInt().coerceAtLeast(1), (bmp.height * k).toInt().coerceAtLeast(1), true)
                } else bmp
                val out = File(coverDir(ctx), "$albumId-${System.currentTimeMillis()}.jpg")
                out.outputStream().use { scaled.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                previous?.let { runCatching { File(it).delete() } }
                out.absolutePath
            }.getOrNull()
        }

    /** Небольшое превью выбранной картинки для диалога (без копирования). */
    suspend fun preview(ctx: Context, uri: Uri, maxPx: Int): ImageBitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val cr = ctx.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (bounds.outWidth / sample > maxPx * 2 || bounds.outHeight / sample > maxPx * 2) sample *= 2
            cr.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
            }?.asImageBitmap()
        }.getOrNull()
    }

    fun deleteCover(path: String?) {
        if (path != null) io.execute { runCatching { File(path).delete() } }
    }
}

/** Откуда брать обложку: своя картинка, иначе обложка первого трека, в котором она есть. */
class CoverSource(val key: String, val customFile: String?, val tracks: List<String>)

object MusicCovers {
    private val cache = LruCache<String, ImageBitmap>(60)

    private fun decodeFile(path: String, maxPx: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        var sample = 1
        while (bounds.outWidth / sample > maxPx * 2 || bounds.outHeight / sample > maxPx * 2) sample *= 2
        return BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    suspend fun load(src: CoverSource, maxPx: Int): ImageBitmap? = withContext(Dispatchers.IO) {
        val k = "${src.key}#$maxPx"
        cache.get(k)?.let { return@withContext it }
        var bmp: ImageBitmap? = null
        src.customFile?.let { f ->
            if (File(f).isFile) bmp = runCatching { decodeFile(f, maxPx)?.asImageBitmap() }.getOrNull()
        }
        if (bmp == null) {
            for (p in src.tracks.take(10)) {
                val c = Tracks.load(p, maxPx).cover
                if (c != null) { bmp = c; break }
            }
        }
        bmp?.also { cache.put(k, it) }
    }

    fun peek(src: CoverSource, maxPx: Int): ImageBitmap? = cache.get("${src.key}#$maxPx")

    /** Сбрасывает все обложки (после правки тегов файлов, когда встроенные картинки изменились). */
    fun clear() = cache.evictAll()
}

// ======================= Альбомы из тегов: правки пользователя =======================

/**
 * Правки альбома, который сам собирается из тегов (по названию альбома).
 * Теги файлов не трогаются: названия, описание, обложка, добавленные/убранные треки и порядок хранятся отдельно.
 * Ключ — исходное название альбома из тегов.
 */
data class TagAlbumEdit(
    val key: String,
    val title: String?,
    val subtitle: String?,
    val description: String,
    /** Своя обложка (копия во внутренней папке) или null. */
    val cover: String?,
    /** Треки, добавленные вручную. */
    val added: List<String>,
    /** Треки из тегов, убранные из альбома. */
    val removed: List<String>,
    /** Пользовательский порядок; пути, которых здесь нет, идут после них в обычном порядке. */
    val order: List<String>,
    val rev: Long,
)

/** Альбом из тегов с уже применёнными правками. */
class TagAlbum(
    val key: String,
    val title: String,
    val subtitle: String,
    val description: String,
    val cover: String?,
    val songs: List<Song>,
    val rev: Long,
    val edited: Boolean,
)

object TagAlbums {
    private val lock = Any()
    private val io = Executors.newSingleThreadExecutor()

    private fun file(ctx: Context) = File(ctx.filesDir, "tag_albums.json")

    fun blank(key: String) = TagAlbumEdit(key, null, null, "", null, emptyList(), emptyList(), emptyList(), 0L)

    /** Безопасное для имени файла обозначение альбома (для файла обложки). */
    fun coverId(key: String): String = "tag" + Integer.toHexString(key.hashCode())

    private fun strings(a: JSONArray?): List<String> =
        if (a == null) emptyList() else (0 until a.length()).map { a.getString(it) }

    fun load(ctx: Context): List<TagAlbumEdit> = synchronized(lock) {
        runCatching {
            val f = file(ctx)
            if (!f.isFile) return@runCatching emptyList<TagAlbumEdit>()
            val arr = JSONArray(f.readText())
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                TagAlbumEdit(
                    key = o.getString("key"),
                    title = o.optString("title").takeIf { it.isNotEmpty() },
                    subtitle = o.optString("subtitle").takeIf { it.isNotEmpty() },
                    description = o.optString("description"),
                    cover = o.optString("cover").takeIf { it.isNotEmpty() },
                    added = strings(o.optJSONArray("added")),
                    removed = strings(o.optJSONArray("removed")),
                    order = strings(o.optJSONArray("order")),
                    rev = o.optLong("rev", 0L),
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun write(ctx: Context, list: List<TagAlbumEdit>) {
        val arr = JSONArray()
        for (e in list) {
            arr.put(
                JSONObject()
                    .put("key", e.key)
                    .put("title", e.title ?: "")
                    .put("subtitle", e.subtitle ?: "")
                    .put("description", e.description)
                    .put("cover", e.cover ?: "")
                    .put("added", JSONArray(e.added))
                    .put("removed", JSONArray(e.removed))
                    .put("order", JSONArray(e.order))
                    .put("rev", e.rev),
            )
        }
        val tmp = File(ctx.filesDir, "tag_albums.json.tmp")
        tmp.writeText(arr.toString())
        tmp.renameTo(file(ctx))
    }

    fun save(ctx: Context, list: List<TagAlbumEdit>) {
        io.execute { synchronized(lock) { runCatching { write(ctx, list) } } }
    }

    /** Файл переименован или перемещён — обновляем ссылки в правках. */
    fun remap(ctx: Context, oldPath: String, newPath: String) {
        io.execute {
            synchronized(lock) {
                runCatching {
                    fun fix(p: String) = if (p == oldPath || p.startsWith("$oldPath/")) newPath + p.removePrefix(oldPath) else p
                    val list = load(ctx)
                    var changed = false
                    val out = list.map { e ->
                        val all = e.added + e.removed + e.order
                        if (all.none { fix(it) != it }) return@map e
                        changed = true
                        e.copy(added = e.added.map(::fix), removed = e.removed.map(::fix), order = e.order.map(::fix), rev = System.currentTimeMillis())
                    }
                    if (changed) write(ctx, out)
                }
            }
        }
    }

    private fun defaultSubtitle(list: List<Song>): String {
        val artists = list.map { it.artist }.filter { it.isNotEmpty() }.distinct()
        return if (artists.size == 1) artists[0] else "Разные исполнители"
    }

    /** Альбомы из тегов с применёнными правками, по алфавиту. */
    fun build(songs: List<Song>, edits: List<TagAlbumEdit>): List<TagAlbum> {
        val byPath = songs.associateBy { it.path }
        val byKey = edits.associateBy { it.key }
        return MusicLibrary.tagAlbums(songs).map { (name, base) ->
            val e = byKey[name]
            if (e == null) {
                TagAlbum(name, name, defaultSubtitle(base), "", null, base, 0L, false)
            } else {
                val removed = e.removed.toSet()
                val kept = base.filter { it.path !in removed }
                val have = HashSet<String>()
                kept.forEach { have.add(it.path) }
                val extra = e.added.mapNotNull { byPath[it] }.filter { it.path !in removed && have.add(it.path) }
                val all = kept + extra
                val ordered = if (e.order.isEmpty()) all else {
                    val pos = HashMap<String, Int>()
                    e.order.forEachIndexed { i, p -> pos[p] = i }
                    all.sortedBy { pos[it.path] ?: Int.MAX_VALUE }
                }
                TagAlbum(name, e.title ?: name, e.subtitle ?: defaultSubtitle(all), e.description, e.cover, ordered, e.rev, true)
            }
        }.sortedBy { it.title.lowercase() }
    }
}
