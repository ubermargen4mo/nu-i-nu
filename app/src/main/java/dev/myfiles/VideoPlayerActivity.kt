package dev.myfiles

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.media3.common.PlaybackParameters
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(UnstableApi::class)
class VideoPlayerActivity : ComponentActivity() {
    private var player: ExoPlayer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        edgeToEdgeDark()
        super.onCreate(savedInstanceState)
        val playlist = Viewers.playlist(intent, Kind.VIDEO)
        if (playlist == null) {
            finish()
            return
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        Viewers.setImmersive(this, true)

        val exo = ExoPlayer.Builder(this).build()
        player = exo
        exo.setMediaItems(playlist.files.map(::videoItem), playlist.index, 0L)
        exo.prepare()
        exo.playWhenReady = true

        setContent {
            FilesTheme(darkTheme = true) {
                VideoScreen(exo) { finish() }
            }
        }
    }

    override fun onStop() {
        player?.pause()
        super.onStop()
    }

    override fun onDestroy() {
        player?.release()
        player = null
        super.onDestroy()
    }
}

/** Видео + субтитры из соседних файлов с тем же именем (.srt, .vtt, .ass, .ssa). */
private fun videoItem(f: File): MediaItem {
    val subs = listOf("srt", "vtt", "ass", "ssa").mapNotNull { ext ->
        File(f.parentFile, f.nameWithoutExtension + "." + ext).takeIf { it.isFile }
    }
    val b = MediaItem.Builder()
        .setUri(Uri.fromFile(f))
        .setMediaId(f.absolutePath)
        .setMediaMetadata(MediaMetadata.Builder().setTitle(f.nameWithoutExtension).build())
    if (subs.isNotEmpty()) {
        b.setSubtitleConfigurations(
            subs.map { s ->
                MediaItem.SubtitleConfiguration.Builder(Uri.fromFile(s))
                    .setMimeType(
                        when (s.extension.lowercase()) {
                            "srt" -> MimeTypes.APPLICATION_SUBRIP
                            "vtt" -> MimeTypes.TEXT_VTT
                            else -> MimeTypes.TEXT_SSA
                        }
                    )
                    .setLabel(s.name)
                    .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                    .build()
            }
        )
    }
    return b.build()
}

private fun currentBrightness(a: Activity): Float {
    val b = a.window.attributes.screenBrightness
    if (b >= 0f) return b
    return try {
        Settings.System.getInt(a.contentResolver, Settings.System.SCREEN_BRIGHTNESS) / 255f
    } catch (e: Exception) {
        0.5f
    }
}

private fun setBrightness(a: Activity, v: Float) {
    val lp = a.window.attributes
    lp.screenBrightness = v
    a.window.attributes = lp
}

private sealed interface VDlg {
    data object Speed : VDlg
    data object Audio : VDlg
    data object Subs : VDlg
    data object SubSize : VDlg
    data object Seek : VDlg
    data object Details : VDlg
}

private val SPEEDS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)

