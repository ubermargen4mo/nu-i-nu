package dev.myfiles

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp

/**
 * Значки типов файлов. Офисные документы — квадрат с «листом» и буквой, остальные — квадрат
 * с подписью расширения. Цвета приглушены, чтобы не бить по глазам.
 */
internal class FileBadge(
    val bg: Color,
    val label: String,
    /** Буква офисного приложения (W, X, P) — тогда рисуется лист с блоком-буквой. */
    val office: Char? = null,
    val dark: Color = bg,
)

private val word = FileBadge(Color(0xFF2F5FA8), "W", office = 'W', dark = Color(0xFF22447A))
private val excel = FileBadge(Color(0xFF2E8556), "X", office = 'X', dark = Color(0xFF1F6340))
private val ppt = FileBadge(Color(0xFFD0603C), "P", office = 'P', dark = Color(0xFFA24626))
private val pdf = FileBadge(Color(0xFFC94B4B), "PDF")
private val text = FileBadge(Color(0xFF5B7FA6), "TXT")
private val code = FileBadge(Color(0xFF5E6AAE), "")
private val archive = FileBadge(Color(0xFFC98A3C), "")
private val book = FileBadge(Color(0xFF8A6A4F), "")
private val sheetData = FileBadge(Color(0xFF3C9170), "")
private val disk = FileBadge(Color(0xFF6B7280), "")
private val misc = FileBadge(Color(0xFF6C7A89), "")
private val web = FileBadge(Color(0xFFD1773A), "")
private val subtitle = FileBadge(Color(0xFF7A6BB0), "")
private val design = FileBadge(Color(0xFF3F8FA8), "")

private fun b(base: FileBadge, label: String) = FileBadge(base.bg, label, base.office, base.dark)

/** Значок по расширению; null — расширение не знакомо и подписывать нечего. */
internal fun badgeFor(ext: String): FileBadge? = when (ext.lowercase()) {
    "doc", "docx", "dot", "dotx", "docm", "rtf", "odt" -> word
    "xls", "xlsx", "xlsm", "xlsb", "ods" -> excel
    "ppt", "pptx", "pps", "ppsx", "odp" -> ppt
    "pdf" -> pdf
    "txt" -> text
    "md", "markdown" -> b(text, "MD")
    "log" -> b(text, "LOG")
    "csv", "tsv" -> b(sheetData, ext.uppercase())
    "json" -> b(code, "JSON")
    "xml" -> b(code, "XML")
    "yml", "yaml" -> b(code, "YML")
    "ini", "conf", "cfg", "properties", "toml" -> b(code, "CFG")
    "kt", "kts" -> b(code, "KT")
    "java" -> b(code, "JAVA")
    "py" -> b(code, "PY")
    "js", "mjs" -> b(code, "JS")
    "ts", "tsx" -> b(code, "TS")
    "jsx" -> b(code, "JSX")
    "c", "h" -> b(code, ext.uppercase())
    "cpp", "hpp", "cc" -> b(code, "C++")
    "cs" -> b(code, "C#")
    "go" -> b(code, "GO")
    "rs" -> b(code, "RS")
    "php" -> b(code, "PHP")
    "rb" -> b(code, "RB")
    "sh", "bat", "cmd" -> b(code, "SH")
    "sql" -> b(code, "SQL")
    "gradle" -> b(code, "GR")
    "html", "htm" -> b(web, "HTML")
    "css" -> b(web, "CSS")
    "zip" -> b(archive, "ZIP")
    "rar" -> b(archive, "RAR")
    "7z" -> b(archive, "7Z")
    "tar" -> b(archive, "TAR")
    "gz", "tgz" -> b(archive, "GZ")
    "bz2", "tbz2" -> b(archive, "BZ2")
    "xz", "txz" -> b(archive, "XZ")
    "jar" -> b(archive, "JAR")
    "epub" -> b(book, "EPUB")
    "fb2" -> b(book, "FB2")
    "mobi", "azw3" -> b(book, "MOBI")
    "djvu", "djv" -> b(book, "DJVU")
    "iso" -> b(disk, "ISO")
    "img" -> b(disk, "IMG")
    "dmg" -> b(disk, "DMG")
    "bin" -> b(disk, "BIN")
    "exe", "msi" -> b(disk, "EXE")
    "dll", "so" -> b(disk, ext.uppercase())
    "db", "sqlite", "sqlite3", "mdb" -> b(sheetData, "DB")
    "torrent" -> b(misc, "TOR")
    "ttf", "otf", "woff", "woff2" -> b(design, "Aa")
    "svg" -> b(design, "SVG")
    "psd" -> b(design, "PSD")
    "ai" -> b(design, "AI")
    "vcf" -> b(misc, "VCF")
    "ics" -> b(misc, "ICS")
    "gpx", "kml", "kmz" -> b(misc, ext.uppercase())
    "srt", "ass", "ssa", "vtt", "sub" -> b(subtitle, ext.uppercase())
    "lrc" -> b(subtitle, "LRC")
    "cer", "crt", "pem", "key", "p12", "pfx" -> b(misc, ext.uppercase().take(3))
    "apks", "xapk", "apkm" -> b(archive, "APKS")
    else -> null
}

/** Любое неизвестное короткое расширение подписывается серым значком. */
internal fun badgeOrGeneric(ext: String): FileBadge? =
    badgeFor(ext) ?: ext.takeIf { it.length in 1..4 }?.let { b(misc, it.uppercase()) }

@Composable
internal fun FileBadgeIcon(badge: FileBadge, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.clip(RoundedCornerShape(percent = 24)).background(badge.bg)) {
        val w = maxWidth
        val density = LocalDensity.current
        if (badge.office != null) {
            Canvas(Modifier.fillMaxSize()) {
                val s = size.width
                // лист
                drawRoundRect(
                    Color.White.copy(alpha = 0.95f),
                    topLeft = Offset(s * 0.36f, s * 0.16f), size = Size(s * 0.50f, s * 0.68f),
                    cornerRadius = CornerRadius(s * 0.05f),
                )
                // строки на листе
                for (i in 0..3) {
                    val y = s * (0.28f + i * 0.14f)
                    drawRoundRect(
                        badge.bg.copy(alpha = 0.55f),
                        topLeft = Offset(s * 0.56f, y), size = Size(s * 0.22f, s * 0.04f),
                        cornerRadius = CornerRadius(s * 0.02f),
                    )
                }
                // блок с буквой
                drawRoundRect(
                    badge.dark,
                    topLeft = Offset(s * 0.12f, s * 0.30f), size = Size(s * 0.42f, s * 0.40f),
                    cornerRadius = CornerRadius(s * 0.05f),
                )
            }
            Box(Modifier.offset(w * 0.12f, w * 0.30f).size(w * 0.42f, w * 0.40f), contentAlignment = Alignment.Center) {
                Text(
                    badge.label,
                    color = Color.White, fontWeight = FontWeight.Bold,
                    fontSize = with(density) { (w * 0.30f).toSp() }, lineHeight = with(density) { (w * 0.34f).toSp() },
                )
            }
        } else {
            val factor = when {
                badge.label.length <= 2 -> 0.34f
                badge.label.length == 3 -> 0.28f
                else -> 0.22f
            }
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    badge.label,
                    color = Color.White.copy(alpha = 0.96f), fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center, maxLines = 1,
                    fontSize = with(density) { (w * factor).toSp() }, lineHeight = with(density) { (w * (factor + 0.06f)).toSp() },
                )
            }
        }
    }
}
