@file:OptIn(ExperimentalMaterial3Api::class)

package dev.myfiles

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.random.Random

// ======================= Состояние и навигация =======================

private sealed interface Page {
    data object Home : Page
    data object Songs : Page
    data object Favorites : Page
    data class UserAlbumPage(val id: String, val autoAdd: Boolean = false) : Page
    data class TagAlbumPage(val name: String) : Page
}

private enum class SongSort(val label: String) {
    RECENT("Недавние"), TITLE("Название"), ARTIST("Исполнитель")
}

/** Всё, что нужно экранам: песни, альбомы пользователя и избранное. Альбомы хранят только пути к файлам. */
@Stable
private class MusicState(private val app: Context) {
    var songs by mutableStateOf<List<Song>?>(null)
    var albums by mutableStateOf<List<UserAlbum>>(emptyList())
    var favs by mutableStateOf<Set<String>>(emptySet())
    private var index: Map<String, Song> = emptyMap()

    init { Albums.attach(app) }

    suspend fun refresh() {
        albums = withContext(Dispatchers.IO) { Albums.load(app) }
        favs = Favorites.load(app)
        val s = MusicLibrary.scan(app)
        index = s.associateBy { it.path }
        songs = s
    }

    fun songFor(path: String): Song? = index[path] ?: MusicLibrary.fallback(path)

    fun toggleFav(path: String) {
        val n = if (path in favs) favs - path else favs + path
        favs = n
        Favorites.save(app, n)
    }

    private fun commit(list: List<UserAlbum>) {
        albums = list
        Albums.save(app, list)
    }

    private fun now() = System.currentTimeMillis()

    suspend fun createAlbum(name: String, desc: String, tracks: List<String>, coverUri: Uri?): UserAlbum {
        val id = Albums.newId()
        val cover = coverUri?.let { Albums.saveCover(app, id, it, null) }
        val a = UserAlbum(id, name.trim().ifEmpty { "Новый альбом" }, desc.trim(), cover, tracks.distinct(), now())
        commit(albums + a)
        return a
    }

    suspend fun editAlbum(id: String, name: String, desc: String, coverUri: Uri?) {
        val cur = albums.firstOrNull { it.id == id } ?: return
        val cover = if (coverUri != null) Albums.saveCover(app, id, coverUri, cur.cover) ?: cur.cover else cur.cover
        commit(albums.map {
            if (it.id == id) it.copy(name = name.trim().ifEmpty { it.name }, description = desc.trim(), cover = cover, rev = now()) else it
        })
    }

    fun resetCover(id: String) {
        val cur = albums.firstOrNull { it.id == id } ?: return
        Albums.deleteCover(cur.cover)
        commit(albums.map { if (it.id == id) it.copy(cover = null, rev = now()) else it })
    }

    fun addTracks(id: String, paths: List<String>) {
        commit(albums.map { if (it.id == id) it.copy(tracks = (it.tracks + paths).distinct(), rev = now()) else it })
    }

    fun removeTrack(id: String, path: String) {
        commit(albums.map { if (it.id == id) it.copy(tracks = it.tracks - path, rev = now()) else it })
    }

    fun deleteAlbum(id: String) {
        val cur = albums.firstOrNull { it.id == id } ?: return
        Albums.deleteCover(cur.cover)
        commit(albums.filter { it.id != id })
    }
}

@Stable
private class MusicEnv(
    val st: MusicState,
    val vm: ExplorerViewModel,
    val ctx: Context,
    val push: (Page) -> Unit,
    val back: () -> Unit,
    /** Открыть диалог «Новый альбом»; песни из списка попадут в него сразу. */
    val newAlbum: (List<String>) -> Unit,
    val addToAlbum: (Song) -> Unit,
)

/** То, что можно сделать с песней из её меню «⋯». */
private class SongActions(
    val favs: Set<String>,
    val onFav: (Song) -> Unit,
    val onNext: (Song) -> Unit,
    val onAddToAlbum: (Song) -> Unit,
    val onRemove: ((Song) -> Unit)? = null,
)

private class AlbumModel(
    val key: String,
    val title: String,
    val kind: String,
    val description: String,
    val customCover: String?,
    val songs: List<Song>,
    val userId: String?,
)

