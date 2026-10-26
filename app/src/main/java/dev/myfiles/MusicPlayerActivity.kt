package dev.myfiles

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.os.Build
import android.os.Bundle
import android.util.LruCache
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.media3.common.PlaybackParameters
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.border
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.ui.unit.Dp
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.unit.IntOffset
import androidx.compose.animation.togetherWith
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.runtime.withFrameNanos
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

class MusicPlayerActivity : ComponentActivity() {
    private var controller by mutableStateOf<MediaController?>(null)
    private var future: ListenableFuture<MediaController>? = null

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        edgeToEdgeDark()
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        // null — активити открыта из уведомления: просто подключаемся к уже играющей сессии
        val playlist = Viewers.playlist(intent, Kind.AUDIO)
        val fresh = savedInstanceState == null

        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        val f = MediaController.Builder(this, token).buildAsync()
        future = f
        f.addListener({
            val c = runCatching { f.get() }.getOrNull() ?: return@addListener
            controller = c
            if (playlist != null && fresh) {
                c.setMediaItems(playlist.files.map(Viewers::mediaItem), playlist.index, 0L)
                c.prepare()
                c.play()
            }
        }, ContextCompat.getMainExecutor(this))

        setContent {
            FilesTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    MusicScreen(controller) { finish() }
                }
            }
        }
    }

    override fun onDestroy() {
        // Воспроизведение продолжается в сервисе, отпускаем только контроллер
        future?.let { MediaController.releaseFuture(it) }
        future = null
        controller = null
        super.onDestroy()
    }
}


// ======================= Данные о треке =======================

internal class TrackInfo(val title: String, val artist: String, val durationMs: Long, val cover: ImageBitmap?)

private fun decodeScaled(bytes: ByteArray, maxPx: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    var sample = 1
    while (bounds.outWidth / sample > maxPx * 2 || bounds.outHeight / sample > maxPx * 2) sample *= 2
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
}

/** Название, исполнитель, длительность и обложка из тегов файла (с кэшем). */
internal object Tracks {
    private val cache = LruCache<String, TrackInfo>(300)

    /** Растёт после правки тегов: экраны с названием и обложкой перечитывают файл. */
    var rev by mutableIntStateOf(0)
        private set

    /** Файл изменился (теги, обложка): забываем всё, что о нём кэшировано. */
    fun invalidate(path: String) {
        val prefix = "$path#"
        for (k in cache.snapshot().keys) if (k.startsWith(prefix)) cache.remove(k)
        rev++
    }

    fun peek(path: String, maxPx: Int): TrackInfo? = cache.get("$path#$maxPx")

    suspend fun load(path: String, maxPx: Int): TrackInfo = withContext(Dispatchers.IO) {
        val key = "$path#$maxPx"
        cache.get(key) ?: run {
            val file = File(path)
            val r = MediaMetadataRetriever()
            val info = try {
                r.setDataSource(path)
                val art = r.embeddedPicture?.let { decodeScaled(it, maxPx) }?.asImageBitmap()
                TrackInfo(
                    title = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.takeIf { it.isNotBlank() }
                        ?: file.nameWithoutExtension,
                    artist = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST).orEmpty(),
                    durationMs = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L,
                    cover = art,
                )
            } catch (e: Exception) {
                TrackInfo(file.nameWithoutExtension, "", 0L, null)
            } finally {
                runCatching { r.release() }
            }
            cache.put(key, info)
            info
        }
    }
}

/** Избранные треки. */
internal object Favorites {
    private fun p(ctx: Context) = ctx.getSharedPreferences("files_prefs", Context.MODE_PRIVATE)
    fun load(ctx: Context): Set<String> = p(ctx).getStringSet("music_fav", emptySet())?.toSet() ?: emptySet()
    fun save(ctx: Context, set: Set<String>) {
        p(ctx).edit().putStringSet("music_fav", set).apply()
    }
}

// ======================= Текст песни (.lrc) =======================

private class LyricLine(val timeMs: Long, val text: String)
private class Lyrics(val lines: List<LyricLine>, val synced: Boolean)

private sealed interface LyricsUi {
    data object Searching : LyricsUi
    class Ready(val lyrics: Lyrics, val source: String) : LyricsUi
    data object Instrumental : LyricsUi
    data object NotFound : LyricsUi
    data object Error : LyricsUi
    data object Off : LyricsUi
}

private val LRC_TAG = Regex("\\[(\\d{1,3}):(\\d{1,2})(?:[.:](\\d{1,3}))?]")

private fun loadLocalLyrics(path: String): Lyrics? {
    val audio = File(path)
    val dir = audio.parentFile ?: return null
    val base = audio.nameWithoutExtension
    val dirs = listOfNotNull(dir, File(dir, "Lyrics"), File(dir, "lyrics"), File(dir, "Lrc"), File(dir, "lrc"))
        .filter { it.isDirectory }
    var plain: Lyrics? = null
    for (d in dirs) {
        for (ext in listOf("lrc", "LRC", "Lrc", "txt", "TXT")) {
            val f = File(d, "$base.$ext")
            if (!f.isFile || f.length() > 2_000_000) continue
            val parsed = runCatching { parseLrc(f.readText()) }.getOrNull() ?: continue
            if (parsed.synced) return parsed
            if (plain == null) plain = parsed
        }
    }
    return plain
}

