package dev.myfiles

import java.io.File
import java.io.RandomAccessFile
import java.nio.charset.Charset

/** Текст песни, вшитый в теги файла: ID3 (USLT, SYLT), FLAC/Vorbis (LYRICS), MP4 (©lyr). Возвращает текст в виде LRC или простой. */
object LyricsTags {
    fun read(path: String): String? = runCatching {
        val f = File(path)
        if (!f.isFile) return null
        RandomAccessFile(f, "r").use { raf ->
            val head = ByteArray(10)
            raf.seek(0)
            if (raf.read(head) < 10) return null
            when {
                head[0] == 'I'.code.toByte() && head[1] == 'D'.code.toByte() && head[2] == '3'.code.toByte() -> id3(raf, head)
                head[0] == 'f'.code.toByte() && head[1] == 'L'.code.toByte() && head[2] == 'a'.code.toByte() && head[3] == 'C'.code.toByte() -> flac(raf)
                head[4] == 'f'.code.toByte() && head[5] == 't'.code.toByte() && head[6] == 'y'.code.toByte() && head[7] == 'p'.code.toByte() -> mp4(raf)
                else -> null
            }
        }
    }.getOrNull()?.takeIf { it.isNotBlank() }

    // ---------- ID3v2 ----------

    private fun syncsafe(b: ByteArray, o: Int) =
        (b[o].toInt() and 0x7F shl 21) or (b[o + 1].toInt() and 0x7F shl 14) or (b[o + 2].toInt() and 0x7F shl 7) or (b[o + 3].toInt() and 0x7F)

    private fun be32(b: ByteArray, o: Int) =
        (b[o].toInt() and 0xFF shl 24) or (b[o + 1].toInt() and 0xFF shl 16) or (b[o + 2].toInt() and 0xFF shl 8) or (b[o + 3].toInt() and 0xFF)

    private fun charsetOf(enc: Int): Charset = when (enc) {
        1 -> Charsets.UTF_16
        2 -> Charsets.UTF_16BE
        3 -> Charsets.UTF_8
        else -> Charsets.ISO_8859_1
    }

    /** Индекс конца строки с завершающим нулём (в UTF-16 — двойным). */
    private fun termEnd(d: ByteArray, from: Int, enc: Int): Int {
        var i = from
        if (enc == 1 || enc == 2) {
            while (i + 1 < d.size && !(d[i].toInt() == 0 && d[i + 1].toInt() == 0)) i += 2
            return minOf(i + 2, d.size)
        }
        while (i < d.size && d[i].toInt() != 0) i++
        return minOf(i + 1, d.size)
    }

    private fun id3(raf: RandomAccessFile, head: ByteArray): String? {
        val ver = head[3].toInt()
        if (ver !in 3..4) return null
        val size = syncsafe(head, 6).coerceAtMost(12 * 1024 * 1024)
        val tag = ByteArray(size)
        raf.seek(10)
        raf.readFully(tag)
        var pos = 0
        if (head[5].toInt() and 0x40 != 0 && size >= 4) { // расширенный заголовок
            pos = if (ver == 4) syncsafe(tag, 0) else be32(tag, 0) + 4
        }
        var plain: String? = null
        var synced: String? = null
        while (pos + 10 <= size) {
            val id = String(tag, pos, 4, Charsets.ISO_8859_1)
            if (id[0].code == 0) break
            val fs = if (ver == 4) syncsafe(tag, pos + 4) else be32(tag, pos + 4)
            if (fs <= 0 || pos + 10 + fs > size) break
            val d = tag.copyOfRange(pos + 10, pos + 10 + fs)
            when (id) {
                "USLT" -> if (plain == null) plain = uslt(d)
                "SYLT" -> if (synced == null) synced = sylt(d)
            }
            pos += 10 + fs
        }
        // USLT иногда содержит уже LRC
        return synced ?: plain
    }

    private fun uslt(d: ByteArray): String? {
        if (d.size < 5) return null
        val enc = d[0].toInt()
        val start = termEnd(d, 4, enc) // пропускаем описание
        return String(d, start, d.size - start, charsetOf(enc)).replace("\r\n", "\n").replace('\r', '\n')
    }

