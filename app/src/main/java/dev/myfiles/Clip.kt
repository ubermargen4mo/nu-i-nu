package dev.myfiles

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File

/**
 * Общий буфер обмена приложения: им пользуются и проводник, и просмотр архива,
 * поэтому файлы можно копировать из архива в папку и обратно.
 */
object Clip {
    var files by mutableStateOf<List<File>>(emptyList())
    var cut by mutableStateOf(false)

    /**
     * Что сделать после успешной вставки вырезанного (например, удалить оригиналы из архива).
     * Получает пути в архиве, которые удалять нельзя (куда файлы только что вставили).
     */
    var after: ((Set<String>) -> Unit)? = null

    fun set(newFiles: List<File>, isCut: Boolean) {
        files = newFiles
        cut = isCut
        after = null
    }

    fun clear() = set(emptyList(), false)
}