// ======================= Воспроизведение =======================

private fun toast(ctx: Context, msg: String) = Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()

/** Ставит очередь в фоновый плеер. [shuffle]: true/false — задать режим, null — не трогать. */
private fun playQueue(ctx: Context, paths: List<String>, start: Int, shuffle: Boolean?) {
    if (paths.isEmpty()) return
    val c = PlayerBridge.controller
    if (c == null) { toast(ctx, "Плеер ещё запускается, попробуйте снова"); return }
    if (shuffle != null) c.shuffleModeEnabled = shuffle
    c.setMediaItems(paths.map { Viewers.mediaItem(File(it)) }, start.coerceIn(0, paths.lastIndex), 0L)
    c.prepare()
    c.play()
}

private fun playNext(ctx: Context, path: String) {
    val c = PlayerBridge.controller
    if (c == null) { toast(ctx, "Плеер ещё запускается, попробуйте снова"); return }
    val item = Viewers.mediaItem(File(path))
    if (c.mediaItemCount == 0) {
        c.setMediaItem(item); c.prepare(); c.play()
    } else {
        c.addMediaItem(c.currentMediaItemIndex + 1, item)
        toast(ctx, "Будет играть следующим")
    }
}

/** (путь играющего трека, идёт ли воспроизведение) — обновляется, пока экран открыт. */
@Composable
private fun rememberNowPlaying(): State<Pair<String, Boolean>> =
    produceState(initialValue = "" to false, key1 = Unit) {
        while (true) {
            val c = PlayerBridge.controller
            value = (c?.currentMediaItem?.mediaId.orEmpty()) to (c?.isPlaying == true)
            delay(400)
        }
    }

// ======================= Обложки =======================

@Composable
private fun rememberSongCover(path: String, px: Int): ImageBitmap? {
    val v by produceState<ImageBitmap?>(Tracks.peek(path, px)?.cover, path, px) {
        value = Tracks.load(path, px).cover
    }
    return v
}

@Composable
private fun rememberCover(src: CoverSource?, px: Int): ImageBitmap? {
    val v by produceState<ImageBitmap?>(src?.let { MusicCovers.peek(it, px) }, src?.key, px) {
        value = src?.let { MusicCovers.load(it, px) }
    }
    return v
}

private fun totalText(ms: Long): String {
    val min = ms / 60000
    return if (min >= 60) "${min / 60} ч ${min % 60} мин" else "$min мин"
}

private fun countText(n: Int) = "$n ${plural(n, "трек", "трека", "треков")}"

// ======================= Корневой экран =======================

