package dev.myfiles

import android.content.ComponentName
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Связь проводника с играющей очередью: если файл переименован или перемещён,
 * очередь получает новый путь — иначе плеер продолжит ссылаться на несуществующий файл.
 */
object PlayerBridge {
    @Volatile var controller: MediaController? = null

    fun pathChanged(old: java.io.File, new: java.io.File) {
        val oldPath = old.absolutePath
        val newPath = new.absolutePath
        Albums.remap(oldPath, newPath)
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            val c = controller ?: return@post
            for (i in 0 until c.mediaItemCount) {
                val id = c.getMediaItemAt(i).mediaId
                if (id != oldPath && !id.startsWith("$oldPath/")) continue
                val item = Viewers.mediaItem(java.io.File(newPath + id.removePrefix(oldPath)))
                if (i == c.currentMediaItemIndex) {
                    val pos = c.currentPosition
                    val play = c.playWhenReady
                    c.replaceMediaItem(i, item)
                    c.seekTo(i, pos)
                    c.prepare()
                    c.playWhenReady = play
                } else {
                    c.replaceMediaItem(i, item)
                }
            }
        }
    }
}

/** Вид мини-плеера: полоса, блок над нижней пилюлей телефона или карточка в боковом меню планшета. */
enum class MiniStyle { BAR, ATTACHED, CARD }

/**
 * Подключается к фоновой сессии воспроизведения и, пока в очереди что-то есть,
 * показывает мини-плеер над нижним краем экрана. Смахнуть вниз — остановить и убрать.
 */
@Composable
fun MiniPlayerHost(modifier: Modifier = Modifier, style: MiniStyle = MiniStyle.BAR, onShown: (Boolean) -> Unit = {}) {
    val baseBg = MaterialTheme.colorScheme.surfaceContainerHigh
    val ctx = LocalContext.current
    var controller by remember { mutableStateOf<MediaController?>(null) }
    DisposableEffect(Unit) {
        val token = SessionToken(ctx, ComponentName(ctx, PlaybackService::class.java))
        val f = MediaController.Builder(ctx, token).buildAsync()
        f.addListener({
            controller = runCatching { f.get() }.getOrNull()
            PlayerBridge.controller = controller
        }, ContextCompat.getMainExecutor(ctx))
        onDispose {
            PlayerBridge.controller = null
            controller = null
            MediaController.releaseFuture(f)
        }
    }
    val c = controller ?: return

    var hasItems by remember(c) { mutableStateOf(c.mediaItemCount > 0) }
    var playing by remember(c) { mutableStateOf(c.isPlaying) }
    var item by remember(c) { mutableStateOf<MediaItem?>(c.currentMediaItem) }
    var duration by remember(c) { mutableLongStateOf(c.duration.coerceAtLeast(0L)) }
    var position by remember(c) { mutableLongStateOf(c.currentPosition) }

    DisposableEffect(c) {
        val l = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                hasItems = player.mediaItemCount > 0
                playing = player.isPlaying
                item = player.currentMediaItem
                duration = player.duration.coerceAtLeast(0L)
                position = player.currentPosition
            }
        }
        c.addListener(l)
        onDispose { c.removeListener(l) }
    }
    LaunchedEffect(c, playing) {
        while (playing) {
            position = c.currentPosition
            duration = c.duration.coerceAtLeast(0L)
            delay(250)
        }
    }

    androidx.compose.runtime.SideEffect { onShown(hasItems) }
    val path = item?.mediaId.orEmpty()
    val info by produceState<TrackInfo?>(if (path.isEmpty()) null else Tracks.peek(path, 160), path, Tracks.rev) {
        value = if (path.isEmpty()) null else Tracks.load(path, 160)
    }
    val title = info?.title?.takeIf { it.isNotBlank() } ?: item?.mediaMetadata?.title?.toString().orEmpty()
    val artist = info?.artist.orEmpty()
    val progress = if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
    val useCover = remember { ViewerPrefs.coverColors(ctx) }

    AnimatedVisibility(
        visible = hasItems,
        modifier = modifier,
        enter = expandVertically(spring(0.8f, 400f)),
        exit = shrinkVertically(tween(180)),
    ) {
        CoverTheme(if (useCover) info?.cover else null) {
            val onToggle = { if (playing) c.pause() else { if (c.playbackState == Player.STATE_IDLE) c.prepare(); c.play() } }
            if (style == MiniStyle.CARD) {
                MiniCard(
                    title = title, artist = artist, cover = info?.cover, playing = playing, progress = progress, bg = baseBg,
                    onOpen = { ctx.startActivity(Intent(ctx, MusicPlayerActivity::class.java)) },
                    onToggle = onToggle,
                    onPrev = { c.seekToPreviousMediaItem() },
                    onNext = { c.seekToNextMediaItem() },
                    onDismiss = { c.stop(); c.clearMediaItems() },
                    smooth = {
                        val d = c.duration
                        if (d > 0) (c.currentPosition.toFloat() / d).coerceIn(0f, 1f) else 0f
                    },
                    onSeek = { f -> if (duration > 0) c.seekTo((f * duration).toLong()) },
                )
            } else {
                MiniBar(
                    title = title, artist = artist, cover = info?.cover, playing = playing, progress = progress,
                    attached = style == MiniStyle.ATTACHED, bg = baseBg,
                    onOpen = { ctx.startActivity(Intent(ctx, MusicPlayerActivity::class.java)) },
                    onToggle = onToggle,
                    onPrev = { c.seekToPreviousMediaItem() },
                    onNext = { c.seekToNextMediaItem() },
                    onDismiss = { c.stop(); c.clearMediaItems() },
                )
            }
        }
    }
}

