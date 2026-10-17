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

/** Поиск текста песен на lrclib.net. Единственное место приложения, которое ходит в сеть. */
object LrcLib {
    sealed interface Result {
        /** Текст в формате LRC (с тайм-кодами) или обычный. */
        class Found(val text: String, val synced: Boolean) : Result
        data object Instrumental : Result
        data object NotFound : Result
        data object Error : Result
    }

    private const val BASE = "https://lrclib.net/api/"
    private const val MARK_INSTRUMENTAL = "#instrumental"

    private fun cacheFile(ctx: Context, path: String): File {
        val h = MessageDigest.getInstance("SHA-1").digest(path.toByteArray())
            .joinToString("") { "%02x".format(it) }
        return File(File(ctx.cacheDir, "lrclib2").apply { mkdirs() }, "$h.lrc")
    }

    /** Ранее найденный текст (без сети). */
    fun cached(ctx: Context, path: String): Result? {
        val f = cacheFile(ctx, path)
        if (!f.isFile) return null
        val text = runCatching { f.readText() }.getOrNull() ?: return null
        return when {
            text == MARK_INSTRUMENTAL -> Result.Instrumental
            text.isBlank() -> null
            else -> Result.Found(text, synced = Regex("^\\s*\\[\\d").containsMatchIn(text))
        }
    }

    fun forget(ctx: Context, path: String) {
        cacheFile(ctx, path).delete()
    }

    suspend fun fetch(ctx: Context, path: String, title: String, artist: String, durationMs: Long): Result =
        withContext(Dispatchers.IO) {
            cached(ctx, path)?.let { return@withContext it }
            if (title.isBlank()) return@withContext Result.NotFound
            val secs = (durationMs / 1000).toInt()
            var failed = false
            fun attempt(block: () -> JSONObject?): JSONObject? =
                try { block() } catch (e: Exception) { failed = true; null }

            // 1) точное совпадение по исполнителю, названию и длительности
            var hit: JSONObject? = null
            if (artist.isNotBlank()) {
                val q = "get?artist_name=${enc(artist)}&track_name=${enc(title)}" +
                    if (secs > 0) "&duration=$secs" else ""
                hit = attempt { getObject(q) }
            }
            // 2) поиск по названию, берём ближайший по длительности
            if (hit == null) {
                val q = "search?track_name=${enc(title)}" + if (artist.isNotBlank()) "&artist_name=${enc(artist)}" else ""
                val arr = try { getArray(q) } catch (e: Exception) { failed = true; null }
                hit = arr?.let { best(it, secs) }
            }
            if (hit == null) return@withContext if (failed) Result.Error else Result.NotFound

            val out = when {
                hit.optBoolean("instrumental", false) -> Result.Instrumental
                hit.optString("syncedLyrics").isNotBlank() && !hit.isNull("syncedLyrics") ->
                    Result.Found(hit.getString("syncedLyrics"), true)
                hit.optString("plainLyrics").isNotBlank() && !hit.isNull("plainLyrics") ->
                    Result.Found(hit.getString("plainLyrics"), false)
                else -> Result.NotFound
            }
            runCatching {
                when (out) {
                    is Result.Found -> cacheFile(ctx, path).writeText(out.text)
                    Result.Instrumental -> cacheFile(ctx, path).writeText(MARK_INSTRUMENTAL)
                    else -> {}
                }
            }
            out
        }

    private fun best(arr: JSONArray, secs: Int): JSONObject? {
        var best: JSONObject? = null
        var bestScore = Int.MAX_VALUE
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val hasText = !o.optBoolean("instrumental", false) &&
                (o.optString("syncedLyrics").isNotBlank() || o.optString("plainLyrics").isNotBlank())
            if (!hasText && !o.optBoolean("instrumental", false)) continue
            val d = if (secs > 0 && o.has("duration")) abs(o.optDouble("duration", 0.0).toInt() - secs) else 5
            if (secs > 0 && d > 8) continue
            // синхронизированные предпочтительнее
            val score = d * 2 + if (o.optString("syncedLyrics").isNotBlank()) 0 else 1
            if (score < bestScore) { bestScore = score; best = o }
        }
        return best
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun request(query: String): String? {
        val conn = URL(BASE + query).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 10_000
            conn.readTimeout = 15_000
            conn.setRequestProperty("User-Agent", "FilesExplorer/0.1 (personal offline file manager)")
            conn.setRequestProperty("Accept", "application/json")
            return when (conn.responseCode) {
                200 -> conn.inputStream.bufferedReader().use { it.readText() }
                404 -> null
                else -> throw java.io.IOException("HTTP ${conn.responseCode}")
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun getObject(q: String): JSONObject? = request(q)?.let { JSONObject(it) }
    private fun getArray(q: String): JSONArray? = request(q)?.let { JSONArray(it) }
}