    private fun sylt(d: ByteArray): String? {
        if (d.size < 7) return null
        val enc = d[0].toInt()
        val format = d[4].toInt() // 2 = миллисекунды
        if (format != 2) return null
        var i = termEnd(d, 6, enc)
        val cs = charsetOf(enc)
        val sb = StringBuilder()
        while (i < d.size) {
            val end = termEnd(d, i, enc)
            val tlen = end - i - if (enc == 1 || enc == 2) 2 else 1
            if (tlen < 0 || end + 4 > d.size) break
            val text = String(d, i, tlen, cs).trim('\n', '\r')
            val ms = be32(d, end).toLong() and 0xFFFFFFFFL
            sb.append('[').append("%02d:%02d.%02d".format(ms / 60000, ms / 1000 % 60, ms % 1000 / 10)).append(']').append(text).append('\n')
            i = end + 4
        }
        return sb.toString().ifBlank { null }
    }

    // ---------- FLAC ----------

    private fun flac(raf: RandomAccessFile): String? {
        raf.seek(4)
        while (true) {
            val h = raf.read()
            if (h < 0) return null
            val last = h and 0x80 != 0
            val type = h and 0x7F
            val len = (raf.read() shl 16) or (raf.read() shl 8) or raf.read()
            if (type == 4 && len in 1..8_000_000) {
                val b = ByteArray(len)
                raf.readFully(b)
                return vorbis(b)
            }
            raf.seek(raf.filePointer + len)
            if (last) return null
        }
    }

    private fun le32(b: ByteArray, o: Int) =
        (b[o].toInt() and 0xFF) or (b[o + 1].toInt() and 0xFF shl 8) or (b[o + 2].toInt() and 0xFF shl 16) or (b[o + 3].toInt() and 0xFF shl 24)

    private fun vorbis(b: ByteArray): String? {
        var p = 0
        p += 4 + le32(b, p)
        val n = le32(b, p); p += 4
        var plain: String? = null
        var synced: String? = null
        repeat(n) {
            if (p + 4 > b.size) return@repeat
            val l = le32(b, p); p += 4
            if (l < 0 || p + l > b.size) return@repeat
            val s = String(b, p, l, Charsets.UTF_8); p += l
            val k = s.substringBefore('=').uppercase()
            val v = s.substringAfter('=', "")
            when (k) {
                "SYNCEDLYRICS" -> synced = v
                "LYRICS", "UNSYNCEDLYRICS", "UNSYNCED LYRICS" -> if (plain == null) plain = v
            }
        }
        return synced ?: plain
    }

    // ---------- MP4 / M4A ----------

    private fun mp4(raf: RandomAccessFile): String? {
        fun walk(start: Long, end: Long, path: List<String>): String? {
            var pos = start
            while (pos + 8 <= end) {
                raf.seek(pos)
                var size = (raf.readInt().toLong() and 0xFFFFFFFFL)
                val nameBytes = ByteArray(4); raf.readFully(nameBytes)
                val name = String(nameBytes, Charsets.ISO_8859_1)
                var hdr = 8L
                if (size == 1L) { size = raf.readLong(); hdr = 16 } else if (size == 0L) size = end - pos
                if (size < hdr) return null
                val body = pos + hdr
                val next = pos + size
                when {
                    path.isEmpty() && name == "moov" -> walk(body, next, listOf("moov"))?.let { return it }
                    path == listOf("moov") && name == "udta" -> walk(body, next, listOf("moov", "udta"))?.let { return it }
                    path == listOf("moov", "udta") && name == "meta" -> walk(body + 4, next, listOf("moov", "udta", "meta"))?.let { return it }
                    path == listOf("moov", "udta", "meta") && name == "ilst" -> walk(body, next, listOf("ilst"))?.let { return it }
                    path == listOf("ilst") && name == "©lyr" -> {
                        // внутри атом data: size(4) 'data' type(4) locale(4) текст
                        raf.seek(body)
                        val dsize = raf.readInt()
                        if (dsize > 16 && dsize < 8_000_000) {
                            raf.seek(body + 16)
                            val t = ByteArray(dsize - 16); raf.readFully(t)
                            return String(t, Charsets.UTF_8)
                        }
                    }
                }
                pos = next
            }
            return null
        }
        return walk(0, raf.length(), emptyList())
    }
}