private fun parseLrc(source: String): Lyrics? {
    val raw = source.removePrefix("\uFEFF")
    val timed = ArrayList<LyricLine>()
    val plain = ArrayList<LyricLine>()
    for (line in raw.lineSequence()) {
        val tags = LRC_TAG.findAll(line).toList()
        val text = LRC_TAG.replace(line, "").trim()
        if (tags.isEmpty()) {
            // служебные теги вида [ar:...] пропускаем
            if (text.isNotEmpty() && !(text.startsWith("[") && text.contains(":") && text.endsWith("]"))) {
                plain += LyricLine(-1L, text)
            }
            continue
        }
        for (t in tags) {
            val min = t.groupValues[1].toLong()
            val sec = t.groupValues[2].toLong()
            val frac = t.groupValues[3]
            val ms = when (frac.length) {
                0 -> 0L
                1 -> frac.toLong() * 100
                2 -> frac.toLong() * 10
                else -> frac.take(3).toLong()
            }
            timed += LyricLine(min * 60_000 + sec * 1000 + ms, text)
        }
    }
    return when {
        timed.isNotEmpty() -> Lyrics(timed.sortedBy { it.timeMs }, synced = true)
        plain.isNotEmpty() -> Lyrics(plain, synced = false)
        else -> null
    }
}

// ======================= Тема по обложке =======================

@Composable
internal fun CoverTheme(cover: ImageBitmap?, content: @Composable () -> Unit) {
    val base = MaterialTheme.colorScheme
    val target = remember(cover, base) {
        cover?.let { runCatching { darkSchemeFrom(coverSeed(it)) }.getOrNull() } ?: base
    }
    // Всегда одна и та же иерархия (без ветвления), иначе при смене цвета пересоздаются шторки и диалоги внутри
    MaterialTheme(colorScheme = animateScheme(target), content = content)
}

/** Плавный переход всей палитры к новой. */
@Composable
private fun animateScheme(t: ColorScheme): ColorScheme {
    val spec = tween<Color>(700)
    @Composable
    fun a(c: Color) = animateColorAsState(c, spec, label = "scheme").value
    return t.copy(
        primary = a(t.primary), onPrimary = a(t.onPrimary),
        primaryContainer = a(t.primaryContainer), onPrimaryContainer = a(t.onPrimaryContainer),
        inversePrimary = a(t.inversePrimary),
        secondary = a(t.secondary), onSecondary = a(t.onSecondary),
        secondaryContainer = a(t.secondaryContainer), onSecondaryContainer = a(t.onSecondaryContainer),
        tertiary = a(t.tertiary), onTertiary = a(t.onTertiary),
        tertiaryContainer = a(t.tertiaryContainer), onTertiaryContainer = a(t.onTertiaryContainer),
        background = a(t.background), onBackground = a(t.onBackground),
        surface = a(t.surface), onSurface = a(t.onSurface),
        surfaceVariant = a(t.surfaceVariant), onSurfaceVariant = a(t.onSurfaceVariant),
        surfaceTint = a(t.surfaceTint),
        inverseSurface = a(t.inverseSurface), inverseOnSurface = a(t.inverseOnSurface),
        error = a(t.error), onError = a(t.onError),
        errorContainer = a(t.errorContainer), onErrorContainer = a(t.onErrorContainer),
        outline = a(t.outline), outlineVariant = a(t.outlineVariant), scrim = a(t.scrim),
        surfaceBright = a(t.surfaceBright), surfaceDim = a(t.surfaceDim),
        surfaceContainer = a(t.surfaceContainer), surfaceContainerHigh = a(t.surfaceContainerHigh),
        surfaceContainerHighest = a(t.surfaceContainerHighest),
        surfaceContainerLow = a(t.surfaceContainerLow), surfaceContainerLowest = a(t.surfaceContainerLowest),
    )
}

/** Всё, что меняется при переключении трека (обложка, названия): уезжает и приезжает целиком. */
private data class Slide(val id: String, val index: Int, val cover: ImageBitmap?, val title: String, val subtitle: String, val artist: String)