@Composable
fun MusicScreen(vm: ExplorerViewModel) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val st = remember { MusicState(ctx.applicationContext) }
    val stack = remember { mutableStateListOf<Page>(Page.Home) }
    val nowState = rememberNowPlaying()
    val now = nowState.value

    LifecycleResumeEffect(Unit) {
        scope.launch { st.refresh() }
        onPauseOrDispose { }
    }
    BackHandler(enabled = stack.size > 1) { stack.removeAt(stack.lastIndex) }

    var pickSong by remember { mutableStateOf<Song?>(null) }
    var createWith by remember { mutableStateOf<List<String>?>(null) }

    val env = MusicEnv(
        st = st, vm = vm, ctx = ctx,
        push = { stack.add(it) },
        back = { if (stack.size > 1) stack.removeAt(stack.lastIndex) else vm.back() },
        newAlbum = { createWith = it },
        addToAlbum = { pickSong = it },
    )
    val tagAlbums = remember(st.songs) { MusicLibrary.tagAlbums(st.songs.orEmpty()) }

    Crossfade(targetState = stack.last(), animationSpec = tween(220), label = "musicPage") { p ->
        when (p) {
            Page.Home -> MusicHomePage(env, tagAlbums)
            Page.Songs -> SongsPage(env, "Все песни", st.songs.orEmpty(), now, showSort = true)
            Page.Favorites -> SongsPage(
                env, "Избранное", st.songs.orEmpty().filter { it.path in st.favs }, now, showSort = false,
            )
            is Page.UserAlbumPage -> {
                val a = st.albums.firstOrNull { it.id == p.id }
                if (a == null) Box(Modifier.fillMaxSize()) else {
                    val model = remember(a, st.songs) {
                        AlbumModel(
                            key = "u:${a.id}:${a.rev}", title = a.name, kind = "Мой альбом", description = a.description,
                            customCover = a.cover, songs = a.tracks.mapNotNull { st.songFor(it) }, userId = a.id,
                        )
                    }
                    AlbumPage(env, model, now, p.autoAdd)
                }
            }
            is Page.TagAlbumPage -> {
                val list = tagAlbums.firstOrNull { it.first == p.name }?.second.orEmpty()
                val artists = list.map { it.artist }.filter { it.isNotEmpty() }.distinct()
                val model = remember(p.name, list) {
                    AlbumModel(
                        key = "t:${p.name}:${list.size}", title = p.name,
                        kind = if (artists.size == 1) artists[0] else "Разные исполнители",
                        description = "", customCover = null, songs = list, userId = null,
                    )
                }
                AlbumPage(env, model, now, false)
            }
        }
    }

    pickSong?.let { song ->
        PickAlbumDialog(
            albums = st.albums,
            onPick = { a ->
                st.addTracks(a.id, listOf(song.path))
                toast(ctx, "Добавлено в «${a.name}»")
                pickSong = null
            },
            onNew = { pickSong = null; createWith = listOf(song.path) },
            onDismiss = { pickSong = null },
        )
    }
    createWith?.let { tracks ->
        AlbumEditDialog(
            title = "Новый альбом", initialName = "", initialDesc = "", currentCover = null, confirmText = "Создать",
            onDismiss = { createWith = null },
            onConfirm = { name, desc, uri ->
                createWith = null
                scope.launch {
                    val a = st.createAlbum(name, desc, tracks, uri)
                    stack.add(Page.UserAlbumPage(a.id, autoAdd = tracks.isEmpty()))
                }
            },
        )
    }
}

@Composable
private fun MusicTopBar(title: String, onBack: () -> Unit, actions: @Composable RowScope.() -> Unit = {}) {
    TopAppBar(
        title = { Text(title) },
        navigationIcon = {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Назад") }
        },
        actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
    )
}

// ======================= Главная =======================

