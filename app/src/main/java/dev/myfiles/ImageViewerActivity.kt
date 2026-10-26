package dev.myfiles

import android.app.Activity
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

class ImageViewerActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        edgeToEdgeDark()
        super.onCreate(savedInstanceState)
        val playlist = Viewers.playlist(intent, Kind.IMAGE)
        if (playlist == null) {
            finish()
            return
        }
        setContent {
            FilesTheme(darkTheme = true) {
                ImageViewerScreen(playlist.files, playlist.index) { finish() }
            }
        }
    }

    override fun onDestroy() {
        Viewers.setImmersive(this, false)
        super.onDestroy()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ImageViewerScreen(files: List<File>, start: Int, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(initialPage = start) { files.size }

    var showUi by remember { mutableStateOf(true) }
    var cropToFit by remember { mutableStateOf(ViewerPrefs.cropToFit(context)) }
    var showThumbs by remember { mutableStateOf(ViewerPrefs.showThumbs(context)) }
    var slideshow by remember { mutableStateOf(false) }
    var slideshowSec by remember { mutableStateOf(ViewerPrefs.slideshowSeconds(context)) }
    var menu by remember { mutableStateOf(false) }
    var details by remember { mutableStateOf(false) }
    val rotations = remember { mutableStateMapOf<String, Int>() }

    val current = files[pagerState.currentPage]

    LaunchedEffect(showUi) { Viewers.setImmersive(context as Activity, !showUi) }

    // Слайд-шоу: после паузы листаем к следующему кадру, эффект перезапускается на новой странице
    LaunchedEffect(slideshow, slideshowSec, pagerState.currentPage) {
        if (slideshow) {
            showUi = false
            delay(slideshowSec * 1000L)
            pagerState.animateScrollToPage((pagerState.currentPage + 1) % files.size)
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            key = { files[it].path },
        ) { page ->
            ZoomableImage(
                file = files[page],
                rotation = rotations[files[page].path] ?: 0,
                cropToFit = cropToFit,
                onTap = {
                    if (slideshow) {
                        slideshow = false
                        showUi = true
                    } else {
                        showUi = !showUi
                    }
                },
            )
        }

        AnimatedVisibility(
            visible = showUi,
            modifier = Modifier.align(Alignment.TopCenter),
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            TopAppBar(
                title = {
                    Column {
                        Text(current.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${pagerState.currentPage + 1} / ${files.size}  ·  ${formatSize(current.length())}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Назад") }
                },
                actions = {
                    IconButton(onClick = { FileOps.shareFiles(context, listOf(current)) }) {
                        Icon(Icons.Rounded.Share, contentDescription = "Поделиться")
                    }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, contentDescription = "Ещё") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(
                                text = { Text("Повернуть") },
                                onClick = {
                                    menu = false
                                    rotations[current.path] = (rotations[current.path] ?: 0) + 90
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Заполнить экран") },
                                leadingIcon = { Checkbox(checked = cropToFit, onCheckedChange = null) },
                                onClick = {
                                    cropToFit = !cropToFit
                                    ViewerPrefs.setCropToFit(context, cropToFit)
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Слайд-шоу") },
                                onClick = { menu = false; slideshow = true },
                            )
                            DropdownMenuItem(
                                text = { Text("Интервал слайд-шоу: $slideshowSec с") },
                                onClick = {
                                    val opts = ViewerPrefs.slideshowOptions
                                    slideshowSec = opts[(opts.indexOf(slideshowSec) + 1) % opts.size]
                                    ViewerPrefs.setSlideshowSeconds(context, slideshowSec)
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Миниатюры") },
                                leadingIcon = { Checkbox(checked = showThumbs, onCheckedChange = null) },
                                onClick = {
                                    showThumbs = !showThumbs
                                    ViewerPrefs.setShowThumbs(context, showThumbs)
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Установить как обои") },
                                onClick = { menu = false; FileOps.setAsWallpaper(context, current) },
                            )
                            DropdownMenuItem(
                                text = { Text("Свойства") },
                                onClick = { menu = false; details = true },
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Black.copy(alpha = 0.55f),
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White,
                    actionIconContentColor = Color.White,
                ),
            )
        }

        AnimatedVisibility(
            visible = showUi && showThumbs && files.size > 1,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            val listState = rememberLazyListState()
            LaunchedEffect(pagerState.currentPage) {
                listState.animateScrollToItem((pagerState.currentPage - 2).coerceAtLeast(0))
            }
            LazyRow(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.55f))
                    .navigationBarsPadding()
                    .padding(vertical = 8.dp),
                contentPadding = PaddingValues(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                itemsIndexed(files, key = { _, f -> f.path }) { i, f ->
                    val shape = RoundedCornerShape(8.dp)
                    val selected = i == pagerState.currentPage
                    AsyncImage(
                        model = f,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(shape)
                            .then(
                                if (selected) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, shape)
                                else Modifier
                            )
                            .clickable { scope.launch { pagerState.animateScrollToPage(i) } },
                    )
                }
            }
        }
    }

    if (details) PropertiesDialog(current) { details = false }
}

/**
 * Картинка с масштабированием щипком, двойным тапом и поворотом.
 * Пока масштаб = 1, одиночный жест не потребляется, и страницу можно листать.
 */
@Composable
private fun ZoomableImage(file: File, rotation: Int, cropToFit: Boolean, onTap: () -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    var failed by remember(file) { mutableStateOf(false) }

    val animatedRotation by animateFloatAsState(rotation.toFloat(), label = "rotation")
    val quarterTurn = (rotation / 90) % 2 != 0
    // При повороте на 90°/270° картинка меняет габариты — подгоняем, чтобы не обрезалась
    val fit = if (quarterTurn && size.width > 0 && size.height > 0) {
        minOf(size.width.toFloat() / size.height, size.height.toFloat() / size.width)
    } else {
        1f
    }

    Box(
        Modifier
            .fillMaxSize()
            .onSizeChanged { size = it }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = {
                        if (scale > 1f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = 2.5f
                        }
                    },
                )
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val zoom = event.calculateZoom()
                        val pan = event.calculatePan()
                        val moving = zoom != 1f || pan != Offset.Zero
                        if (moving && (scale > 1f || event.changes.size > 1)) {
                            val newScale = (scale * zoom).coerceIn(1f, 6f)
                            val maxX = size.width * (newScale - 1f) / 2f
                            val maxY = size.height * (newScale - 1f) / 2f
                            offset = if (newScale == 1f) {
                                Offset.Zero
                            } else {
                                Offset(
                                    (offset.x + pan.x).coerceIn(-maxX, maxX),
                                    (offset.y + pan.y).coerceIn(-maxY, maxY),
                                )
                            }
                            scale = newScale
                            event.changes.forEach { it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (failed) {
            Text("Не удалось загрузить изображение", color = Color.White.copy(alpha = 0.7f))
        } else {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current).data(file).size(4096).build(),
                contentDescription = null,
                contentScale = if (cropToFit) ContentScale.Crop else ContentScale.Fit,
                onError = { failed = true },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        rotationZ = animatedRotation
                        scaleX = scale * fit
                        scaleY = scale * fit
                        translationX = offset.x
                        translationY = offset.y
                    },
            )
        }
    }
}