// ======================= Экран =======================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MusicScreen(c: MediaController?, onBack: () -> Unit) {
    if (c == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    val context = androidx.compose.ui.platform.LocalContext.current

    var isPlaying by remember(c) { mutableStateOf(c.isPlaying) }
    var meta by remember(c) { mutableStateOf(c.mediaMetadata) }
    var duration by remember(c) { mutableLongStateOf(c.duration.coerceAtLeast(0L)) }
    var position by remember(c) { mutableLongStateOf(c.currentPosition) }
    var shuffle by remember(c) { mutableStateOf(c.shuffleModeEnabled) }
    var repeat by remember(c) { mutableIntStateOf(c.repeatMode) }
    var index by remember(c) { mutableIntStateOf(c.currentMediaItemIndex) }
    var speed by remember(c) { mutableFloatStateOf(c.playbackParameters.speed) }
    var currentId by remember(c) { mutableStateOf(c.currentMediaItem?.mediaId.orEmpty()) }
    var dragging by remember { mutableStateOf<Float?>(null) }
    var menu by remember { mutableStateOf(false) }
    var showSpeed by remember { mutableStateOf(false) }
    var showDetails by remember { mutableStateOf(false) }
    var showTagEditor by remember { mutableStateOf(false) }
    var showQueue by remember { mutableStateOf(false) }
    var lyricsOpen by remember { mutableStateOf(false) }
    var seekHint by remember { mutableIntStateOf(0) }
    var seekHintTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(seekHintTick) {
        if (seekHintTick > 0) { delay(700); seekHint = 0 }
    }
    var favorites by remember { mutableStateOf(Favorites.load(context)) }

    DisposableEffect(c) {
        val listener = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                isPlaying = player.isPlaying
                meta = player.mediaMetadata
                duration = player.duration.coerceAtLeast(0L)
                shuffle = player.shuffleModeEnabled
                repeat = player.repeatMode
                index = player.currentMediaItemIndex
                speed = player.playbackParameters.speed
                currentId = player.currentMediaItem?.mediaId.orEmpty()
            }
        }
        c.addListener(listener)
        onDispose { c.removeListener(listener) }
    }

    LaunchedEffect(c) {
        while (true) {
            position = c.currentPosition
            delay(if (lyricsOpen) 200 else 500)
        }
    }

    // Обложка: сначала из плеера, иначе читаем теги сами
    // Теги храним вместе с путём: после смены трека чужие данные не подставляются, пока грузятся новые
    val tagLoaded by produceState<Pair<String, TrackInfo>?>(null, currentId, Tracks.rev) {
        value = null
        if (currentId.isNotEmpty()) value = currentId to Tracks.load(currentId, 1024)
    }
    val tagInfo: TrackInfo? = tagLoaded?.takeIf { it.first == currentId }?.second
    val cover = remember(meta.artworkData?.size, currentId, tagInfo) {
        meta.artworkData?.let { bytes ->
            runCatching { decodeScaled(bytes, 1024)?.asImageBitmap() }.getOrNull()
        } ?: tagInfo?.cover
    }
    val title = tagInfo?.title ?: meta.title?.toString().orEmpty()
    val artist = tagInfo?.artist?.takeIf { it.isNotBlank() } ?: meta.artist?.toString().orEmpty()
    val folder = remember(currentId) { File(currentId).parentFile?.name.orEmpty() }
    val subtitle = remember(currentId, artist) {
        val f = File(currentId)
        listOfNotNull(
            if (f.isFile) formatSize(f.length()) else null,
            f.extension.uppercase().takeIf { it.isNotEmpty() },
            artist.takeIf { it.isNotBlank() },
        ).joinToString(" • ")
    }
    var lyricsRetry by remember { mutableIntStateOf(0) }
    val onlineLyrics = remember { ViewerPrefs.onlineLyrics(context) }
    val lyricsUi by produceState<LyricsUi>(LyricsUi.Searching, currentId, tagInfo, lyricsRetry) {
        value = LyricsUi.Searching // не показываем текст предыдущей песни, пока ищем
        if (currentId.isEmpty()) { value = LyricsUi.NotFound; return@produceState }
        // 1) файл рядом с треком (.lrc, .txt)
        val local = withContext(Dispatchers.IO) { loadLocalLyrics(currentId) }
        if (local != null && local.synced) { value = LyricsUi.Ready(local, ".lrc"); return@produceState }
        // 2) текст в тегах файла
        val embedded = withContext(Dispatchers.IO) { LyricsTags.read(currentId)?.let { parseLrc(it) } }
        if (embedded != null && embedded.synced) { value = LyricsUi.Ready(embedded, "теги файла"); return@produceState }
        val offline: LyricsUi.Ready? = when {
            local != null -> LyricsUi.Ready(local, ".txt")
            embedded != null -> LyricsUi.Ready(embedded, "теги файла")
            else -> null
        }
        if (!onlineLyrics) { value = offline ?: LyricsUi.Off; return@produceState }
        val ti = tagInfo
        if (ti == null) { value = LyricsUi.Searching; return@produceState }
        // 3) интернет: LRCLIB, NetEase, lyrics.ovh
        val r = LrcLib.fetch(context, currentId, ti.title, ti.artist, ti.durationMs)
        value = when (r) {
            is LrcLib.Result.Found -> {
                val parsed = parseLrc(r.text)
                when {
                    parsed != null && (parsed.synced || offline == null) -> LyricsUi.Ready(parsed, r.source)
                    else -> offline ?: LyricsUi.NotFound
                }
            }
            LrcLib.Result.Instrumental -> offline ?: LyricsUi.Instrumental
            LrcLib.Result.NotFound -> offline ?: LyricsUi.NotFound
            LrcLib.Result.Error -> offline ?: LyricsUi.Error
        }
    }
    val lyrics = (lyricsUi as? LyricsUi.Ready)?.lyrics

    // Пока теги нового трека грузятся, остаётся предыдущий слайд: смена обложки, текста и цвета идёт одним плавным переходом
    val slideHold = remember { arrayOfNulls<Slide>(1) }
    val fresh = Slide(currentId, index, cover, title, subtitle, artist)
    val slide: Slide = if (tagInfo != null || currentId.isEmpty() || slideHold[0] == null) fresh.also { slideHold[0] = it } else slideHold[0]!!

    val useCoverColors = remember { ViewerPrefs.coverColors(context) }
    val wavySeek = remember { ViewerPrefs.wavySeek(context) }
    val seekDot = remember { ViewerPrefs.seekDot(context) }
    CoverTheme(if (useCoverColors) slide.cover else null) {
        val cs = MaterialTheme.colorScheme
        Surface(Modifier.fillMaxSize(), color = cs.background) {
            val wide = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 840
                val fav = currentId in favorites
                val onFav = {
                    favorites = if (fav) favorites - currentId else favorites + currentId
                    Favorites.save(context, favorites)
                }

                val doubleSeek: (Int) -> Unit = { dir ->
                    val limit = if (duration > 0) duration else Long.MAX_VALUE
                    c.seekTo((c.currentPosition + dir * 10_000L).coerceIn(0L, limit))
                    seekHint = (if (seekHint * dir > 0) seekHint else 0) + dir * 10
                    seekHintTick++
                }
                // Вперёд — содержимое уезжает вправо, новое приезжает слева; назад — наоборот
                val slideSpec: AnimatedContentTransitionScope<Slide>.() -> ContentTransform = {
                    if (initialState.id == targetState.id) {
                        EnterTransition.None togetherWith ExitTransition.None
                    } else {
                        val dir = if (targetState.index >= initialState.index) 1 else -1
                        val move = spring<IntOffset>(dampingRatio = 0.9f, stiffness = 240f)
                        (slideInHorizontally(move) { dir * it } + fadeIn(tween(350))) togetherWith
                            (slideOutHorizontally(move) { -dir * it } + fadeOut(tween(220)))
                    }
                }


                @Composable fun TopHeader() {
                // ---- шапка ----
                Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Свернуть", modifier = Modifier.size(32.dp))
                    }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Из папки", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
                        Text(
                            folder,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, contentDescription = "Ещё") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(
                                text = { Text("Скорость воспроизведения") },
                                onClick = { menu = false; showSpeed = true },
                            )
                            DropdownMenuItem(
                                text = { Text("Изменить теги") },
                                onClick = { menu = false; showTagEditor = true },
                            )
                            DropdownMenuItem(
                                text = { Text("Свойства") },
                                onClick = { menu = false; showDetails = true },
                            )
                        }
                    }
                }


                }
                @Composable fun ColumnScope.CoverBlock() {
                    Box(
                        Modifier.weight(1f).fillMaxWidth().pointerInput(Unit) {
                            detectTapGestures(onDoubleTap = { o -> doubleSeek(if (o.x < size.width / 2f) -1 else 1) })
                        },
                    ) {
                        AnimatedContent(
                            targetState = slide,
                            transitionSpec = slideSpec,
                            contentKey = { it.id },
                            modifier = Modifier.fillMaxSize(),
                            label = "track",
                        ) { sl ->
                            Column(Modifier.fillMaxSize()) {
                                // ---- большая обложка ----
                                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                    val side = min(maxWidth, maxHeight)
                                    CoverArt(sl.cover, Modifier.size(side), 36)
                                }
                                Spacer(Modifier.height(20.dp))
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            sl.title,
                                            fontSize = 30.sp,
                                            fontWeight = FontWeight.Bold,
                                            lineHeight = 36.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            sl.subtitle,
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = cs.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    FavButton(fav, onFav)
                                }
                            }
                        }
                        // подсказка двойного нажатия: «+10 с» / «−10 с»
                        if (seekHint != 0) {
                            val fwd = seekHint > 0
                            Box(
                                Modifier
                                    .align(if (fwd) Alignment.CenterEnd else Alignment.CenterStart)
                                    .padding(horizontal = 12.dp)
                                    .size(96.dp)
                                    .clip(CircleShape)
                                    .background(cs.primary.copy(alpha = 0.92f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(
                                        if (fwd) Icons.Rounded.Forward10 else Icons.Rounded.Replay10, null,
                                        Modifier.size(34.dp), tint = cs.onPrimary,
                                    )
                                    Text(
                                        (if (fwd) "+" else "−") + kotlin.math.abs(seekHint) + " с",
                                        style = MaterialTheme.typography.labelLarge, color = cs.onPrimary,
                                    )
                                }
                            }
                        }
                    }

                }
                @Composable fun ColumnScope.LyricsBlock(compact: Boolean) {
                    if (compact) {
                    // ---- компактная шапка + текст ----
                    AnimatedContent(
                        targetState = slide,
                        transitionSpec = slideSpec,
                        contentKey = { it.id },
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                        label = "trackHead",
                    ) { sl ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            CoverArt(sl.cover, Modifier.size(68.dp), 18)
                            Spacer(Modifier.width(16.dp))
                            Column(Modifier.weight(1f)) {
                                Text(sl.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    sl.artist,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = cs.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            FavButton(fav, onFav)
                        }
                    }
                    }
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        LyricsView(lyricsUi, { c.currentPosition }, isPlaying, onRetry = { lyricsRetry++ }) { c.seekTo(it) }
                    }
                
                }
                @Composable fun SeekAndControls() {
                  Column {
                // ---- перемотка ----
                val total = duration.coerceAtLeast(1L).toFloat()
                SeekBar(
                    value = dragging ?: (position / total).coerceIn(0f, 1f),
                    onValueChange = { dragging = it },
                    onValueChangeFinished = {
                        dragging?.let { c.seekTo((it * total).toLong()) }
                        dragging = null
                    },
                    playing = isPlaying,
                    smooth = { (c.currentPosition / total).coerceIn(0f, 1f) },
                    wavy = wavySeek,
                    showDot = seekDot,
                )
                Row(Modifier.fillMaxWidth()) {
                    val shown = dragging?.let { (it * total).toLong() } ?: position
                    Text(formatTime(shown), style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
                    Spacer(Modifier.weight(1f))
                    Text(
                        "−" + formatTime((duration - shown).coerceAtLeast(0L)),
                        style = MaterialTheme.typography.labelLarge,
                        color = cs.onSurfaceVariant,
                    )
                }

                // ---- кнопки ----
                Controls(
                    isPlaying = isPlaying,
                    shuffle = shuffle,
                    repeat = repeat,
                    onShuffle = { c.shuffleModeEnabled = !shuffle },
                    onPrev = { c.seekToPreviousMediaItem() },
                    onPlay = { if (isPlaying) c.pause() else { if (c.playbackState == Player.STATE_IDLE) c.prepare(); c.play() } },
                    onNext = { c.seekToNextMediaItem() },
                    onRepeat = {
                        c.repeatMode = when (repeat) {
                            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                            else -> Player.REPEAT_MODE_OFF
                        }
                    },
                )


                  }
                }
                @Composable fun Pills(showText: Boolean) {
                // ---- нижние «пилюли» ----
                val speedLabel = (if (speed % 1f == 0f) speed.toInt().toString() else speed.toString().replace('.', ',')) + "×"
                Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 28.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    PillButton(
                        speedLabel, Icons.Rounded.Speed, speed != 1f,
                        RoundedCornerShape(32.dp, 8.dp, 8.dp, 32.dp), Modifier.weight(1f),
                    ) { showSpeed = true }
                    if (showText) PillButton(
                        "Текст", Icons.AutoMirrored.Rounded.Notes, lyricsOpen,
                        RoundedCornerShape(8.dp), Modifier.weight(1f),
                    ) { lyricsOpen = !lyricsOpen; if (lyricsOpen && wide) showQueue = false }
                    PillButton(
                        "Далее", Icons.AutoMirrored.Rounded.QueueMusic, wide && showQueue,
                        RoundedCornerShape(if (showText) 8.dp else 8.dp, 32.dp, 32.dp, 8.dp), Modifier.weight(1f),
                    ) { showQueue = if (wide) !showQueue else true; if (wide && showQueue) lyricsOpen = false }
                }
                }

                if (c.mediaItemCount == 0) {
                    Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 24.dp)) {
                        TopHeader()
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("Ничего не играет", color = cs.onSurfaceVariant)
                        }
                    }
                } else if (wide && (lyricsOpen || showQueue)) {
                    // ---- планшет: слева обложка и управление, справа текст или очередь ----
                    Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 32.dp)) {
                        TopHeader()
                        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(56.dp)) {
                            Column(Modifier.weight(0.42f).fillMaxHeight()) {
                                CoverBlock()
                                SeekAndControls()
                                Pills(showText = true)
                            }
                            Column(Modifier.weight(0.58f).fillMaxHeight()) {
                                if (showQueue) {
                                    QueueSheet(c, index, isPlaying, shuffle, Modifier.fillMaxSize()) { i ->
                                        c.seekTo(i, 0L)
                                        c.play()
                                    }
                                } else {
                                    LyricsBlock(compact = false)
                                }
                            }
                        }
                    }
                } else {
                    Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 24.dp)) {
                        TopHeader()
                        if (!lyricsOpen || wide) CoverBlock() else LyricsBlock(compact = true)
                        SeekAndControls()
                        Pills(showText = true)
                    }
                }
        }

        if (showQueue && !androidx.compose.ui.platform.LocalConfiguration.current.let { it.screenWidthDp >= 840 }) {
            val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(
                onDismissRequest = { showQueue = false },
                sheetState = sheet,
                containerColor = cs.surfaceContainerLow,
            ) {
                QueueSheet(c, index, isPlaying, shuffle) { i ->
                    c.seekTo(i, 0L)
                    c.play()
                }
            }
        }
        if (showSpeed) {
            SpeedSheet(
                speed = speed,
                pitchWithSpeed = c.playbackParameters.pitch != 1f,
                onChange = { sp, pitchOn -> c.playbackParameters = PlaybackParameters(sp, if (pitchOn) sp else 1f) },
                onDismiss = { showSpeed = false },
            )
        }
        if (showDetails && currentId.isNotEmpty()) {
            PropertiesDialog(File(currentId)) { showDetails = false }
        }
        if (showTagEditor && currentId.isNotEmpty()) {
            TagEditorDialog(path = currentId, onDismiss = { showTagEditor = false })
        }
    }
}