@OptIn(UnstableApi::class)
@Composable
private fun VideoScreen(exo: ExoPlayer, onBack: () -> Unit) {
    val context = LocalContext.current
    val activity = context as Activity
    val audio = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }

    var isPlaying by remember { mutableStateOf(exo.isPlaying) }
    var ended by remember { mutableStateOf(exo.playbackState == Player.STATE_ENDED) }
    var position by remember { mutableLongStateOf(exo.currentPosition) }
    var duration by remember { mutableLongStateOf(exo.duration.coerceAtLeast(0L)) }
    var title by remember { mutableStateOf(exo.mediaMetadata.title?.toString().orEmpty()) }
    var speed by remember { mutableFloatStateOf(exo.playbackParameters.speed) }
    var currentId by remember { mutableStateOf(exo.currentMediaItem?.mediaId.orEmpty()) }
    var error by remember { mutableStateOf<PlaybackException?>(null) }

    var controls by remember { mutableStateOf(true) }
    var locked by remember { mutableStateOf(false) }
    var interaction by remember { mutableIntStateOf(0) }
    var hud by remember { mutableStateOf<String?>(null) }
    var dialog by remember { mutableStateOf<VDlg?>(null) }
    var menu by remember { mutableStateOf(false) }
    var fill by remember { mutableStateOf(false) }
    var orientation by remember { mutableIntStateOf(0) }
    var dragPos by remember { mutableStateOf<Float?>(null) }
    var seekMs by remember { mutableLongStateOf(ViewerPrefs.seekSeconds(context) * 1000L) }
    var subSize by remember { mutableIntStateOf(ViewerPrefs.subtitleSize(context)) }

    DisposableEffect(exo) {
        val listener = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                isPlaying = player.isPlaying
                ended = player.playbackState == Player.STATE_ENDED
                duration = player.duration.coerceAtLeast(0L)
                title = player.mediaMetadata.title?.toString().orEmpty()
                speed = player.playbackParameters.speed
                currentId = player.currentMediaItem?.mediaId.orEmpty()
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                error = null
            }

            override fun onPlayerError(e: PlaybackException) {
                error = e
            }
        }
        exo.addListener(listener)
        onDispose { exo.removeListener(listener) }
    }

    LaunchedEffect(exo, controls) {
        while (controls) {
            position = exo.currentPosition
            kotlinx.coroutines.delay(250)
        }
    }
    LaunchedEffect(hud) {
        if (hud != null) {
            kotlinx.coroutines.delay(900)
            hud = null
        }
    }
    LaunchedEffect(controls, isPlaying, interaction) {
        if (controls && isPlaying) {
            kotlinx.coroutines.delay(3500)
            controls = false
        }
    }

    fun seekBy(delta: Long) {
        val max = exo.duration.coerceAtLeast(0L)
        exo.seekTo((exo.currentPosition + delta).coerceIn(0L, max))
        hud = (if (delta > 0) "+" else "−") + formatTime(abs(delta))
    }

    fun togglePlay() {
        when {
            ended -> {
                exo.seekTo(0L)
                exo.play()
            }
            isPlaying -> exo.pause()
            else -> exo.play()
        }
        interaction++
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exo
                    useController = false
                }
            },
            update = { pv ->
                pv.resizeMode = if (fill) AspectRatioFrameLayout.RESIZE_MODE_ZOOM else AspectRatioFrameLayout.RESIZE_MODE_FIT
                pv.subtitleView?.setFractionalTextSize(ViewerPrefs.subtitleSizeFractions[subSize])
            },
        )

        // Слой жестов: тап, двойной тап, свайпы
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(locked, seekMs) {
                    detectTapGestures(
                        onTap = {
                            controls = !controls
                            interaction++
                        },
                        onDoubleTap = { off ->
                            if (!locked) {
                                if (off.x < size.width / 2f) seekBy(-seekMs) else seekBy(seekMs)
                            }
                        },
                    )
                }
                .pointerInput(locked) {
                    if (locked) return@pointerInput
                    var axis = 0 // 0 — не определена, 1 — горизонталь (перемотка), 2 — вертикаль
                    var totalX = 0f
                    var totalY = 0f
                    var leftSide = true
                    var startPos = 0L
                    var pending = 0L
                    var startBrightness = 0.5f
                    var startVolume = 0f
                    detectDragGestures(
                        onDragStart = { off ->
                            axis = 0
                            totalX = 0f
                            totalY = 0f
                            leftSide = off.x < size.width / 2f
                            startPos = exo.currentPosition
                            pending = startPos
                            startBrightness = currentBrightness(activity)
                            startVolume = audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()
                        },
                        onDragEnd = { if (axis == 1) exo.seekTo(pending) },
                        onDragCancel = { },
                        onDrag = { change, drag ->
                            change.consume()
                            totalX += drag.x
                            totalY += drag.y
                            if (axis == 0) axis = if (abs(totalX) > abs(totalY)) 1 else 2
                            if (axis == 1) {
                                val max = exo.duration.coerceAtLeast(0L)
                                val delta = (totalX / size.width * 120_000f).toLong()
                                pending = (startPos + delta).coerceIn(0L, max)
                                hud = formatTime(pending) + "  (" + (if (delta >= 0) "+" else "−") + formatTime(abs(delta)) + ")"
                            } else if (leftSide) {
                                val b = (startBrightness - totalY / size.height * 1.2f).coerceIn(0.02f, 1f)
                                setBrightness(activity, b)
                                hud = "Яркость ${(b * 100).roundToInt()}%"
                            } else {
                                val maxV = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).toFloat()
                                val v = (startVolume - totalY / size.height * maxV * 1.2f).coerceIn(0f, maxV)
                                audio.setStreamVolume(AudioManager.STREAM_MUSIC, v.roundToInt(), 0)
                                hud = "Громкость ${(v / maxV * 100).roundToInt()}%"
                            }
                        },
                    )
                },
        )

        // Подсказка при жестах
        hud?.let {
            Box(
                Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(28.dp))
                    .background(Color.Black.copy(alpha = 0.7f))
                    .padding(horizontal = 24.dp, vertical = 14.dp),
            ) {
                Text(it, color = Color.White, style = MaterialTheme.typography.titleMedium)
            }
        }

        // Верхняя панель (M3E: круглая кнопка «назад», название в капсуле, группа действий)
        AnimatedVisibility(
            visible = controls && !locked,
            modifier = Modifier.align(Alignment.TopStart),
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.7f), Color.Transparent)))
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                GlassButton(Icons.AutoMirrored.Rounded.ArrowBack, "Назад", onBack)
                Box(
                    Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color.White.copy(alpha = 0.14f))
                        .padding(horizontal = 18.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(
                        title,
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(
                    Modifier.clip(RoundedCornerShape(24.dp)).background(Color.White.copy(alpha = 0.14f)).padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlassButton(Icons.Rounded.Subtitles, "Субтитры", { dialog = VDlg.Subs; interaction++ }, flat = true)
                    GlassButton(Icons.Rounded.Audiotrack, "Звуковые дорожки", { dialog = VDlg.Audio; interaction++ }, flat = true)
                    GlassButton(Icons.Rounded.ScreenRotation, "Повернуть экран", {
                        orientation = (orientation + 1) % 3
                        activity.requestedOrientation = when (orientation) {
                            1 -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                            2 -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                            else -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                        }
                        hud = when (orientation) {
                            1 -> "Горизонтально"
                            2 -> "Вертикально"
                            else -> "Автоповорот"
                        }
                        interaction++
                    }, flat = true)
                    GlassButton(Icons.Rounded.Lock, "Заблокировать", { locked = true; interaction++ }, flat = true)
                    Box {
                        GlassButton(Icons.Rounded.MoreVert, "Ещё", { menu = true; interaction++ }, flat = true)
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(
                                text = { Text("Заполнить экран") },
                                leadingIcon = { Checkbox(checked = fill, onCheckedChange = null) },
                                onClick = { fill = !fill },
                            )
                            DropdownMenuItem(
                                text = { Text("Размер субтитров") },
                                onClick = { menu = false; dialog = VDlg.SubSize },
                            )
                            DropdownMenuItem(
                                text = { Text("Перемотка двойным тапом: ${seekMs / 1000} с") },
                                onClick = { menu = false; dialog = VDlg.Seek },
                            )
                            DropdownMenuItem(
                                text = { Text("Открыть в другом плеере") },
                                onClick = {
                                    menu = false
                                    if (currentId.isNotEmpty()) FileOps.openFile(context, File(currentId))
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Свойства") },
                                onClick = { menu = false; dialog = VDlg.Details },
                            )
                        }
                    }
                }
            }
        }

        // Нижняя панель (M3E: волнистая шкала, морфящиеся кнопки, «пилюли» скорости и формата кадра)
        AnimatedVisibility(
            visible = controls && !locked,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            val cs = MaterialTheme.colorScheme
            val glass = Color.White.copy(alpha = 0.16f)
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.8f))))
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 8.dp),
            ) {
                val total = duration.coerceAtLeast(1L).toFloat()
                SeekBar(
                    wavy = true,
                    playing = isPlaying,
                    activeColor = cs.primary,
                    inactiveColor = Color.White.copy(alpha = 0.3f),
                    value = dragPos ?: (position / total).coerceIn(0f, 1f),
                    onValueChange = { dragPos = it; interaction++ },
                    onValueChangeFinished = {
                        dragPos?.let { exo.seekTo((it * total).toLong()) }
                        dragPos = null
                    },
                )
                Row(Modifier.fillMaxWidth()) {
                    val shown = dragPos?.let { (it * total).toLong() } ?: position
                    Text(formatTime(shown), color = Color.White, style = MaterialTheme.typography.labelLarge)
                    Box(Modifier.weight(1f))
                    Text("−" + formatTime((duration - shown).coerceAtLeast(0L)), color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.labelLarge)
                }
                Row(
                    Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MorphButton(56.dp, 56.dp, 28.dp, 16.dp, false, glass, onClick = { exo.seekToPreviousMediaItem(); interaction++ }) {
                        Icon(Icons.Rounded.SkipPrevious, "Предыдущее", tint = Color.White, modifier = Modifier.size(28.dp))
                    }
                    MorphButton(56.dp, 56.dp, 28.dp, 16.dp, false, glass, onClick = { seekBy(-seekMs); interaction++ }) {
                        Icon(Icons.Rounded.Replay10, "Назад", tint = Color.White, modifier = Modifier.size(28.dp))
                    }
                    MorphButton(88.dp, 72.dp, 36.dp, 24.dp, isPlaying, cs.primary, onClick = { togglePlay() }) {
                        Icon(
                            when {
                                ended -> Icons.Rounded.Replay
                                isPlaying -> Icons.Rounded.Pause
                                else -> Icons.Rounded.PlayArrow
                            },
                            contentDescription = "Играть / пауза",
                            tint = cs.onPrimary,
                            modifier = Modifier.size(40.dp),
                        )
                    }
                    MorphButton(56.dp, 56.dp, 28.dp, 16.dp, false, glass, onClick = { seekBy(seekMs); interaction++ }) {
                        Icon(Icons.Rounded.Forward10, "Вперёд", tint = Color.White, modifier = Modifier.size(28.dp))
                    }
                    MorphButton(56.dp, 56.dp, 28.dp, 16.dp, false, glass, onClick = { exo.seekToNextMediaItem(); interaction++ }) {
                        Icon(Icons.Rounded.SkipNext, "Следующее", tint = Color.White, modifier = Modifier.size(28.dp))
                    }
                }
                // Соединённая группа: скорость · формат кадра
                Row(
                    Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val speedLabel = (if (speed % 1f == 0f) speed.toInt().toString() else speed.toString().replace('.', ',')) + "×"
                    GroupPill(
                        speedLabel, Icons.Rounded.Speed, speed != 1f,
                        RoundedCornerShape(26.dp, 8.dp, 8.dp, 26.dp), Modifier.weight(1f),
                    ) { dialog = VDlg.Speed; interaction++ }
                    GroupPill(
                        if (fill) "Заполнить" else "По размеру", Icons.Rounded.AspectRatio, fill,
                        RoundedCornerShape(8.dp, 26.dp, 26.dp, 8.dp), Modifier.weight(1f),
                    ) { fill = !fill; interaction++ }
                }
            }
        }

        // Блокировка: остаётся только замочек
        AnimatedVisibility(
            visible = controls && locked,
            modifier = Modifier.align(Alignment.CenterStart).padding(start = 16.dp),
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            IconButton(
                onClick = { locked = false; interaction++ },
                modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.6f)),
            ) {
                Icon(Icons.Rounded.LockOpen, contentDescription = "Разблокировать", tint = Color.White)
            }
        }

        // Ошибка воспроизведения
        error?.let { e ->
            val codecProblem = e.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
                e.errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED ||
                e.errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED
            Column(
                Modifier
                    .align(Alignment.Center)
                    .padding(32.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color.Black.copy(alpha = 0.85f))
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    if (codecProblem) "Кодек не поддерживается: ${e.errorCodeName}" else "Ошибка воспроизведения: ${e.errorCodeName}",
                    color = Color.White,
                    textAlign = TextAlign.Center,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 12.dp)) {
                    Button(onClick = {
                        if (currentId.isNotEmpty()) FileOps.openFile(context, File(currentId))
                    }) { Text("В другом плеере") }
                    TextButton(onClick = onBack) { Text("Закрыть") }
                }
            }
        }
    }

    when (dialog) {
        null -> Unit
        VDlg.Speed -> SpeedSheet(
            speed = speed,
            pitchWithSpeed = exo.playbackParameters.pitch != 1f,
            onChange = { sp, pitchOn -> exo.playbackParameters = PlaybackParameters(sp, if (pitchOn) sp else 1f) },
            onDismiss = { dialog = null },
        )
        VDlg.Audio -> TracksDialog(exo, C.TRACK_TYPE_AUDIO) { dialog = null }
        VDlg.Subs -> TracksDialog(exo, C.TRACK_TYPE_TEXT) { dialog = null }
        VDlg.SubSize -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text("Размер субтитров") },
            text = {
                Column {
                    ViewerPrefs.subtitleSizeLabels.forEachIndexed { i, label ->
                        RadioRow(label = label, selected = subSize == i) {
                            subSize = i
                            ViewerPrefs.setSubtitleSize(context, i)
                            dialog = null
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { dialog = null }) { Text("Закрыть") } },
        )
        VDlg.Seek -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text("Перемотка двойным тапом") },
            text = {
                Column {
                    ViewerPrefs.seekOptions.forEach { s ->
                        RadioRow(label = "$s с", selected = seekMs == s * 1000L) {
                            seekMs = s * 1000L
                            ViewerPrefs.setSeekSeconds(context, s)
                            dialog = null
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { dialog = null }) { Text("Закрыть") } },
        )
        VDlg.Details -> if (currentId.isNotEmpty()) PropertiesDialog(File(currentId)) { dialog = null } else dialog = null
    }
}

