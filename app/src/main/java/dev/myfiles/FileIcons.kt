package dev.myfiles

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Article
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.DataObject
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.ListAlt
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * Значки типов файлов: Word, Excel и PowerPoint — «лист с буквой», остальные — цветной
 * квадрат с понятным значком (код, архив, книга, таблица…). Цвета приглушены.
 */
internal class FileBadge(
    val bg: Color,
    val icon: ImageVector,
    /** Буква офисного приложения (W, X, P) — тогда рисуется лист с блоком-буквой. */
    val office: Char? = null,
    val dark: Color = bg,
)

private val cWord = Color(0xFF2F5FA8)
private val cExcel = Color(0xFF2E8556)
private val cPpt = Color(0xFFD0603C)
private val cPdf = Color(0xFFC94B4B)
private val cText = Color(0xFF5B7FA6)
private val cCode = Color(0xFF5E6AAE)
private val cArchive = Color(0xFFC98A3C)
private val cBook = Color(0xFF8A6A4F)
private val cData = Color(0xFF3C9170)
private val cDisk = Color(0xFF6B7280)
private val cMisc = Color(0xFF6C7A89)
private val cWeb = Color(0xFFD1773A)
private val cSub = Color(0xFF7A6BB0)
private val cDesign = Color(0xFF3F8FA8)

private val word = FileBadge(cWord, Icons.Rounded.Description, 'W', Color(0xFF22447A))
private val excel = FileBadge(cExcel, Icons.Rounded.TableChart, 'X', Color(0xFF1F6340))
private val ppt = FileBadge(cPpt, Icons.Rounded.Description, 'P', Color(0xFFA24626))
private val generic = FileBadge(cMisc, Icons.Rounded.InsertDriveFile)

/** Значок по расширению; для незнакомых — общий значок файла. */
internal fun badgeOrGeneric(ext: String): FileBadge = when (ext.lowercase()) {
    "doc", "docx", "dot", "dotx", "docm", "rtf", "odt" -> word
    "xls", "xlsx", "xlsm", "xlsb", "ods" -> excel
    "ppt", "pptx", "pps", "ppsx", "odp" -> ppt
    "pdf" -> FileBadge(cPdf, Icons.Rounded.PictureAsPdf)
    "txt" -> FileBadge(cText, Icons.Rounded.Description)
    "md", "markdown" -> FileBadge(cText, Icons.Rounded.Article)
    "log" -> FileBadge(cText, Icons.Rounded.ListAlt)
    "csv", "tsv" -> FileBadge(cData, Icons.Rounded.TableChart)
    "db", "sqlite", "sqlite3", "mdb", "sql" -> FileBadge(cData, Icons.Rounded.Storage)
    "json" -> FileBadge(cCode, Icons.Rounded.DataObject)
    "xml", "kt", "kts", "java", "py", "js", "mjs", "ts", "tsx", "jsx", "c", "h", "cpp", "hpp", "cc",
    "cs", "go", "rs", "php", "rb", "gradle", "swift", "dart", "lua" -> FileBadge(cCode, Icons.Rounded.Code)
    "sh", "bat", "cmd", "ps1" -> FileBadge(cCode, Icons.Rounded.Terminal)
    "yml", "yaml", "ini", "conf", "cfg", "properties", "toml" -> FileBadge(cCode, Icons.Rounded.Settings)
    "html", "htm", "url", "webloc" -> FileBadge(cWeb, Icons.Rounded.Language)
    "css", "scss" -> FileBadge(cWeb, Icons.Rounded.Palette)
    "zip", "rar", "7z", "tar", "gz", "tgz", "bz2", "tbz2", "xz", "txz", "jar", "zst", "cab" ->
        FileBadge(cArchive, Icons.Rounded.FolderZip)
    "apks", "xapk", "apkm" -> FileBadge(cArchive, Icons.Rounded.Android)
    "epub", "fb2", "mobi", "azw3", "djvu", "djv", "cbz", "cbr" -> FileBadge(cBook, Icons.Rounded.MenuBook)
    "iso", "img", "dmg", "bin", "vhd", "vmdk" -> FileBadge(cDisk, Icons.Rounded.Album)
    "exe", "msi", "dll", "so", "deb", "rpm" -> FileBadge(cDisk, Icons.Rounded.Apps)
    "torrent" -> FileBadge(cMisc, Icons.Rounded.CloudDownload)
    "ttf", "otf", "woff", "woff2" -> FileBadge(cDesign, Icons.Rounded.TextFields)
    "svg", "ai", "eps" -> FileBadge(cDesign, Icons.Rounded.Draw)
    "psd", "xcf", "kra" -> FileBadge(cDesign, Icons.Rounded.Brush)
    "vcf" -> FileBadge(cMisc, Icons.Rounded.Contacts)
    "ics" -> FileBadge(cMisc, Icons.Rounded.Event)
    "gpx", "kml", "kmz" -> FileBadge(cMisc, Icons.Rounded.Place)
    "srt", "ass", "ssa", "vtt", "sub", "lrc" -> FileBadge(cSub, Icons.Rounded.Subtitles)
    "cer", "crt", "pem", "key", "p12", "pfx", "gpg", "asc" -> FileBadge(cMisc, Icons.Rounded.VerifiedUser)
    else -> generic
}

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
                    badge.office.toString(),
                    color = Color.White, fontWeight = FontWeight.Bold,
                    fontSize = with(density) { (w * 0.30f).toSp() }, lineHeight = with(density) { (w * 0.34f).toSp() },
                )
            }
        } else {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(badge.icon, null, Modifier.size(w * 0.58f), tint = Color.White.copy(alpha = 0.95f))
            }
        }
    }
}