// ======================= Элементы плеера =======================

@Composable
internal fun CoverArt(cover: ImageBitmap?, modifier: Modifier, corner: Int) {
    val cs = MaterialTheme.colorScheme
    Box(
        modifier.clip(RoundedCornerShape(corner.dp)).background(cs.secondaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        if (cover != null) {
            Image(cover, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Icon(Icons.Rounded.MusicNote, null, Modifier.fillMaxSize(0.4f), tint = cs.onSecondaryContainer)
        }
    }
}

@Composable
private fun FavButton(on: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val bg by animateColorAsState(if (on) cs.primary else Color.Transparent, label = "fav")
    Box(
        Modifier.size(56.dp).clip(RoundedCornerShape(18.dp)).background(bg).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            if (on) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            contentDescription = "В избранное",
            tint = if (on) cs.onPrimary else cs.onSurface,
        )
    }
}

/** Кнопка, которая на нажатии «втягивается»: ширина растёт, радиус скругления пружинит. */
@Composable
internal fun MorphButton(
    width: Dp,
    height: Dp,
    radiusIdle: Dp,
    radiusActive: Dp,
    active: Boolean,
    container: Color,
    modifier: Modifier = Modifier,
    badge: String? = null,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val w by animateDpAsState(if (pressed) width + 8.dp else width, spring(1f, 700f), label = "w")
    val r by animateDpAsState(
        if (pressed) minOf(radiusIdle, radiusActive) * 0.8f else if (active) radiusActive else radiusIdle,
        spring(0.55f, 520f), label = "r",
    )
    val bg by animateColorAsState(container, spring(1f, 600f), label = "bg")
    // место под максимальную ширину, чтобы соседи не прыгали
    Box(modifier.size(width + 8.dp, height), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .size(w, height)
                .clip(RoundedCornerShape(r))
                .background(bg)
                .clickable(interactionSource = src, indication = LocalIndication.current, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            content()
            if (badge != null) {
                val cs = MaterialTheme.colorScheme
                Box(
                    Modifier.align(Alignment.TopEnd).offset(x = (-4).dp, y = 4.dp).size(16.dp)
                        .clip(CircleShape).background(cs.primary),
                    contentAlignment = Alignment.Center,
                ) { Text(badge, fontSize = 10.sp, color = cs.onPrimary) }
            }
        }
    }
}

@Composable
private fun Controls(
    isPlaying: Boolean,
    shuffle: Boolean,
    repeat: Int,
    onShuffle: () -> Unit,
    onPrev: () -> Unit,
    onPlay: () -> Unit,
    onNext: () -> Unit,
    onRepeat: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val repeatOn = repeat != Player.REPEAT_MODE_OFF
    BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
    // на узких экранах кнопки уменьшаются, иначе они вплотную друг к другу
    val k = if (maxWidth < 340.dp) 0.88f else 1f
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SlotButton { MorphButton(
            48.dp * k, 48.dp * k, 24.dp, 14.dp, shuffle,
            if (shuffle) cs.secondaryContainer else Color.Transparent, onClick = onShuffle,
        ) {
            Icon(
                Icons.Rounded.Shuffle, "Перемешать", Modifier.size(24.dp),
                tint = if (shuffle) cs.onSecondaryContainer else cs.onSurfaceVariant,
            )
        }
        }
        SlotButton { MorphButton(64.dp * k, 64.dp * k, 32.dp, 18.dp, false, cs.secondaryContainer, onClick = onPrev) {
            Icon(Icons.Rounded.SkipPrevious, "Предыдущий", Modifier.size(30.dp), tint = cs.onSecondaryContainer)
        }
        }
        // пауза — «квадратик», воспроизведение — круг
        SlotButton { MorphButton(88.dp * k, 88.dp * k, 44.dp, 28.dp, isPlaying, cs.primary, onClick = onPlay) {
            Icon(
                if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                if (isPlaying) "Пауза" else "Играть", Modifier.size(40.dp), tint = cs.onPrimary,
            )
        }
        }
        SlotButton { MorphButton(64.dp * k, 64.dp * k, 32.dp, 18.dp, false, cs.secondaryContainer, onClick = onNext) {
            Icon(Icons.Rounded.SkipNext, "Следующий", Modifier.size(30.dp), tint = cs.onSecondaryContainer)
        }
        }
        SlotButton { MorphButton(
            48.dp * k, 48.dp * k, 24.dp, 14.dp, repeatOn,
            if (repeatOn) cs.secondaryContainer else Color.Transparent,
            badge = if (repeat == Player.REPEAT_MODE_ONE) "1" else null, onClick = onRepeat,
        ) {
            Icon(
                if (repeat == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                "Повтор", Modifier.size(24.dp),
                tint = if (repeatOn) cs.onSecondaryContainer else cs.onSurfaceVariant,
            )
        }
        }
    }
    }
}

