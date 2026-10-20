package dev.myfiles

import android.content.Context
import android.os.Handler
import android.os.Looper
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Работа от имени root через `su` — только для защищённых каталогов
 * (Android/data, Android/obb, /data и т.п.) и только если включено в настройках.
 */
object Root {
    private var appCtx: Context? = null
    private fun prefs() = appCtx?.getSharedPreferences("files_prefs", Context.MODE_PRIVATE)

    fun init(ctx: Context) { appCtx = ctx.applicationContext }

    var enabled: Boolean
        get() = prefs()?.getBoolean("root_mode", false) == true
        private set(v) { prefs()?.edit()?.putBoolean("root_mode", v)?.apply() }

    class Out(val code: Int, val text: String) { val ok get() = code == 0 }

    private fun q(s: String) = "'" + s.replace("'", "'\\''") + "'"

    fun exec(cmd: String, timeoutSec: Long = 60): Out = try {
        val p = ProcessBuilder("su", "-c", cmd).redirectErrorStream(true).start()
        val text = p.inputStream.bufferedReader().readText()
        if (!p.waitFor(timeoutSec, TimeUnit.SECONDS)) { p.destroyForcibly(); Out(-1, "timeout") }
        else Out(p.exitValue(), text)
    } catch (e: Exception) {
        Out(-1, e.message.orEmpty())
    }

    /** Выдан ли root приложению (покажет запрос менеджера прав при первом вызове). */
    fun probe(): Boolean = exec("id -u", 30).let { it.ok && it.text.trim() == "0" }

    /** Пытается включить режим; возвращает false, если root не получен. */
    fun enable(): Boolean {
        val ok = probe()
        enabled = ok
        return ok
    }

    fun disable() { enabled = false }

    /** Каталоги, которые обычное приложение прочитать не может. */
    fun isRestricted(f: File): Boolean {
        val p = f.absolutePath
        return p.contains("/Android/data") || p.contains("/Android/obb") ||
            p == "/data" || p.startsWith("/data/") || p.startsWith("/system") ||
            p.startsWith("/vendor") || p.startsWith("/product") || p.startsWith("/apex")
    }

    fun use(f: File): Boolean = enabled && isRestricted(f)

    /** Число элементов в подпапках последнего просмотренного через root каталога (путь → количество). */
    private val counts = java.util.concurrent.ConcurrentHashMap<String, Int>()
    fun cachedCount(path: String): Int? = counts[path]

    private val DATE = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)

    /** Содержимое каталога через `ls -lA`. null — не удалось. */
    fun list(dir: File): List<FileItem>? {
        val r = exec("ls -lA ${q(dir.absolutePath)}")
        if (!r.ok) return null
        val out = ArrayList<FileItem>()
        for (line in r.text.lineSequence()) {
            // drwxrwx--x 3 u0_a123 ext_data_rw 4096 2026-10-16 08:00 name
            val parts = line.trim().split(Regex("\\s+"), limit = 8)
            if (parts.size < 8 || parts[0].length < 10) continue
            val type = parts[0][0]
            if (type != 'd' && type != '-' && type != 'l') continue
            var name = parts[7]
            if (type == 'l') name = name.substringBefore(" -> ")
            val modified = runCatching { DATE.parse(parts[5] + " " + parts[6])?.time }.getOrNull() ?: 0L
            out += FileItem(
                file = File(dir, name),
                name = name,
                isDir = type == 'd',
                size = if (type == 'd') 0L else parts[4].toLongOrNull() ?: 0L,
                modified = modified,
            )
        }
        // Количество элементов во всех подпапках — одним вызовом su
        val c = exec(
            "cd ${q(dir.absolutePath)} && for d in */ .[!.]*/ ..?*/; do [ -d \"\$d\" ] && " +
                "echo \"\$(ls -A \"\$d\" 2>/dev/null | wc -l) \$d\"; done",
            60,
        )
        for (line in c.text.lineSequence()) {
            val parts = line.trim().split(' ', limit = 2)
            if (parts.size < 2) continue
            val n = parts[0].toIntOrNull() ?: continue
            counts[File(dir, parts[1].trimEnd('/')).absolutePath] = n
        }
        return out
    }

    fun copy(src: File, dstDir: File, name: String): File {
        val target = File(dstDir, name)
        val r = exec(
            "cp -a ${q(src.absolutePath)} ${q(target.absolutePath)} && " +
                "chown -R \"\$(stat -c %u:%g ${q(dstDir.absolutePath)})\" ${q(target.absolutePath)}",
            600,
        )
        if (!r.ok) throw java.io.IOException("root: " + r.text.trim().ifEmpty { "ошибка копирования" })
        return target
    }

    fun move(src: File, target: File) {
        val r = exec(
            "mkdir -p ${q(target.parentFile?.absolutePath ?: "/")} && mv ${q(src.absolutePath)} ${q(target.absolutePath)}",
            600,
        )
        if (!r.ok) throw java.io.IOException("root: " + r.text.trim().ifEmpty { "ошибка перемещения" })
    }

    fun delete(f: File) {
        val r = exec("rm -rf ${q(f.absolutePath)}", 600)
        if (!r.ok) throw java.io.IOException("root: " + r.text.trim().ifEmpty { "ошибка удаления" })
    }

    fun mkdir(f: File) {
        val parent = f.parentFile ?: throw java.io.IOException("Недопустимый путь")
        val r = exec(
            "mkdir ${q(f.absolutePath)} && chown \"\$(stat -c %u:%g ${q(parent.absolutePath)})\" ${q(f.absolutePath)}",
        )
        if (!r.ok) throw java.io.IOException("root: " + r.text.trim().ifEmpty { "не удалось создать папку" })
    }

    fun exists(f: File): Boolean = exec("test -e ${q(f.absolutePath)}", 15).ok

    /** Копия файла в кэш приложения, чтобы открыть его в просмотрщике. */
    fun stage(ctx: Context, f: File): File? {
        val dir = File(ctx.cacheDir, "rootview").apply { mkdirs() }
        val copy = File(dir, f.name)
        val r = exec(
            "cp -f ${q(f.absolutePath)} ${q(copy.absolutePath)} && chmod 644 ${q(copy.absolutePath)} && " +
                "chown \"\$(stat -c %u:%g ${q(dir.absolutePath)})\" ${q(copy.absolutePath)}",
            300,
        )
        return if (r.ok && copy.isFile) copy else null
    }

    fun runBackground(block: () -> Unit, done: (Boolean) -> Unit) {
        val main = Handler(Looper.getMainLooper())
        Thread {
            val ok = runCatching(block).isSuccess
            main.post { done(ok) }
        }.start()
    }
}
