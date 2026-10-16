package dev.myfiles

import java.io.File

data class FileItem(
    val file: File,
    val name: String,
    val isDir: Boolean,
    val size: Long,
    val modified: Long,
) {
    val path: String get() = file.absolutePath
    val ext: String get() = name.substringAfterLast('.', "").lowercase()
    val kind: Kind get() = if (isDir) Kind.FOLDER else Kind.fromName(name)
}

data class StorageRoot(val name: String, val file: File)

enum class SortBy(val label: String) {
    NAME("Имя"),
    SIZE("Размер"),
    DATE("Дата"),
    TYPE("Тип"),
}

enum class Kind {
    FOLDER, IMAGE, VIDEO, AUDIO, ARCHIVE, TEXT, APK, PDF, OTHER;

    companion object {
        private val images = setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif", "avif")
        private val videos = setOf("mp4", "mkv", "avi", "mov", "webm", "3gp", "m4v", "flv")
        private val audios = setOf("mp3", "m4a", "aac", "wav", "flac", "ogg", "opus", "wma", "amr")
        private val archives = setOf("zip", "rar", "7z", "tar", "tgz", "tbz2", "txz")
        private val tarCompressed = listOf(".tar.gz", ".tar.bz2", ".tar.xz")
        private val texts = setOf(
            "txt", "md", "log", "json", "xml", "csv", "html", "htm", "css", "js", "ts", "tsx", "jsx",
            "kt", "kts", "java", "py", "c", "cpp", "h", "sh", "bat", "ini", "conf", "cfg", "yml", "yaml",
            "toml", "properties", "gradle", "srt", "lrc", "sql", "php", "rb", "go", "rs", "tex", "vcf",
            "ics", "gpx", "plist",
        )

        fun fromExt(ext: String): Kind = when (ext) {
            in images -> IMAGE
            in videos -> VIDEO
            in audios -> AUDIO
            in archives -> ARCHIVE
            in texts -> TEXT
            "apk", "apks", "xapk" -> APK
            "pdf" -> PDF
            else -> OTHER
        }

        fun fromName(name: String): Kind {
            val lower = name.lowercase()
            if (tarCompressed.any { lower.endsWith(it) }) return ARCHIVE
            return fromExt(lower.substringAfterLast('.', ""))
        }
    }
}

/** Разделы вкладки «Библиотека». */
enum class LibKind(val label: String) {
    PHOTO("Фото"), AUDIO("Аудио"), VIDEO("Видео"), DOCS("Документы");

    fun matches(name: String): Boolean = when (this) {
        PHOTO -> Kind.fromName(name) == Kind.IMAGE
        AUDIO -> Kind.fromName(name) == Kind.AUDIO
        VIDEO -> Kind.fromName(name) == Kind.VIDEO
        DOCS -> name.substringAfterLast('.', "").lowercase() in docExts
    }

    companion object {
        val docExts = setOf(
            "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "odt", "ods", "odp",
            "rtf", "txt", "epub", "fb2", "csv", "md",
        )
    }
}

/** Куда сейчас смотрит приложение. */
sealed interface Route {
    data object Home : Route
    data object Files : Route
    data object Apps : Route
    data object Clean : Route
    data class Library(val kind: LibKind) : Route
}