@Composable
private fun RowScope.SlotButton(content: @Composable () -> Unit) {
    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { content() }
}

@Composable
private fun PillButton(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    shape: Shape,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val bg by animateColorAsState(if (selected) cs.primary else cs.surfaceContainerHigh, label = "pill")
    val fg = if (selected) cs.onPrimary else cs.onSurface
    Row(
        modifier
            .height(52.dp)
            .clip(if (selected) RoundedCornerShape(32.dp) else shape)
            .background(bg)
            .clickable(onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = fg, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, color = fg, style = MaterialTheme.typography.titleMedium, maxLines = 1)
    }
}

// ======================= Текст =======================

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LyricsView(ui: LyricsUi, positionNow: () -> Long, playing: Boolean, onRetry: () -> Unit, onSeek: (Long) -> Unit) {
    val cs = MaterialTheme.colorScheme
    if (ui !is LyricsUi.Ready) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                when (ui) {
                    LyricsUi.Searching -> {
                        LinearWavyProgressIndicator(Modifier.width(120.dp))
                        Spacer(Modifier.height(16.dp))
                        Text("Поиск текста песни…", color = cs.onSurfaceVariant, textAlign = TextAlign.Center)
                    }
                    LyricsUi.Instrumental -> Text("Инструментальная композиция", color = cs.onSurfaceVariant, textAlign = TextAlign.Center)
                    LyricsUi.NotFound -> {
                        Text(
                            "Текст не найден.\nМожно положить файл .lrc с тем же именем рядом с треком.",
                            color = cs.onSurfaceVariant, textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(12.dp))
                        OutlinedButton(onClick = onRetry, shapes = ButtonDefaults.shapes()) { Text("Искать снова") }
                    }
                    LyricsUi.Error -> {
                        Text("Не удалось загрузить текст.\nПроверьте подключение.", color = cs.onSurfaceVariant, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = onRetry, shapes = ButtonDefaults.shapes()) { Text("Повторить") }
                    }
                    LyricsUi.Off -> Text(
                        "Текст не найден.\nПоиск онлайн выключен в настройках плеера.",
                        color = cs.onSurfaceVariant, textAlign = TextAlign.Center,
                    )
                    is LyricsUi.Ready -> {}
                }
            }
        }
        return
    }
    val lyrics = ui.lyrics
    val lines = lyrics.lines
    val synced = lyrics.synced
    val state = rememberLazyListState()
    var current by remember(lyrics) { mutableIntStateOf(-1) }

    // Позиция читается каждый кадр (Media3 сам экстраполирует её между обновлениями),
    // поэтому смена строки происходит точно, а не раз в 200 мс.
    val lead = 120L
    LaunchedEffect(lyrics, playing) {
        if (!synced) return@LaunchedEffect
        while (true) {
            val p = positionNow() + lead
            var i = current
            val ok = (i in lines.indices && lines[i].timeMs <= p && (i + 1 >= lines.size || lines[i + 1].timeMs > p)) ||
                (i == -1 && (lines.isEmpty() || lines[0].timeMs > p))
            if (!ok) i = lines.indexOfLast { it.timeMs <= p }
            if (i != current) current = i
            if (playing) withFrameNanos { } else delay(120)
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val viewportH = maxHeight
        val topPad = viewportH * 0.3f
        val glide = remember { CubicBezierEasing(0.2f, 0f, 0f, 1f) }

        // Скольжение, а не прыжок: текущая строка плавно встаёт на 30% высоты (это и есть верхний отступ списка)
        LaunchedEffect(current, lyrics) {
            if (current < 0) return@LaunchedEffect
            if (kotlin.math.abs(state.firstVisibleItemIndex - current) > 8) state.scrollToItem(maxOf(current - 3, 0))
            val item = state.layoutInfo.visibleItemsInfo.firstOrNull { it.index == current }
            if (item == null) {
                state.animateScrollToItem(current)
                return@LaunchedEffect
            }
            val delta = item.offset.toFloat()
            if (kotlin.math.abs(delta) > 1f) state.animateScrollBy(delta, tween(700, easing = glide))
        }

        LazyColumn(
            state = state,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = topPad, bottom = viewportH * 0.6f),
        ) {
            items(lines.size) { i ->
                val line = lines[i]
                val dist = if (synced && current >= 0) kotlin.math.abs(i - current) else 0
                val active = !synced || i == current
                val emph by animateFloatAsState(
                    if (active) 1f else 0f,
                    spring(dampingRatio = 1f, stiffness = 180f), label = "lineEmph",
                )
                val blurTarget = if (synced && current >= 0 && !active) min(dist * 1.2f, 4f) else 0f
                val blur by animateFloatAsState(blurTarget, tween(450), label = "lineBlur")
                Text(
                    line.text.ifEmpty { "♪" },
                    fontSize = 30.sp,
                    lineHeight = 40.sp,
                    fontWeight = FontWeight.Bold,
                    color = cs.onSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            alpha = 0.38f + 0.62f * emph
                            val sc = 0.94f + 0.06f * emph
                            scaleX = sc; scaleY = sc
                            transformOrigin = TransformOrigin(0f, 0.5f)
                        }
                        .then(if (blur > 0.1f) Modifier.blur(blur.dp, BlurredEdgeTreatment.Unbounded) else Modifier)
                        .clickable(enabled = synced) { onSeek(line.timeMs) }
                        .padding(vertical = 10.dp),
                )
            }
        }
    }
}

