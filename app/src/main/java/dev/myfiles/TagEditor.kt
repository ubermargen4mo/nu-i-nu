package dev.myfiles

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.media.MediaScannerConnection
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.coroutines.resume

/** Работа с тегами файла: чтение, запись, подготовка обложки и обновление всего, что от файла зависит. */
internal object TagEdit {
    class Prepared(val cover: AudioTagIO.Cover, val preview: ImageBitmap)

    suspend fun load(path: String): Result<AudioTagIO.Tags> =
        withContext(Dispatchers.IO) { runCatching { AudioTagIO.read(File(path)) } }

    suspend fun write(
        path: String,
        edited: Map<String, String>,
        original: Map<String, String>,
        coverMode: Int,
        cover: AudioTagIO.Cover?,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching { AudioTagIO.write(File(path), edited, original, coverMode, cover) }
    }

    /** Картинку из галереи → JPEG не больше 1200 px по длинной стороне. */
    suspend fun prepareCover(ctx: Context, uri: Uri): Prepared? = withContext(Dispatchers.IO) {
        runCatching {
            val cr = ctx.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (bounds.outWidth / sample > 2400 || bounds.outHeight / sample > 2400) sample *= 2
            val bmp = cr.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
            } ?: return@runCatching null
            val side = maxOf(bmp.width, bmp.height)
            val scaled = if (side > 1200) {
                val k = 1200f / side
                Bitmap.createScaledBitmap(bmp, (bmp.width * k).toInt().coerceAtLeast(1), (bmp.height * k).toInt().coerceAtLeast(1), true)
            } else bmp
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 92, out)
            Prepared(AudioTagIO.Cover(out.toByteArray(), "image/jpeg", scaled.width, scaled.height), scaled.asImageBitmap())
        }.getOrNull()
    }

    /** Обложка альбома как байты для записи в теги: своя картинка, иначе встроенная в первом треке, где она есть. */
    suspend fun albumCover(customFile: String?, tracks: List<String>): AudioTagIO.Cover? = withContext(Dispatchers.IO) {
        runCatching {
            var bytes: ByteArray? = customFile?.let { File(it) }?.takeIf { it.isFile }?.readBytes()
            if (bytes == null) {
                for (p in tracks) {
                    val r = MediaMetadataRetriever()
                    try {
                        r.setDataSource(p)
                        bytes = r.embeddedPicture
                    } catch (e: Exception) {
                        // файл не читается — пробуем следующий
                    } finally {
                        runCatching { r.release() }
                    }
                    if (bytes != null) break
                }
            }
            val b = bytes ?: return@runCatching null
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(b, 0, b.size, o)
            if (o.outWidth <= 0 || o.outHeight <= 0) return@runCatching null
            val mime = o.outMimeType
            if (mime == "image/jpeg" || mime == "image/png") {
                AudioTagIO.Cover(b, mime, o.outWidth, o.outHeight)
            } else {
                val bmp = BitmapFactory.decodeByteArray(b, 0, b.size) ?: return@runCatching null
                val out = ByteArrayOutputStream()
                bmp.compress(Bitmap.CompressFormat.JPEG, 92, out)
                AudioTagIO.Cover(out.toByteArray(), "image/jpeg", bmp.width, bmp.height)
            }
        }.getOrNull()
    }

    /** Записывает обложку во все файлы. Возвращает число успешно изменённых. */
    suspend fun applyCover(ctx: Context, paths: List<String>, cover: AudioTagIO.Cover): Int {
        val done = ArrayList<String>()
        withContext(Dispatchers.IO) {
            for (p in paths) {
                val ok = runCatching {
                    val t = AudioTagIO.read(File(p))
                    AudioTagIO.write(File(p), t.copyFields(), t.fields, AudioTagIO.COVER_REPLACE, cover)
                }.isSuccess
                if (ok) done += p
            }
        }
        if (done.isNotEmpty()) afterWriteAll(ctx, done)
        return done.size
    }

    private suspend fun afterWriteAll(ctx: Context, paths: List<String>) {
        paths.forEach { Tracks.invalidate(it) }
        MusicCovers.clear()
        withTimeoutOrNull(10000) {
            suspendCancellableCoroutine<Unit> { cont ->
                MediaScannerConnection.scanFile(ctx.applicationContext, paths.toTypedArray(), null) { _, _ -> }
                // отдельного ожидания всех файлов нет: даём сканеру короткую паузу
                cont.resume(Unit)
            }
        }
        kotlinx.coroutines.delay(800)
    }

    /** После записи: сбросить кэши обложек и названий и попросить систему перечитать файл в медиатеке. */
    suspend fun afterWrite(ctx: Context, path: String) {
        Tracks.invalidate(path)
        MusicCovers.clear()
        withTimeoutOrNull(4000) {
            suspendCancellableCoroutine<Unit> { cont ->
                MediaScannerConnection.scanFile(ctx.applicationContext, arrayOf(path), null) { _, _ ->
                    if (cont.isActive) cont.resume(Unit)
                }
            }
        }
    }
}