@Composable
private fun MiniBar(
    title: String,
    artist: String,
    cover: androidx.compose.ui.graphics.ImageBitmap?,
    playing: Boolean,
    progress: Float,
    attached: Boolean,
    bg: Color,
    onOpen: () -> Unit,
    onToggle: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onDismiss: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    var drag by remember { mutableFloatStateOf(0f) }
    Box(
        Modifier
            .fillMaxWidth()
            .then(if (attached) Modifier else Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { drag = 0f },
                    onDragEnd = { if (drag > 48.dp.toPx()) onDismiss(); drag = 0f },
                    onDragCancel = { drag = 0f },
                    onVerticalDrag = { _, dy -> drag += dy },
                )
            },
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(if (attached) 64.dp else 72.dp)
                .clip(if (attached) RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomStart = 6.dp, bottomEnd = 6.dp) else RoundedCornerShape(28.dp))
                .background(bg)
                .clickable(onClick = onOpen)
                .padding(start = 12.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CoverArt(cover, Modifier.size(48.dp), 14)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 16.sp, color = cs.onSurface)
                if (artist.isNotBlank()) {
                    Text(artist, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp, color = cs.onSurfaceVariant)
                }
            }
            Box(Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onPrev), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.SkipPrevious, "Предыдущий", Modifier.size(26.dp), tint = cs.onSurface)
            }
            RingPlay(playing, progress, onToggle)
            Box(Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onNext), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.SkipNext, "Следующий", Modifier.size(26.dp), tint = cs.onSurface)
            }
        }
    }
}