@Composable
private fun MusicHomePage(env: MusicEnv, tagAlbums: List<Pair<String, List<Song>>>) {
    val st = env.st
    val cs = MaterialTheme.colorScheme
    val songs = st.songs
    val tile = if (LocalConfiguration.current.screenWidthDp >= 600) 168.dp else 140.dp

    Scaffold(
        containerColor = cs.background,
        topBar = { MusicTopBar("Музыка", env.back) },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            if (songs == null) {
                CircularProgressIndicator(Modifier.align(Alignment.Center))
            } else {
                LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                    item {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            item {
                                ActionChip(Icons.Rounded.Shuffle, "Перемешать", songs.isNotEmpty()) {
                                    playQueue(env.ctx, songs.map { it.path }, Random.nextInt(songs.size), true)
                                }
                            }
                            item { ActionChip(Icons.Rounded.LibraryMusic, "Все песни", true) { env.push(Page.Songs) } }
                            item { ActionChip(Icons.Rounded.Favorite, "Избранное", true) { env.push(Page.Favorites) } }
                            item { ActionChip(Icons.Rounded.FolderOpen, "Папки", true) { env.vm.openLibraryFolders(LibKind.AUDIO) } }
                        }
                    }

                    item { MusicSectionTitle("Мои альбомы") }
                    item {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            item { NewAlbumTile(tile) { env.newAlbum(emptyList()) } }
                            items(st.albums, key = { it.id }) { a ->
                                val src = remember(a) { CoverSource("u:${a.id}:${a.rev}", a.cover, a.tracks) }
                                AlbumTile(a.name, countText(a.tracks.size), src, tile) {
                                    env.push(Page.UserAlbumPage(a.id))
                                }
                            }
                        }
                    }

                    if (songs.isEmpty()) {
                        item {
                            Text(
                                "Музыка на устройстве не найдена",
                                Modifier.fillMaxWidth().padding(32.dp),
                                color = cs.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }
                    } else {
                        item { MusicSectionTitle("Недавно добавлено", "Все песни") { env.push(Page.Songs) } }
                        item {
                            val recent = songs.take(20)
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                itemsIndexed(recent, key = { _, s -> s.path }) { i, s ->
                                    SongTile(s, tile) { playQueue(env.ctx, recent.map { it.path }, i, null) }
                                }
                            }
                        }
                    }

                    if (tagAlbums.isNotEmpty()) {
                        item { MusicSectionTitle("Альбомы из тегов") }
                        item {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                items(tagAlbums, key = { it.first }) { (name, list) ->
                                    val src = remember(name, list.size) {
                                        CoverSource("t:$name:${list.size}", null, list.map { it.path })
                                    }
                                    AlbumTile(name, countText(list.size), src, tile) {
                                        env.push(Page.TagAlbumPage(name))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MusicSectionTitle(text: String, action: String? = null, onAction: () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 20.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        if (action != null) TextButton(onClick = onAction) { Text(action) }
    }
}

@Composable
private fun ActionChip(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier
            .height(48.dp)
            .clip(CircleShape)
            .background(cs.secondaryContainer.copy(alpha = if (enabled) 1f else 0.4f))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(20.dp), tint = cs.onSecondaryContainer)
        Spacer(Modifier.width(8.dp))
        Text(label, color = cs.onSecondaryContainer, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun AlbumTile(title: String, subtitle: String, src: CoverSource, width: Dp, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val cover = rememberCover(src, 360)
    Column(Modifier.width(width).clip(RoundedCornerShape(20.dp)).clickable(onClick = onClick)) {
        CoverArt(cover, Modifier.fillMaxWidth().aspectRatio(1f), 20)
        Text(
            title, Modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp),
            style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Text(
            subtitle, Modifier.padding(start = 4.dp, end = 4.dp, bottom = 4.dp),
            style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1,
        )
    }
}

@Composable
private fun SongTile(song: Song, width: Dp, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val cover = rememberSongCover(song.path, 360)
    Column(Modifier.width(width).clip(RoundedCornerShape(20.dp)).clickable(onClick = onClick)) {
        CoverArt(cover, Modifier.fillMaxWidth().aspectRatio(1f), 20)
        Text(
            song.title, Modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp),
            style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Text(
            song.artist.ifEmpty { "Неизвестный исполнитель" }, Modifier.padding(start = 4.dp, end = 4.dp, bottom = 4.dp),
            style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun NewAlbumTile(width: Dp, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(Modifier.width(width).clip(RoundedCornerShape(20.dp)).clickable(onClick = onClick)) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(20.dp)).background(cs.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Add, null, Modifier.size(44.dp), tint = cs.onSecondaryContainer)
        }
        Text(
            "Новый альбом", Modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp),
            style = MaterialTheme.typography.titleSmall, maxLines = 1,
        )
        Text(
            "Из ваших песен", Modifier.padding(start = 4.dp, end = 4.dp, bottom = 4.dp),
            style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1,
        )
    }
}

// ======================= Список песен =======================

@Composable
private fun SongsPage(env: MusicEnv, title: String, all: List<Song>, now: Pair<String, Boolean>, showSort: Boolean) {
    val cs = MaterialTheme.colorScheme
    var query by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf(SongSort.RECENT) }
    val shown = remember(all, query, sort) {
        val q = query.trim().lowercase()
        val filtered = if (q.isEmpty()) all else all.filter {
            it.title.lowercase().contains(q) || it.artist.lowercase().contains(q) || it.album.lowercase().contains(q)
        }
        when (sort) {
            SongSort.RECENT -> filtered
            SongSort.TITLE -> filtered.sortedBy { it.title.lowercase() }
            SongSort.ARTIST -> filtered.sortedWith(compareBy({ it.artist.isEmpty() }, { it.artist.lowercase() }, { it.title.lowercase() }))
        }
    }
    val paths = remember(shown) { shown.map { it.path } }
    val acts = remember(env.st.favs) { songActions(env, null) }

    Scaffold(
        containerColor = cs.background,
        topBar = {
            MusicTopBar(title, env.back) {
                IconButton(
                    onClick = { playQueue(env.ctx, paths, Random.nextInt(paths.size.coerceAtLeast(1)), true) },
                    enabled = paths.isNotEmpty(),
                ) { Icon(Icons.Rounded.Shuffle, contentDescription = "Перемешать") }
            }
        },
    ) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    placeholder = { Text("Поиск песен") },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) IconButton(onClick = { query = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Очистить")
                        }
                    },
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            if (showSort) {
                item {
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SongSort.entries.forEach { s ->
                            FilterChip(selected = sort == s, onClick = { sort = s }, label = { Text(s.label) })
                        }
                    }
                }
            }
            if (shown.isEmpty()) {
                item {
                    Text(
                        if (all.isEmpty()) "Здесь пока пусто" else "Ничего не найдено",
                        Modifier.fillMaxWidth().padding(40.dp),
                        color = cs.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            itemsIndexed(shown, key = { _, s -> s.path }) { i, s ->
                SongRow(s, null, s.path == now.first, now.second, acts) { playQueue(env.ctx, paths, i, null) }
            }
        }
    }
}

private fun songActions(env: MusicEnv, onRemove: ((Song) -> Unit)?) = SongActions(
    favs = env.st.favs,
    onFav = { env.st.toggleFav(it.path) },
    onNext = { playNext(env.ctx, it.path) },
    onAddToAlbum = { env.addToAlbum(it) },
    onRemove = onRemove,
)

@Composable
private fun SongRow(
    song: Song,
    number: Int?,
    current: Boolean,
    playing: Boolean,
    acts: SongActions,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val cover = rememberSongCover(song.path, 120)
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(start = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (number != null) {
            Text(
                "$number", Modifier.width(30.dp),
                style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant, textAlign = TextAlign.Center,
            )
        }
        CoverArt(cover, Modifier.size(48.dp), 10)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                song.title, style = MaterialTheme.typography.titleMedium,
                color = if (current) cs.primary else cs.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (song.artist.isNotEmpty()) {
                Text(
                    song.artist, style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        if (current) {
            EqBars(playing, cs.primary)
        } else if (song.durationMs > 0) {
            Text(formatTime(song.durationMs), style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
        }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreHoriz, contentDescription = "Ещё") }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text("Играть следующим") },
                    leadingIcon = { Icon(Icons.Rounded.SkipNext, null) },
                    onClick = { menu = false; acts.onNext(song) },
                )
                DropdownMenuItem(
                    text = { Text("Добавить в альбом…") },
                    leadingIcon = { Icon(Icons.Rounded.LibraryAdd, null) },
                    onClick = { menu = false; acts.onAddToAlbum(song) },
                )
                val fav = song.path in acts.favs
                DropdownMenuItem(
                    text = { Text(if (fav) "Убрать из избранного" else "В избранное") },
                    leadingIcon = { Icon(if (fav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, null) },
                    onClick = { menu = false; acts.onFav(song) },
                )
                acts.onRemove?.let { remove ->
                    DropdownMenuItem(
                        text = { Text("Убрать из альбома") },
                        leadingIcon = { Icon(Icons.Rounded.Delete, null) },
                        onClick = { menu = false; remove(song) },
                    )
                }
            }
        }
    }
}

