package dev.myfiles

import android.Manifest
import android.content.ComponentName
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.delay
import java.io.File

class MusicPlayerActivity : ComponentActivity() {
    private var controller by mutableStateOf<MediaController?>(null)
    private var future: ListenableFuture<MediaController>? = null

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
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
            FilesTheme(darkTheme = true) {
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

private val MUSIC_SPEEDS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)

@Composable
private fun MusicScreen(c: MediaController?, onBack: () -> Unit) {
    if (c == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    val cs = MaterialTheme.colorScheme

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
            delay(500)
        }
    }

    val cover = remember(meta.artworkData?.size, index) {
        meta.artworkData?.let { bytes ->
            runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }.getOrNull()
        }
    }

    Box(Modifier.fillMaxSize()) {
        // Фон: размытая обложка
        if (cover != null) {
            Image(
                cover, null,
                Modifier.fillMaxSize().blur(48.dp),
                contentScale = ContentScale.Crop,
            )
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)))
        }

        Column(Modifier.fillMaxSize().systemBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад") }
                Text("Музыка", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, contentDescription = "Ещё") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text("Скорость воспроизведения: ${speed}x") },
                            onClick = { menu = false; showSpeed = true },
                        )
                        DropdownMenuItem(
                            text = { Text("Свойства") },
                            onClick = { menu = false; showDetails = true },
                        )
                    }
                }
            }

            if (c.mediaItemCount == 0) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Ничего не играет", color = cs.onSurfaceVariant)
                }
                return@Column
            }

            Box(
                Modifier
                    .padding(horizontal = 48.dp, vertical = 8.dp)
                    .fillMaxWidth()
                    .height(220.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .size(220.dp)
                        .clip(RoundedCornerShape(28.dp))
                        .background(cs.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    if (cover != null) {
                        Image(cover, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    } else {
                        Icon(Icons.Default.MusicNote, null, Modifier.size(96.dp), tint = cs.onPrimaryContainer)
                    }
                }
            }

            Text(
                meta.title?.toString().orEmpty(),
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
            )
            Text(
                meta.artist?.toString().orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
            )
            val extra = listOfNotNull(
                meta.albumTitle?.toString()?.takeIf { it.isNotBlank() },
                meta.genre?.toString()?.takeIf { it.isNotBlank() },
                (meta.recordingYear ?: meta.releaseYear)?.toString(),
            ).joinToString(" · ")
            if (extra.isNotEmpty()) {
                Text(
                    extra,
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 2.dp),
                )
            }

            val total = duration.coerceAtLeast(1L).toFloat()
            Slider(
                value = dragging ?: (position / total).coerceIn(0f, 1f),
                onValueChange = { dragging = it },
                onValueChangeFinished = {
                    dragging?.let { c.seekTo((it * total).toLong()) }
                    dragging = null
                },
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
                val shown = dragging?.let { (it * total).toLong() } ?: position
                Text(formatTime(shown), style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
                Spacer(Modifier.weight(1f))
                Text(formatTime(duration), style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
            }

            Row(
                Modifier.fillMaxWidth().padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { c.shuffleModeEnabled = !shuffle }) {
                    Icon(Icons.Default.Shuffle, "Перемешать", tint = if (shuffle) cs.primary else cs.onSurfaceVariant)
                }
                IconButton(onClick = { c.seekToPreviousMediaItem() }) {
                    Icon(Icons.Default.SkipPrevious, "Предыдущий", Modifier.size(32.dp))
                }
                FilledIconButton(
                    onClick = { if (isPlaying) c.pause() else c.play() },
                    modifier = Modifier.size(68.dp),
                ) {
                    Icon(
                        if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) "Пауза" else "Играть",
                        modifier = Modifier.size(36.dp),
                    )
                }
                IconButton(onClick = { c.seekToNextMediaItem() }) {
                    Icon(Icons.Default.SkipNext, "Следующий", Modifier.size(32.dp))
                }
                IconButton(
                    onClick = {
                        c.repeatMode = when (repeat) {
                            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                            else -> Player.REPEAT_MODE_OFF
                        }
                    },
                ) {
                    Icon(
                        if (repeat == Player.REPEAT_MODE_ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                        contentDescription = "Повтор",
                        tint = if (repeat == Player.REPEAT_MODE_OFF) cs.onSurfaceVariant else cs.primary,
                    )
                }
            }

            Text(
                "Очередь · ${c.mediaItemCount}",
                style = MaterialTheme.typography.labelLarge,
                color = cs.primary,
                modifier = Modifier.padding(start = 24.dp, top = 8.dp, bottom = 4.dp),
            )
            LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                items(c.mediaItemCount) { i ->
                    val title = c.getMediaItemAt(i).mediaMetadata.title?.toString().orEmpty()
                    val current = i == index
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (current) cs.primaryContainer else Color.Transparent)
                            .clickable { c.seekTo(i, 0L); c.play() }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Default.MusicNote, null,
                            Modifier.size(20.dp),
                            tint = if (current) cs.onPrimaryContainer else cs.onSurfaceVariant,
                        )
                        Spacer(Modifier.size(12.dp))
                        Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }

    if (showSpeed) {
        AlertDialog(
            onDismissRequest = { showSpeed = false },
            title = { Text("Скорость воспроизведения") },
            text = {
                Column {
                    MUSIC_SPEEDS.forEach { s ->
                        RadioRow(label = "${s}x", selected = speed == s) {
                            c.setPlaybackSpeed(s)
                            showSpeed = false
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showSpeed = false }) { Text("Закрыть") } },
        )
    }
    if (showDetails && currentId.isNotEmpty()) {
        PropertiesDialog(File(currentId)) { showDetails = false }
    }
}