@Composable
private fun TagField(
    fields: MutableMap<String, String>,
    key: String,
    label: String,
    modifier: Modifier = Modifier.fillMaxWidth(),
    numeric: Boolean = false,
    minLines: Int = 1,
    maxLines: Int = 1,
) {
    OutlinedTextField(
        value = fields[key].orEmpty(),
        onValueChange = { v -> fields[key] = if (numeric) v.filter { it.isDigit() }.take(5) else v },
        label = { Text(label) },
        singleLine = maxLines == 1,
        minLines = minLines,
        maxLines = maxLines,
        keyboardOptions = if (numeric) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default,
        modifier = modifier,
    )
}

/**
 * Редактор тегов одного файла: название, исполнители, альбом, год, жанр, номера, комментарий, текст и обложка.
 * Меняются только изменённые поля, остальные теги файла остаются как были.
 */
@Composable
internal fun TagEditorDialog(path: String, onDismiss: () -> Unit, onSaved: () -> Unit = {}) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val cs = MaterialTheme.colorScheme
    val file = remember(path) { File(path) }

    var loadError by remember { mutableStateOf<String?>(null) }
    var original by remember { mutableStateOf<AudioTagIO.Tags?>(null) }
    val fields = remember { mutableStateMapOf<String, String>() }
    var coverMode by remember { mutableIntStateOf(AudioTagIO.COVER_KEEP) }
    var newCover by remember { mutableStateOf<TagEdit.Prepared?>(null) }
    var saving by remember { mutableStateOf(false) }
    var saveError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(path) {
        TagEdit.load(path)
            .onSuccess { t ->
                original = t
                fields.clear()
                fields.putAll(t.fields)
            }
            .onFailure { loadError = it.message ?: "Не удалось прочитать теги" }
    }

    val current by produceState<ImageBitmap?>(Tracks.peek(path, 400)?.cover, path) {
        value = Tracks.load(path, 400).cover
    }
    val shownCover: ImageBitmap? = when (coverMode) {
        AudioTagIO.COVER_REPLACE -> newCover?.preview
        AudioTagIO.COVER_REMOVE -> null
        else -> current
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            val p = TagEdit.prepareCover(ctx, uri)
            if (p == null) {
                Toast.makeText(ctx, "Не удалось открыть картинку", Toast.LENGTH_SHORT).show()
            } else {
                newCover = p
                coverMode = AudioTagIO.COVER_REPLACE
            }
        }
    }

    val dirty = original?.let { o ->
        coverMode != AudioTagIO.COVER_KEEP ||
            AudioTagIO.KEYS.any { fields[it].orEmpty().trim() != o.fields[it].orEmpty().trim() }
    } ?: false

    fun save() {
        val o = original ?: return
        saving = true
        saveError = null
        scope.launch {
            val edited = HashMap<String, String>(fields)
            val r = TagEdit.write(path, edited, o.fields, coverMode, newCover?.cover)
            if (r.isSuccess) {
                TagEdit.afterWrite(ctx, path)
                Toast.makeText(ctx, "Теги сохранены", Toast.LENGTH_SHORT).show()
                onSaved()
                onDismiss()
            } else {
                saving = false
                saveError = r.exceptionOrNull()?.message ?: "Не удалось сохранить"
            }
        }
    }

    Dialog(
        onDismissRequest = { if (!saving) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false),
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = cs.surfaceContainerHigh,
            modifier = Modifier.padding(12.dp).widthIn(max = 920.dp).fillMaxWidth().fillMaxHeight(0.94f),
        ) {
            Column(Modifier.fillMaxSize()) {
                Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 12.dp)) {
                    Text("Теги", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        listOfNotNull(
                            original?.format?.takeIf { it.isNotEmpty() },
                            if (file.isFile) formatSize(file.length()) else null,
                            file.name,
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                HorizontalDivider()

                val err = loadError
                if (err != null) {
                    Box(Modifier.weight(1f).fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        Text(err, color = cs.onSurfaceVariant)
                    }
                } else if (original == null) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else {
                    @Composable
                    fun CoverBlock() {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(Modifier.size(200.dp).clip(RoundedCornerShape(20.dp)).clickable(enabled = !saving) { picker.launch("image/*") }) {
                                CoverArt(shownCover, Modifier.fillMaxSize(), 20)
                            }
                            OutlinedButton(onClick = { picker.launch("image/*") }, enabled = !saving, modifier = Modifier.fillMaxWidth()) {
                                Text("Выбрать картинку")
                            }
                            if (shownCover != null) {
                                TextButton(
                                    onClick = { coverMode = AudioTagIO.COVER_REMOVE },
                                    enabled = !saving,
                                    modifier = Modifier.fillMaxWidth(),
                                ) { Text("Убрать обложку") }
                            }
                            if (coverMode != AudioTagIO.COVER_KEEP) {
                                TextButton(
                                    onClick = { coverMode = AudioTagIO.COVER_KEEP; newCover = null },
                                    enabled = !saving,
                                    modifier = Modifier.fillMaxWidth(),
                                ) { Text("Вернуть прежнюю") }
                            }
                        }
                    }

                    @Composable
                    fun Fields() {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            TagField(fields, "title", "Название")
                            TagField(fields, "artist", "Исполнитель")
                            TagField(fields, "album", "Альбом")
                            TagField(fields, "albumartist", "Исполнитель альбома")
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                TagField(fields, "year", "Год", Modifier.weight(1f))
                                TagField(fields, "genre", "Жанр", Modifier.weight(1f))
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                TagField(fields, "track", "Номер трека", Modifier.weight(1f), numeric = true)
                                TagField(fields, "tracktotal", "Всего треков", Modifier.weight(1f), numeric = true)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                TagField(fields, "disc", "Номер диска", Modifier.weight(1f), numeric = true)
                                TagField(fields, "disctotal", "Всего дисков", Modifier.weight(1f), numeric = true)
                            }
                            TagField(fields, "composer", "Композитор")
                            TagField(fields, "comment", "Комментарий", minLines = 2, maxLines = 4)
                            TagField(fields, "lyrics", "Текст песни", minLines = 4, maxLines = 10)
                        }
                    }

                    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                        if (maxWidth >= 640.dp) {
                            Row(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
                                Column(Modifier.width(220.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(top = 16.dp, bottom = 16.dp)) {
                                    CoverBlock()
                                }
                                Spacer(Modifier.width(24.dp))
                                Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(vertical = 16.dp)) {
                                    Fields()
                                }
                            }
                        } else {
                            Column(
                                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                    Box(Modifier.width(220.dp)) { CoverBlock() }
                                }
                                Fields()
                            }
                        }
                    }
                }

                HorizontalDivider()
                saveError?.let {
                    Text(
                        it, Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                        color = cs.error, style = MaterialTheme.typography.bodyMedium,
                    )
                }
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (saving) {
                        CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp)
                        Spacer(Modifier.width(16.dp))
                    }
                    TextButton(onClick = onDismiss, enabled = !saving) { Text("Отмена") }
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = { save() }, enabled = dirty && !saving && original != null) { Text("Сохранить") }
                }
            }
        }
    }
}