// ======================= Альбом =======================

/**
 * Страница альбома. Планшет: слева обложка, название и кнопки, справа список треков.
 * Телефон: всё в одной колонке. Цвета подстраиваются под обложку — как в плеере.
 */
@Composable
private fun AlbumPage(env: MusicEnv, model: AlbumModel, now: Pair<String, Boolean>, autoAdd: Boolean) {
    val ctx = env.ctx
    val st = env.st
    val scope = rememberCoroutineScope()
    val useCover = remember { ViewerPrefs.coverColors(ctx) }
    val src = remember(model.key) { CoverSource(model.key, model.customCover, model.songs.map { it.path }) }
    val cover = rememberCover(src, 640)

    CoverTheme(if (useCover) cover else null) {
        val cs = MaterialTheme.colorScheme
        val editable = model.userId != null
        var showAdd by remember { mutableStateOf(autoAdd) }
        var showEdit by remember { mutableStateOf(false) }
        var showDelete by remember { mutableStateOf(false) }
        var menu by remember { mutableStateOf(false) }

        val songs = model.songs
        val paths = remember(songs) { songs.map { it.path } }
        val uid = model.userId
        val acts = remember(st.favs, model.key) {
            val remove: ((Song) -> Unit)? = if (uid != null) ({ s: Song -> st.removeTrack(uid, s.path) }) else null
            songActions(env, remove)
        }
        val total = songs.sumOf { it.durationMs }
        val meta = countText(songs.size) + if (total > 0) " · ${totalText(total)}" else ""

        val onPlay: () -> Unit = { playQueue(ctx, paths, 0, false) }
        val onShuffle: () -> Unit = { playQueue(ctx, paths, Random.nextInt(paths.size.coerceAtLeast(1)), true) }
        val onPlus: () -> Unit = {
            if (editable) {
                showAdd = true
            } else {
                scope.launch {
                    st.createAlbum(model.title, model.description, paths, null)
                    toast(ctx, "Сохранено в «Мои альбомы»")
                }
            }
        }
        val more: @Composable () -> Unit = {
            RoundButton(Icons.Rounded.MoreHoriz, "Ещё", true) { menu = true }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text("Изменить название, описание и обложку") },
                    leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                    onClick = { menu = false; showEdit = true },
                )
                if (model.customCover != null) {
                    DropdownMenuItem(
                        text = { Text("Сбросить обложку") },
                        leadingIcon = { Icon(Icons.Rounded.RestartAlt, null) },
                        onClick = { menu = false; model.userId?.let { st.resetCover(it) } },
                    )
                }
                DropdownMenuItem(
                    text = { Text("Удалить альбом") },
                    leadingIcon = { Icon(Icons.Rounded.Delete, null) },
                    onClick = { menu = false; showDelete = true },
                )
            }
        }

        Scaffold(
            containerColor = cs.background,
            topBar = { MusicTopBar("", env.back) },
        ) { pad ->
            BoxWithConstraints(Modifier.padding(pad).fillMaxSize()) {
                val twoPane = maxWidth >= 640.dp
                if (twoPane) {
                    Row(Modifier.fillMaxSize()) {
                        Column(
                            Modifier.width(360.dp).fillMaxHeight().verticalScroll(rememberScrollState())
                                .padding(start = 24.dp, end = 12.dp, top = 8.dp, bottom = 24.dp),
                        ) {
                            AlbumInfo(cover, model, meta, songs.isNotEmpty(), editable, onPlay, onShuffle, onPlus, more)
                        }
                        TrackList(
                            Modifier.weight(1f).fillMaxHeight(), songs, now, acts, editable,
                            onAdd = { showAdd = true }, onPlayAt = { i -> playQueue(ctx, paths, i, null) },
                        )
                    }
                } else {
                    TrackList(
                        Modifier.fillMaxSize(), songs, now, acts, editable,
                        onAdd = { showAdd = true }, onPlayAt = { i -> playQueue(ctx, paths, i, null) },
                        header = {
                            AlbumInfo(
                                cover, model, meta, songs.isNotEmpty(), editable, onPlay, onShuffle, onPlus, more,
                                Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                            )
                        },
                    )
                }
            }
        }

        if (showAdd && model.userId != null) {
            AddSongsSheet(
                songs = st.songs.orEmpty(),
                existing = paths.toSet(),
                onDismiss = { showAdd = false },
                onAdd = { picked ->
                    showAdd = false
                    if (picked.isNotEmpty()) st.addTracks(model.userId, picked)
                },
            )
        }
        if (showEdit && model.userId != null) {
            AlbumEditDialog(
                title = "Изменить альбом", initialName = model.title, initialDesc = model.description,
                currentCover = cover, confirmText = "Сохранить",
                onDismiss = { showEdit = false },
                onConfirm = { name, desc, uri ->
                    showEdit = false
                    scope.launch { st.editAlbum(model.userId, name, desc, uri) }
                },
            )
        }
        if (showDelete && model.userId != null) {
            AlertDialog(
                onDismissRequest = { showDelete = false },
                title = { Text("Удалить альбом «${model.title}»?") },
                text = { Text("Сами песни останутся на устройстве — удалится только альбом.") },
                confirmButton = {
                    TextButton(onClick = {
                        showDelete = false
                        st.deleteAlbum(model.userId)
                        env.back()
                    }) { Text("Удалить") }
                },
                dismissButton = { TextButton(onClick = { showDelete = false }) { Text("Отмена") } },
            )
        }
    }
}

