package dev.myfiles

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import kotlin.math.abs

/**
 * Поиск текстов песен. Единственное место приложения, которое ходит в сеть.
 * Источники по порядку: LRCLIB (точный запрос, поиск по полям, свободный поиск),
 * NetEase Cloud Music (синхронизированный), lyrics.ovh (простой текст).
 * Сначала берётся любой синхронизированный текст, иначе первый простой.
 */
object LrcLib {
    sealed interface Result {
        /** Текст в формате LRC (с тайм-кодами) или обычный. */
        class Found(val text: String, val synced: Boolean, val source: String) : Result
        data object Instrumental : Result
        data object NotFound : Result
        data object Error : Result
    }

    private const val LRCLIB = "https://lrclib.net/api/"
    private const val MARK_INSTRUMENTAL = "#instrumental"
    private const val SRC_PREFIX = "#src:"
    private val SYNCED = Regex("^\\s*\\[\\d", RegexOption.MULTILINE)

    private fun cacheFile(ctx: Context, path: String): File {
        val h = MessageDigest.getInstance("SHA-1").digest(path.toByteArray())
            .joinToString("") { "%02x".format(it) }
        return File(File(ctx.cacheDir, "lrclib3").apply { mkdirs() }, "$h.lrc")
    }

    /** Ранее найденный текст (без сети). */
    fun cached(ctx: Context, path: String): Result? {
        val f = cacheFile(ctx, path)
        if (!f.isFile) return null
        var text = runCatching { f.readText() }.getOrNull() ?: return null
        if (text == MARK_INSTRUMENTAL) return Result.Instrumental
        var source = "LRCLIB"
        if (text.startsWith(SRC_PREFIX)) {
            source = text.substringBefore('\n').removePrefix(SRC_PREFIX).trim()
            text = text.substringAfter('\n', "")
        }
        if (text.isBlank()) return null
        return Result.Found(text, SYNCED.containsMatchIn(text), source)
    }

    fun forget(ctx: Context, path: String) {
        cacheFile(ctx, path).delete()
    }

    // ---------- подготовка названия ----------

    private class Q(val artist: String, val title: String)

    private val BRACKETS = Regex("\\s*[(\\[{][^)\\]}]*[)\\]}]")
    private val FEAT = Regex("\\s+(feat\\.?|ft\\.?|featuring|при уч\\.?|при участии)\\s+.*$", RegexOption.IGNORE_CASE)
    private val TRACKNO = Regex("^\\s*\\d{1,3}\\s*[.)_-]\\s*")
    private val JUNK = Regex(
        "\\s*[-–—|]?\\s*(official( music)? (video|audio)|lyrics?( video)?|audio|hd|hq|4k|remaster(ed)?( \\d{4})?|" +
            "клип|текст|topic)\\s*$",
        RegexOption.IGNORE_CASE,
    )

    private fun clean(s: String): String {
        var t = s.replace('_', ' ')
        t = TRACKNO.replace(t, "")
        t = BRACKETS.replace(t, "")
        t = FEAT.replace(t, "")
        t = JUNK.replace(t, "")
        return t.replace(Regex("\\s+"), " ").trim(' ', '-', '–', '—')
    }

    /** Варианты запроса от самого точного к самому грубому. */
    private fun variants(path: String, title: String, artist: String): List<Q> {
        val out = LinkedHashMap<String, Q>()
        fun add(a: String, t: String) {
            if (t.isBlank()) return
            out.putIfAbsent("${a.lowercase()}|${t.lowercase()}", Q(a.trim(), t.trim()))
        }
        add(artist, title)
        add(clean(artist), clean(title))
        val firstArtist = artist.split(',', ';', '&', '/', '×').firstOrNull().orEmpty()
        add(clean(firstArtist), clean(title))
        // «Исполнитель - Название» в имени файла или в теге названия
        for (src in listOf(title, File(path).nameWithoutExtension)) {
            val s = TRACKNO.replace(src.replace('_', ' '), "")
            val parts = s.split(" - ", " – ", " — ")
            if (parts.size >= 2) add(clean(parts[0]), clean(parts.drop(1).joinToString(" - ")))
        }
        add("", clean(title))
        return out.values.toList()
    }