// ======================= Очередь =======================

@Composable
private fun QueueSheet(c: MediaController, current: Int, playing: Boolean, shuffle: Boolean, modifier: Modifier = Modifier.fillMaxWidth().fillMaxHeight(0.92f), onPick: (Int) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val count = c.mediaItemCount
    val state = rememberLazyListState(initialFirstVisibleItemIndex = max(current - 1, 0))
    LaunchedEffect(current) { state.animateScrollToItem(max(current - 1, 0)) }
    Column(modifier) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Далее", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "$count ${plural(count, "трек", "трека", "треков")}",
                    style = MaterialTheme.typography.bodyLarge,
                    color = cs.onSurfaceVariant,
                )
            }
            Row(
                Modifier
                    .height(56.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (shuffle) cs.primary else cs.surfaceContainerHighest)
                    .clickable { c.shuffleModeEnabled = !shuffle }
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val fg = if (shuffle) cs.onPrimary else cs.onSurface
                Icon(Icons.Rounded.Shuffle, null, tint = fg)
                Spacer(Modifier.width(10.dp))
                Text("Перемешать", color = fg, style = MaterialTheme.typography.titleMedium)
            }
        }
        LazyColumn(state = state, modifier = Modifier.weight(1f), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp)) {
            items(count) { i ->
                QueueRow(c.getMediaItemAt(i).mediaId, i == current, playing) { onPick(i) }
            }
        }
    }
}