@Composable
private fun TrackList(
    modifier: Modifier,
    songs: List<Song>,
    now: Pair<String, Boolean>,
    acts: SongActions,
    editable: Boolean,
    onAdd: () -> Unit,
    onPlayAt: (Int) -> Unit,
    header: (@Composable () -> Unit)? = null,
) {
    val cs = MaterialTheme.colorScheme
    LazyColumn(modifier, contentPadding = PaddingValues(bottom = 24.dp)) {
        if (header != null) item { header() }
        if (songs.isEmpty()) {
            item {
                Column(Modifier.fillMaxWidth().padding(40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("В альбоме пока нет песен", color = cs.onSurfaceVariant)
                    if (editable) TextButton(onClick = onAdd) { Text("Добавить песни") }
                }
            }
        }
        itemsIndexed(songs, key = { _, s -> s.path }) { i, s ->
            SongRow(s, i + 1, s.path == now.first, now.second, acts) { onPlayAt(i) }
        }
    }
}

@Composable
private fun RoundButton(icon: androidx.compose.ui.graphics.vector.ImageVector, desc: String, enabled: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Box(
        Modifier.size(52.dp).clip(CircleShape).background(cs.secondaryContainer)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, desc, tint = cs.onSecondaryContainer.copy(alpha = if (enabled) 1f else 0.4f))
    }
}