    // ---------- главный поиск ----------

    suspend fun fetch(ctx: Context, path: String, title: String, artist: String, durationMs: Long): Result =
        withContext(Dispatchers.IO) {
            cached(ctx, path)?.let { return@withContext it }
            val qs = variants(path, title, artist)
            if (qs.isEmpty()) return@withContext Result.NotFound
            val secs = (durationMs / 1000).toInt()

            var failed = false
            var plain: Result.Found? = null
            var instrumental = false
            fun <T> guard(block: () -> T?): T? =
                try { block() } catch (e: Exception) { failed = true; null }

            /** true — найден синхронизированный текст, дальше не идём. */
            fun take(r: Result.Found?): Boolean {
                if (r == null) return false
                if (r.synced) { plain = r; return true }
                if (plain == null) plain = r
                return false
            }

            fun finish(): Result {
                val p = plain
                val out: Result = when {
                    p != null -> p
                    instrumental -> Result.Instrumental
                    failed -> Result.Error
                    else -> Result.NotFound
                }
                runCatching {
                    when (out) {
                        is Result.Found -> cacheFile(ctx, path).writeText("$SRC_PREFIX${out.source}\n${out.text}")
                        Result.Instrumental -> cacheFile(ctx, path).writeText(MARK_INSTRUMENTAL)
                        else -> {}
                    }
                }
                return out
            }

            // 1) LRCLIB: точное совпадение
            for (q in qs.filter { it.artist.isNotBlank() }) {
                val o = guard { lrclibGet(q, secs) }
                if (o != null) {
                    if (o.optBoolean("instrumental", false)) instrumental = true
                    if (take(lrclibText(o))) return@withContext finish()
                }
            }
            // 2) LRCLIB: поиск по полям и свободный запрос
            for (q in qs) {
                val arr = guard { lrclibSearch(q) }
                val o = arr?.let { bestLrclib(it, secs) }
                if (o != null) {
                    if (o.optBoolean("instrumental", false)) instrumental = true
                    if (take(lrclibText(o))) return@withContext finish()
                }
            }
            // 3) NetEase
            for (q in qs.take(3)) {
                val r = guard { netease(q, secs) }
                if (take(r)) return@withContext finish()
                if (r != null) break
            }
            // 4) lyrics.ovh (только простой текст, нужен исполнитель)
            if (plain == null) {
                for (q in qs.filter { it.artist.isNotBlank() }.take(2)) {
                    val r = guard { lyricsOvh(q) }
                    if (r != null) { plain = r; break }
                }
            }
            finish()
        }

    // ---------- LRCLIB ----------

    private fun lrclibGet(q: Q, secs: Int): JSONObject? {
        val s = "get?artist_name=${enc(q.artist)}&track_name=${enc(q.title)}" + if (secs > 0) "&duration=$secs" else ""
        return http(LRCLIB + s)?.let { JSONObject(it) }
    }

    private fun lrclibSearch(q: Q): JSONArray? {
        val s = if (q.artist.isNotBlank()) "search?track_name=${enc(q.title)}&artist_name=${enc(q.artist)}"
        else "search?q=${enc(q.title)}"
        val first = http(LRCLIB + s)?.let { JSONArray(it) }
        if (first != null && first.length() > 0) return first
        return http(LRCLIB + "search?q=${enc((q.artist + " " + q.title).trim())}")?.let { JSONArray(it) }
    }

    private fun lrclibText(o: JSONObject): Result.Found? = when {
        o.optBoolean("instrumental", false) -> null
        !o.isNull("syncedLyrics") && o.optString("syncedLyrics").isNotBlank() ->
            Result.Found(o.getString("syncedLyrics"), true, "LRCLIB")
        !o.isNull("plainLyrics") && o.optString("plainLyrics").isNotBlank() ->
            Result.Found(o.getString("plainLyrics"), false, "LRCLIB")
        else -> null
    }

