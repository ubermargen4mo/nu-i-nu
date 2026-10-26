package dev.myfiles

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.decode.VideoFrameDecoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Общий загрузчик миниатюр, умеющий доставать кадр из видео. */
internal object Loaders {
    @Volatile private var video: ImageLoader? = null

    fun video(ctx: Context): ImageLoader = video ?: synchronized(this) {
        video ?: ImageLoader.Builder(ctx.applicationContext)
            .components { add(VideoFrameDecoder.Factory()) }
            .crossfade(true)
            .build()
            .also { video = it }
    }
}

private fun LibKind.icon(): ImageVector = when (this) {
    LibKind.PHOTO -> Icons.Rounded.Image
    LibKind.AUDIO -> Icons.Rounded.MusicNote
    LibKind.VIDEO -> Icons.Rounded.Movie
    LibKind.DOCS -> Icons.Rounded.Description
}

internal fun LibKind.color() = when (this) {
    LibKind.PHOTO -> androidx.compose.ui.graphics.Color(0xFFA78BFA)
    LibKind.AUDIO -> androidx.compose.ui.graphics.Color(0xFF2DD4BF)
    LibKind.VIDEO -> androidx.compose.ui.graphics.Color(0xFFF472B6)
    LibKind.DOCS -> androidx.compose.ui.graphics.Color(0xFF60A5FA)
}

/** Раздел библиотеки: сетка папок, в которых есть файлы этого типа. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(vm: ExplorerViewModel, kind: LibKind) {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    var folders by remember(kind) { mutableStateOf<List<Library.Folder>?>(null) }

    LifecycleResumeEffect(kind) {
        tick++
        onPauseOrDispose { }
    }
    LaunchedEffect(kind, tick) {
        folders = withContext(Dispatchers.IO) { Library.folders(ctx, kind) }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(kind.label) },
                navigationIcon = {
                    IconButton(onClick = { vm.back() }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Назад")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            val list = folders
            when {
                list == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                list.isEmpty() -> Column(
                    Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        Icons.Rounded.FolderOpen, null, Modifier.size(64.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    )
                    Spacer(Modifier.height(12.dp))
                    Text("Здесь пока пусто", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                else -> LazyVerticalGrid(
                    columns = GridCells.Adaptive(112.dp),
                    contentPadding = PaddingValues(12.dp, 4.dp, 12.dp, 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(list, key = { it.dir.path }) { f ->
                        FolderCard(kind, f) { vm.openLibraryFolder(kind, f.dir) }
                    }
                }
            }
        }
    }
}

@Composable
private fun FolderCard(kind: LibKind, folder: Library.Folder, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val color = cs.onSecondaryContainer
    val ctx = LocalContext.current
    Column(
        Modifier.clip(RoundedCornerShape(24.dp)).clickable(onClick = onClick),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(24.dp))
                .background(cs.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            when (kind) {
                LibKind.PHOTO -> AsyncImage(
                    model = folder.cover,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                LibKind.VIDEO -> AsyncImage(
                    model = folder.cover,
                    imageLoader = Loaders.video(ctx),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                else -> Icon(kind.icon(), null, Modifier.size(40.dp), tint = color)
            }
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(cs.surface.copy(alpha = 0.85f))
                    .padding(4.dp),
            ) {
                Icon(kind.icon(), null, Modifier.size(14.dp), tint = color)
            }
        }
        Text(
            "${folder.dir.name.ifEmpty { "/" }} (${folder.count})",
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
        )
    }
}