@Composable
private fun AlbumInfo(
    cover: ImageBitmap?,
    model: AlbumModel,
    meta: String,
    hasSongs: Boolean,
    editable: Boolean,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    onPlus: () -> Unit,
    more: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    Column(modifier) {
        CoverArt(cover, Modifier.fillMaxWidth().aspectRatio(1f), 28)
        Spacer(Modifier.height(20.dp))
        Text(
            model.title, style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold, color = cs.onBackground, maxLines = 3, overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(4.dp))
        Text(model.kind, style = MaterialTheme.typography.titleMedium, color = cs.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(meta, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            RoundButton(Icons.Rounded.Shuffle, "Перемешать", hasSongs, onShuffle)
            Box(
                Modifier.weight(1f).height(52.dp).clip(CircleShape)
                    .background(cs.primary.copy(alpha = if (hasSongs) 1f else 0.3f))
                    .clickable(enabled = hasSongs, onClick = onPlay),
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.PlayArrow, null, tint = cs.onPrimary)
                    Spacer(Modifier.width(6.dp))
                    Text("Играть", color = cs.onPrimary, style = MaterialTheme.typography.titleMedium)
                }
            }
            if (editable) {
                RoundButton(Icons.Rounded.Add, "Добавить песни", true, onPlus)
                Box { more() }
            } else {
                RoundButton(Icons.Rounded.LibraryAdd, "Сохранить как мой альбом", hasSongs, onPlus)
            }
        }
        if (model.description.isNotBlank()) {
            Spacer(Modifier.height(16.dp))
            Text(model.description, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
        }
    }
}

// ======================= Диалоги и шторки =======================