    private fun bestLrclib(arr: JSONArray, secs: Int): JSONObject? {
        var best: JSONObject? = null
        var bestScore = Int.MAX_VALUE
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val instr = o.optBoolean("instrumental", false)
            val hasText = !instr && (o.optString("syncedLyrics").isNotBlank() || o.optString("plainLyrics").isNotBlank())
            if (!hasText && !instr) continue
            val d = if (secs > 0 && o.has("duration")) abs(o.optDouble("duration", 0.0).toInt() - secs) else 5
            if (secs > 0 && d > 8) continue
            val score = d * 2 + if (o.optString("syncedLyrics").isNotBlank()) 0 else 1
            if (score < bestScore) { bestScore = score; best = o }
        }
        return best
    }

    // ---------- NetEase Cloud Music ----------

    private fun norm(s: String) = clean(s).lowercase().filter { it.isLetterOrDigit() }

    private fun netease(q: Q, secs: Int): Result.Found? {
        val key = (q.artist + " " + q.title).trim()
        val body = http(
            "https://music.163.com/api/search/get/web?csrf_token=&hlpretag=&hlposttag=&s=${enc(key)}&type=1&offset=0&total=true&limit=10",
            NETEASE_HEADERS,
        ) ?: return null
        val songs = JSONObject(body).optJSONObject("result")?.optJSONArray("songs") ?: return null
        val want = norm(q.title)
        var bestId = 0L
        var bestScore = Int.MAX_VALUE
        for (i in 0 until songs.length()) {
            val s = songs.optJSONObject(i) ?: continue
            val name = norm(s.optString("name"))
            if (want.isNotEmpty() && name.isNotEmpty() && !name.contains(want) && !want.contains(name)) continue
            val ms = s.optLong("duration", s.optLong("dt", 0L))
            val d = if (secs > 0 && ms > 0) abs((ms / 1000).toInt() - secs) else 4
            if (secs > 0 && ms > 0 && d > 6) continue
            if (d < bestScore) { bestScore = d; bestId = s.optLong("id") }
        }
        if (bestId == 0L) return null
        val lyr = http("https://music.163.com/api/song/lyric?id=$bestId&lv=1&kv=1&tv=-1", NETEASE_HEADERS) ?: return null
        val j = JSONObject(lyr)
        if (j.optBoolean("nolyric", false) || j.optBoolean("uncollected", false)) return null
        val text = j.optJSONObject("lrc")?.optString("lyric").orEmpty()
        if (text.isBlank()) return null
        return Result.Found(text, SYNCED.containsMatchIn(text), "NetEase")
    }

    private val NETEASE_HEADERS = mapOf(
        "User-Agent" to "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/124 Mobile Safari/537.36",
        "Referer" to "https://music.163.com/",
    )

    // ---------- lyrics.ovh ----------

    private fun lyricsOvh(q: Q): Result.Found? {
        val body = http("https://api.lyrics.ovh/v1/${encPath(q.artist)}/${encPath(q.title)}") ?: return null
        val text = JSONObject(body).optString("lyrics").trim()
        if (text.isBlank()) return null
        return Result.Found(text.replace("\r\n", "\n"), false, "lyrics.ovh")
    }

    // ---------- HTTP ----------

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
    private fun encPath(s: String) = enc(s).replace("+", "%20")

    private fun http(url: String, headers: Map<String, String> = emptyMap()): String? {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 8_000
            conn.readTimeout = 12_000
            conn.setRequestProperty("User-Agent", "FilesExplorer/0.1 (personal file manager)")
            conn.setRequestProperty("Accept", "application/json")
            headers.forEach { (k, v) -> conn.setRequestProperty(k, v) }
            return when (conn.responseCode) {
                200 -> conn.inputStream.bufferedReader().use { it.readText() }
                404 -> null
                else -> throw java.io.IOException("HTTP ${conn.responseCode}")
            }
        } finally {
            conn.disconnect()
        }
    }
}