/** Кнопка play/pause 48dp с кольцом прогресса; пока играет — кольцо волнистое и «бежит». */
@Composable
private fun RingPlay(playing: Boolean, progress: Float, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val amp by animateFloatAsState(if (playing) 1f else 0f, tween(300), label = "ringAmp")
    val t = rememberInfiniteTransition(label = "ring")
    val run by t.animateFloat(
        0f, (2 * PI).toFloat(),
        infiniteRepeatable(tween(1047, easing = LinearEasing), RepeatMode.Restart), label = "ringPhase",
    )
    val bg by androidx.compose.animation.animateColorAsState(
        if (playing) cs.primary else cs.primaryContainer, label = "ringBg",
    )
    // на паузе кольцо перестаёт бежать, выпрямляется и темнеет до цвета кнопки паузы
    val ringColor by androidx.compose.animation.animateColorAsState(
        if (playing) cs.primary else cs.primaryContainer, tween(350), label = "ringColor",
    )
    Box(Modifier.size(52.dp).clickable(onClick = onClick, indication = null, interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(52.dp)) {
            val sw = 3.dp.toPx()
            val r = size.minDimension / 2 - sw - 1.dp.toPx()
            val c = Offset(size.width / 2, size.height / 2)
            drawCircle(cs.onSurface.copy(alpha = 0.12f), r, c, style = Stroke(sw))
            if (progress > 0.002f) {
                val sweep = 2 * PI * progress
                if (amp < 0.01f) {
                    drawArc(
                        ringColor, -90f, (360f * progress), false,
                        topLeft = Offset(c.x - r, c.y - r), size = androidx.compose.ui.geometry.Size(2 * r, 2 * r),
                        style = Stroke(sw, cap = StrokeCap.Round),
                    )
                    return@Canvas
                }
                val a = 1.5.dp.toPx() * amp * (progress / 0.04f).coerceIn(0f, 1f)
                val waves = 9
                val path = Path()
                val steps = (120 * progress).toInt().coerceAtLeast(2)
                for (i in 0..steps) {
                    val th = -PI / 2 + sweep * i / steps
                    val rr = r + a * sin(waves * (th + PI / 2) + (if (playing) run else 0f))
                    val x = c.x + (rr * cos(th)).toFloat()
                    val y = c.y + (rr * sin(th)).toFloat()
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path, ringColor, style = Stroke(sw, cap = StrokeCap.Round))
            }
        }
        Box(Modifier.size(34.dp).clip(CircleShape).background(bg), contentAlignment = Alignment.Center) {
            Icon(
                if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                if (playing) "Пауза" else "Играть", Modifier.size(20.dp),
                tint = if (playing) cs.onPrimary else cs.onPrimaryContainer,
            )
        }
    }
}

/** Карточка мини-плеера внизу бокового меню (как в Spotify): обложка, названия, полоса и кнопки. */
@Composable
private fun MiniCard(
    title: String,
    artist: String,
    cover: androidx.compose.ui.graphics.ImageBitmap?,
    playing: Boolean,
    progress: Float,
    bg: Color,
    onOpen: () -> Unit,
    onToggle: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onDismiss: () -> Unit,
    smooth: () -> Float,
    onSeek: (Float) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    var drag by remember { mutableFloatStateOf(0f) }
    var seeking by remember { mutableStateOf<Float?>(null) }
    Column(
        Modifier.fillMaxWidth()
            // смахнуть карточку вниз — остановить и убрать, как на телефоне
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { drag = 0f },
                    onDragEnd = { if (drag > 48.dp.toPx()) onDismiss(); drag = 0f },
                    onDragCancel = { drag = 0f },
                    onVerticalDrag = { _, dy -> drag = (drag + dy).coerceAtLeast(0f) },
                )
            }
            .graphicsLayer {
                translationY = drag
                alpha = 1f - (drag / 160.dp.toPx()).coerceIn(0f, 0.6f)
            }
            .clip(RoundedCornerShape(24.dp)).background(bg)
            .clickable(onClick = onOpen).padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CoverArt(cover, Modifier.size(52.dp), 14)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 15.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, color = cs.onSurface)
                if (artist.isNotBlank()) Text(artist, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp, color = cs.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(4.dp))
        // полосу можно нажать или удерживать и вести пальцем — перемотка
        SeekBar(
            value = seeking ?: progress,
            onValueChange = { seeking = it },
            onValueChangeFinished = {
                seeking?.let(onSeek)
                seeking = null
            },
            wavy = false,
            showDot = false,
            playing = playing,
            smooth = smooth,
        )
        Spacer(Modifier.height(2.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onPrev), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.SkipPrevious, "Предыдущий", Modifier.size(24.dp), tint = cs.onSurface)
            }
            Box(Modifier.size(48.dp).clip(CircleShape).background(cs.primary).clickable(onClick = onToggle), contentAlignment = Alignment.Center) {
                Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (playing) "Пауза" else "Играть", Modifier.size(26.dp), tint = cs.onPrimary)
            }
            Box(Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onNext), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.SkipNext, "Следующий", Modifier.size(24.dp), tint = cs.onSurface)
            }
        }
    }
}
