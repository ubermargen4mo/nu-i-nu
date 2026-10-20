package dev.myfiles

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

/**
 * Полоса перемотки: пройденная часть — волна (если [wavy]), дальше ровная линия,
 * ползунок — вертикальная палочка. Волна «бежит», пока идёт воспроизведение ([playing]).
 */
@Composable
fun SeekBar(
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    modifier: Modifier = Modifier,
    wavy: Boolean = true,
    playing: Boolean = false,
    showDot: Boolean = true,
    /** Если задано, во время воспроизведения положение берётся отсюда на каждом кадре (плавное движение). */
    smooth: (() -> Float)? = null,
    activeColor: Color = MaterialTheme.colorScheme.primary,
    inactiveColor: Color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f),
) {
    val change by rememberUpdatedState(onValueChange)
    val finished by rememberUpdatedState(onValueChangeFinished)

    val amplitude by animateFloatAsState(if (wavy) 1f else 0f, tween(300), label = "amp")
    val transition = rememberInfiniteTransition(label = "wave")
    val running by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(1047, easing = LinearEasing), RepeatMode.Restart),
        label = "phase",
    )
    val phase = if (playing) running else 0f
    var dragging by remember { mutableStateOf(false) }
    val smoothNow by rememberUpdatedState(smooth)
    var frame by remember { mutableLongStateOf(0L) }
    LaunchedEffect(playing, smooth != null) {
        if (playing && smooth != null) while (true) withFrameNanos { frame = it }
    }
    val thumbWidth by animateDpAsState(if (dragging) 3.dp else 5.dp, spring(1f, 600f), label = "thumb")

    Canvas(
        modifier
            .fillMaxWidth()
            .height(40.dp)
            .pointerInput(Unit) {
                detectTapGestures { off ->
                    change((off.x / size.width).coerceIn(0f, 1f))
                    finished()
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { off -> dragging = true; change((off.x / size.width).coerceIn(0f, 1f)) },
                    onDragEnd = { dragging = false; finished() },
                    onDragCancel = { dragging = false; finished() },
                    onHorizontalDrag = { ev, _ -> change((ev.position.x / size.width).coerceIn(0f, 1f)) },
                )
            },
    ) {
        val stroke = 4.dp.toPx()
        val thumbW = thumbWidth.toPx()
        val thumbH = 28.dp.toPx()
        val gap = 6.dp.toPx()
        val cy = size.height / 2
        frame // чтение состояния: перерисовка на каждом кадре без перекомпоновки
        val shownValue = if (!dragging && playing) smoothNow?.invoke() ?: value else value
        val x = (size.width * shownValue.coerceIn(0f, 1f)).coerceIn(0f, size.width)
        val waveEnd = (x - gap).coerceAtLeast(0f)

        // пройденная часть
        if (waveEnd > 0f) {
            val amp = 4.dp.toPx() * amplitude
            val length = 34.dp.toPx()
            val path = Path()
            var px = 0f
            path.moveTo(0f, cy + amp * sin(phase.toDouble()).toFloat())
            while (px < waveEnd) {
                px = (px + 2f).coerceAtMost(waveEnd)
                val y = cy + amp * sin((2 * PI * px / length) + phase).toFloat()
                path.lineTo(px, y)
            }
            drawPath(path, activeColor, style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        // оставшаяся часть
        val restStart = (x + gap).coerceAtMost(size.width)
        if (restStart < size.width) {
            drawLine(inactiveColor, Offset(restStart, cy), Offset(size.width, cy), stroke, StrokeCap.Round)
            if (showDot) drawCircle(activeColor, 2.dp.toPx(), Offset(size.width - 2.dp.toPx(), cy))
        }
        // ползунок
        drawRoundRect(
            activeColor,
            topLeft = Offset(x - thumbW / 2, cy - thumbH / 2),
            size = Size(thumbW, thumbH),
            cornerRadius = CornerRadius(thumbW / 2),
        )
    }
}