@Composable
private fun QueueRow(path: String, current: Boolean, playing: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val info by produceState(Tracks.peek(path, 160), path, Tracks.rev) { value = Tracks.load(path, 160) }
    val rowBg by animateColorAsState(if (current) cs.surfaceContainerHighest else cs.surfaceContainerHighest.copy(alpha = 0f), tween(450), label = "qrow")
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(rowBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverArt(info?.cover, Modifier.size(52.dp), 14)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                info?.title ?: File(path).nameWithoutExtension,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val artist = info?.artist.orEmpty()
            if (artist.isNotEmpty()) {
                Text(
                    artist,
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        if (current) {
            EqBars(playing, cs.onSurface)
        } else {
            val d = info?.durationMs ?: 0L
            if (d > 0) Text(formatTime(d), style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
    }
}

@Composable
internal fun EqBars(playing: Boolean, color: Color) {
    val t = rememberInfiniteTransition(label = "eq")
    val a by t.animateFloat(0.3f, 1f, infiniteRepeatable(tween(500, easing = LinearEasing), RepeatMode.Reverse), label = "a")
    val b by t.animateFloat(1f, 0.35f, infiniteRepeatable(tween(650, easing = LinearEasing), RepeatMode.Reverse), label = "b")
    val d by t.animateFloat(0.5f, 0.95f, infiniteRepeatable(tween(420, easing = LinearEasing), RepeatMode.Reverse), label = "d")
    Canvas(Modifier.size(24.dp)) {
        val w = size.width / 5f
        val hs = if (playing) listOf(a, b, d) else listOf(0.45f, 0.7f, 0.35f)
        hs.forEachIndexed { i, h ->
            val bh = size.height * h
            drawRoundRect(
                color,
                topLeft = Offset(i * 2 * w, size.height - bh),
                size = Size(w, bh),
                cornerRadius = CornerRadius(w / 2),
            )
        }
    }
}


// ======================= Скорость =======================

/** Шторка скорости: дискретная шкала 0,5×…2,0× с шагом 0,1 и чип «Питч» (тон меняется вместе со скоростью). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SpeedSheet(
    speed: Float,
    pitchWithSpeed: Boolean,
    onChange: (Float, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    var pitchOn by remember { mutableStateOf(pitchWithSpeed) }
    val step = Math.round((speed - 0.5f) / 0.1f).coerceIn(0, 15)
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = cs.surfaceContainer, shape = RoundedCornerShape(28.dp, 28.dp, 0.dp, 0.dp)) {
        Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 24.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    java.text.DecimalFormat("0.#").format(0.5 + step * 0.1).replace('.', ',') + "×",
                    fontSize = 24.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, color = cs.onSurface,
                )
                Spacer(Modifier.weight(1f))
                val bg by animateColorAsState(if (pitchOn) cs.primaryContainer else Color.Transparent, label = "pitch")
                Box(
                    Modifier
                        .height(36.dp).widthIn(min = 64.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(bg)
                        .border(1.dp, if (pitchOn) Color.Transparent else cs.outlineVariant, RoundedCornerShape(18.dp))
                        .clickable { pitchOn = !pitchOn; onChange(speed, pitchOn) }
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Питч", fontSize = 14.sp, color = if (pitchOn) cs.onPrimaryContainer else cs.onSurfaceVariant)
                }
            }
            Text(
                "Скорость воспроизведения", color = cs.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 24.dp),
            )
            DiscreteBar(step, 16, Modifier.fillMaxWidth().height(56.dp).padding(top = 12.dp, bottom = 8.dp)) { i ->
                onChange(Math.round((0.5f + i * 0.1f) * 10f) / 10f, pitchOn)
            }
        }
    }
}

@Composable
private fun DiscreteBar(index: Int, count: Int, modifier: Modifier, onIndex: (Int) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val change by rememberUpdatedState(onIndex)
    val pos by animateFloatAsState(index.toFloat(), spring(0.75f, 520f), label = "step")
    var dragging by remember { mutableStateOf(false) }
    val thumbW by animateDpAsState(if (dragging) 3.dp else 5.dp, spring(1f, 600f), label = "tw")
    val track = androidx.compose.ui.graphics.lerp(cs.surfaceContainerHigh, cs.onSurface, 0.12f)
    fun idx(x: Float, w: Float, pad: Float): Int =
        (((x - pad) / (w - 2 * pad)).coerceIn(0f, 1f) * (count - 1)).let { Math.round(it) }
    Canvas(
        modifier
            .pointerInput(Unit) {
                detectTapGestures { change(idx(it.x, size.width.toFloat(), 24.dp.toPx())) }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { dragging = true; change(idx(it.x, size.width.toFloat(), 24.dp.toPx())) },
                    onDragEnd = { dragging = false },
                    onDragCancel = { dragging = false },
                    onHorizontalDrag = { ev, _ -> change(idx(ev.position.x, size.width.toFloat(), 24.dp.toPx())) },
                )
            },
    ) {
        val pad = 24.dp.toPx()
        val x0 = pad
        val x1 = size.width - pad
        val cy = size.height / 2
        val h = 16.dp.toPx()
        drawRoundRect(track, Offset(x0 - 8.dp.toPx(), cy - h / 2), Size(x1 - x0 + 16.dp.toPx(), h), CornerRadius(h / 2))
        val tx = x0 + (x1 - x0) * (pos / (count - 1))
        // заполненная часть
        drawRoundRect(cs.primary, Offset(x0 - 8.dp.toPx(), cy - h / 2), Size(tx - x0 + 8.dp.toPx() - 6.dp.toPx(), h), CornerRadius(h / 2))
        // деления
        for (i in 0 until count) {
            val px = x0 + (x1 - x0) * i / (count - 1)
            if (kotlin.math.abs(px - tx) > 8.dp.toPx()) {
                drawCircle(if (px < tx) cs.onPrimary.copy(alpha = 0.7f) else cs.onSurfaceVariant.copy(alpha = 0.6f), if (i % 5 == 0) 2.dp.toPx() else 1.5.dp.toPx(), Offset(px, cy))
            }
        }
        // ползунок
        val tw = thumbW.toPx()
        drawRoundRect(cs.primary, Offset(tx - tw / 2, cy - 19.dp.toPx()), Size(tw, 38.dp.toPx()), CornerRadius(tw / 2))
    }
}