@Composable
private fun AlbumEditDialog(
    title: String,
    initialName: String,
    initialDesc: String,
    currentCover: ImageBitmap?,
    confirmText: String,
    onDismiss: () -> Unit,
    onConfirm: (name: String, desc: String, cover: Uri?) -> Unit,
) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    var name by remember { mutableStateOf(initialName) }
    var desc by remember { mutableStateOf(initialDesc) }
    var picked by remember { mutableStateOf<Uri?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { if (it != null) picked = it }
    val preview by produceState<ImageBitmap?>(currentCover, picked) {
        val u = picked
        value = if (u == null) currentCover else Albums.preview(ctx, u, 400) ?: currentCover
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(150.dp).clip(RoundedCornerShape(20.dp)).clickable { launcher.launch("image/*") }) {
                        CoverArt(preview, Modifier.fillMaxSize(), 20)
                    }
                }
                TextButton(onClick = { launcher.launch("image/*") }, modifier = Modifier.fillMaxWidth()) {
                    Text(if (picked != null) "Выбрать другую обложку" else "Выбрать обложку")
                }
                OutlinedTextField(
                    value = name, onValueChange = { name = it }, singleLine = true,
                    label = { Text("Название") }, modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = desc, onValueChange = { desc = it }, minLines = 2, maxLines = 5,
                    label = { Text("Описание") }, modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "Без своей обложки берётся обложка первой песни, в которой она есть.",
                    style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = { onConfirm(name, desc, picked) }) { Text(confirmText) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}

@Composable
private fun PickAlbumDialog(albums: List<UserAlbum>, onPick: (UserAlbum) -> Unit, onNew: () -> Unit, onDismiss: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Добавить в альбом") },
        text = {
            LazyColumn(Modifier.heightIn(max = 380.dp)) {
                item {
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick = onNew).padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)).background(cs.secondaryContainer),
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Rounded.Add, null, tint = cs.onSecondaryContainer) }
                        Spacer(Modifier.width(12.dp))
                        Text("Новый альбом", style = MaterialTheme.typography.titleMedium)
                    }
                }
                items(albums, key = { it.id }) { a ->
                    val src = remember(a) { CoverSource("u:${a.id}:${a.rev}", a.cover, a.tracks) }
                    val cover = rememberCover(src, 120)
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { onPick(a) }.padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CoverArt(cover, Modifier.size(48.dp), 10)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(a.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(countText(a.tracks.size), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}

/** Шторка выбора песен для альбома: отмечаешь галочками, файлы не копируются — добавляются только ссылки. */
@Composable
private fun AddSongsSheet(songs: List<Song>, existing: Set<String>, onDismiss: () -> Unit, onAdd: (List<String>) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }
    var picked by remember { mutableStateOf<List<String>>(emptyList()) }
    val list = remember(songs, query) {
        val q = query.trim().lowercase()
        songs.filter {
            it.path !in existing && (q.isEmpty() || it.title.lowercase().contains(q) || it.artist.lowercase().contains(q))
        }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = cs.surfaceContainer) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.92f)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Добавить песни", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        if (picked.isEmpty()) "Отметьте нужные" else "Выбрано: ${picked.size}",
                        style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant,
                    )
                }
                Box(
                    Modifier.height(48.dp).clip(CircleShape)
                        .background(cs.primary.copy(alpha = if (picked.isEmpty()) 0.3f else 1f))
                        .clickable { onAdd(picked) }.padding(horizontal = 22.dp),
                    contentAlignment = Alignment.Center,
                ) { Text("Готово", color = cs.onPrimary, style = MaterialTheme.typography.titleMedium) }
            }
            OutlinedTextField(
                value = query, onValueChange = { query = it }, singleLine = true,
                placeholder = { Text("Поиск") }, leadingIcon = { Icon(Icons.Rounded.Search, null) },
                shape = CircleShape, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            )
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 24.dp)) {
                if (list.isEmpty()) {
                    item {
                        Text(
                            "Нет подходящих песен", Modifier.fillMaxWidth().padding(32.dp),
                            color = cs.onSurfaceVariant, textAlign = TextAlign.Center,
                        )
                    }
                }
                items(list, key = { it.path }) { s ->
                    val on = s.path in picked
                    val cover = rememberSongCover(s.path, 120)
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 8.dp).clip(RoundedCornerShape(16.dp))
                            .clickable { picked = if (on) picked - s.path else picked + s.path }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CoverArt(cover, Modifier.size(48.dp), 10)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(s.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (s.artist.isNotEmpty()) {
                                Text(
                                    s.artist, style = MaterialTheme.typography.bodyMedium,
                                    color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Checkbox(checked = on, onCheckedChange = { picked = if (on) picked - s.path else picked + s.path })
                    }
                }
            }
        }
    }
}