private fun trackLabel(f: androidx.media3.common.Format, n: Int): String {
    f.label?.takeIf { it.isNotBlank() }?.let { return it }
    f.language?.takeIf { it.isNotBlank() && it != "und" }?.let {
        val name = Locale(it).displayLanguage
        if (name.isNotBlank()) return name
    }
    return "Дорожка $n"
}

@OptIn(UnstableApi::class)
@Composable
private fun TracksDialog(exo: ExoPlayer, type: Int, onDismiss: () -> Unit) {
    val groups = exo.currentTracks.groups.filter { it.type == type }
    val isText = type == C.TRACK_TYPE_TEXT
    val textOff = exo.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isText) "Субтитры" else "Звуковые дорожки") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (groups.isEmpty()) {
                    Text(if (isText) "Субтитров нет" else "Нет звуковой дорожки")
                } else {
                    if (isText) {
                        RadioRow(label = "Выключить", selected = textOff) {
                            exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
                                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                                .build()
                            onDismiss()
                        }
                    }
                    var n = 0
                    groups.forEach { g ->
                        for (i in 0 until g.length) {
                            n++
                            RadioRow(
                                label = trackLabel(g.getTrackFormat(i), n),
                                selected = g.isTrackSelected(i) && !(isText && textOff),
                            ) {
                                exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
                                    .setTrackTypeDisabled(type, false)
                                    .setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, i))
                                    .build()
                                onDismiss()
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Закрыть") } },
    )
}


// ======================= M3E-элементы поверх видео =======================

/** Круглая «стеклянная» кнопка поверх видео; [flat] — без собственной подложки (внутри группы). */
@Composable
private fun GlassButton(icon: androidx.compose.ui.graphics.vector.ImageVector, desc: String, onClick: () -> Unit, flat: Boolean = false) {
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(if (flat) Color.Transparent else Color.White.copy(alpha = 0.14f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, desc, tint = Color.White, modifier = Modifier.size(24.dp))
    }
}

/** Кнопка соединённой группы: у крайних — большие внешние углы, между ними — по 8dp; выбранная заливается акцентом. */
@Composable
private fun GroupPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    shape: androidx.compose.ui.graphics.Shape,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val bg by androidx.compose.animation.animateColorAsState(
        if (selected) cs.primary else Color.White.copy(alpha = 0.16f), label = "pill",
    )
    val fg = if (selected) cs.onPrimary else Color.White
    Row(
        modifier
            .height(52.dp)
            .clip(if (selected) RoundedCornerShape(26.dp) else shape)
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
