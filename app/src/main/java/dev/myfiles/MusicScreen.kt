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
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SwapVert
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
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
    var tagEdits by mutableStateOf<List<TagAlbumEdit>>(emptyList())
    private var index: Map<String, Song> = emptyMap()

    init { Albums.attach(app) }

    suspend fun refresh() {
        albums = withContext(Dispatchers.IO) { Albums.load(app) }
        tagEdits = withContext(Dispatchers.IO) { TagAlbums.load(app) }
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

    fun setOrder(id: String, order: List<String>) {
        commit(albums.map {
            if (it.id == id) it.copy(tracks = order + (it.tracks - order.toSet()), rev = now()) else it
        })
    }

    // ---- правки альбомов из тегов (сами теги файлов не меняются)

    private fun commitTags(list: List<TagAlbumEdit>) {
        tagEdits = list
        TagAlbums.save(app, list)
    }

    private fun tagEdit(key: String) = tagEdits.firstOrNull { it.key == key } ?: TagAlbums.blank(key)

    private fun updateTag(key: String, change: (TagAlbumEdit) -> TagAlbumEdit) {
        val n = change(tagEdit(key)).copy(rev = now())
        commitTags(tagEdits.filter { it.key != key } + n)
    }

    suspend fun editTagAlbum(key: String, name: String, subtitle: String, desc: String, coverUri: Uri?) {
        val cur = tagEdit(key)
        val cover = if (coverUri != null) Albums.saveCover(app, TagAlbums.coverId(key), coverUri, cur.cover) ?: cur.cover else cur.cover
        val t = name.trim()
        val sub = subtitle.trim()
        updateTag(key) {
            it.copy(
                title = if (t.isNotEmpty() && t != key) t else null,
                subtitle = if (sub.isNotEmpty()) sub else null,
                description = desc.trim(),
                cover = cover,
            )
        }
    }

    fun resetTagCover(key: String) {
        Albums.deleteCover(tagEdit(key).cover)
        updateTag(key) { it.copy(cover = null) }
    }

    fun addTagTracks(key: String, paths: List<String>) {
        updateTag(key) { it.copy(added = (it.added + paths).distinct(), removed = it.removed - paths.toSet()) }
    }

    fun removeTagTrack(key: String, path: String) {
        updateTag(key) { it.copy(added = it.added - path, removed = (it.removed + path).distinct(), order = it.order - path) }
    }

    fun setTagOrder(key: String, order: List<String>) {
        updateTag(key) { it.copy(order = order) }
    }

    fun resetTagAlbum(key: String) {
        val cur = tagEdits.firstOrNull { it.key == key } ?: return
        Albums.deleteCover(cur.cover)
        commitTags(tagEdits.filter { it.key != key })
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
    val editTags: (Song) -> Unit,
)

/** То, что можно сделать с песней из её меню «⋯». */
private class SongActions(
    val favs: Set<String>,
    val onFav: (Song) -> Unit,
    val onNext: (Song) -> Unit,
    val onAddToAlbum: (Song) -> Unit,
    val onEditTags: (Song) -> Unit,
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
    /** Ключ альбома из тегов (исходное название), если это он. */
    val tagKey: String? = null,
    /** У альбома из тегов есть правки пользователя. */
    val edited: Boolean = false,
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
    val v by produceState<ImageBitmap?>(Tracks.peek(path, px)?.cover, path, px, Tracks.rev) {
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
    var tagSong by remember { mutableStateOf<Song?>(null) }

    val env = MusicEnv(
        st = st, vm = vm, ctx = ctx,
        push = { stack.add(it) },
        back = { if (stack.size > 1) stack.removeAt(stack.lastIndex) else vm.back() },
        newAlbum = { createWith = it },
        addToAlbum = { pickSong = it },
        editTags = { tagSong = it },
    )
    val tagAlbums = remember(st.songs, st.tagEdits) { TagAlbums.build(st.songs.orEmpty(), st.tagEdits) }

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
                val a = tagAlbums.firstOrNull { it.key == p.name }
                if (a == null) Box(Modifier.fillMaxSize()) else {
                    val model = remember(a) {
                        AlbumModel(
                            key = "t:${a.key}:${a.rev}:${a.songs.size}", title = a.title, kind = a.subtitle,
                            description = a.description, customCover = a.cover, songs = a.songs, userId = null,
                            tagKey = a.key, edited = a.edited,
                        )
                    }
                    AlbumPage(env, model, now, false)
                }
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
            onConfirm = { name, desc, uri, _ ->
                createWith = null
                scope.launch {
                    val a = st.createAlbum(name, desc, tracks, uri)
                    stack.add(Page.UserAlbumPage(a.id, autoAdd = tracks.isEmpty()))
                }
            },
        )
    }
    tagSong?.let { song ->
        TagEditorDialog(
            path = song.path,
            onDismiss = { tagSong = null },
            onSaved = { scope.launch { st.refresh() } },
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
private fun MusicHomePage(env: MusicEnv, tagAlbums: List<TagAlbum>) {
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
                                items(tagAlbums, key = { it.key }) { a ->
                                    val src = remember(a) {
                                        CoverSource("t:${a.key}:${a.rev}:${a.songs.size}", a.cover, a.songs.map { it.path })
                                    }
                                    AlbumTile(a.title, countText(a.songs.size), src, tile) {
                                        env.push(Page.TagAlbumPage(a.key))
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
    onEditTags = { env.editTags(it) },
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
                DropdownMenuItem(
                    text = { Text("Изменить теги…") },
                    leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                    onClick = { menu = false; acts.onEditTags(song) },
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
 * Страница альбома. Планшет: слева крупная обложка, название и кнопки, справа список треков.
 * Телефон: всё в одной колонке. Цвета подстраиваются под обложку — как в плеере.
 * Правятся и альбомы пользователя, и альбомы из тегов (там правки хранятся отдельно, теги файлов не меняются).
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
        val uid = model.userId
        val tkey = model.tagKey
        var showAdd by remember { mutableStateOf(autoAdd) }
        var showEdit by remember { mutableStateOf(false) }
        var showDelete by remember { mutableStateOf(false) }
        var showReset by remember { mutableStateOf(false) }
        var showApplyCover by remember { mutableStateOf(false) }
        var applying by remember { mutableStateOf(false) }
        var reorder by remember { mutableStateOf(false) }
        var menu by remember { mutableStateOf(false) }

        val songs = model.songs
        val paths = remember(songs) { songs.map { it.path } }
        val addTracks: (List<String>) -> Unit = { p ->
            if (uid != null) st.addTracks(uid, p) else if (tkey != null) st.addTagTracks(tkey, p)
        }
        val removeTrack: (String) -> Unit = { p ->
            if (uid != null) st.removeTrack(uid, p) else if (tkey != null) st.removeTagTrack(tkey, p)
        }
        val setOrder: (List<String>) -> Unit = { o ->
            if (uid != null) st.setOrder(uid, o) else if (tkey != null) st.setTagOrder(tkey, o)
        }
        val acts = remember(st.favs, model.key) {
            songActions(env) { s: Song -> removeTrack(s.path) }
        }
        val total = songs.sumOf { it.durationMs }
        val meta = countText(songs.size) + if (total > 0) " · ${totalText(total)}" else ""

        BackHandler(enabled = reorder) { reorder = false }

        val onPlay: () -> Unit = { playQueue(ctx, paths, 0, false) }
        val onShuffle: () -> Unit = { playQueue(ctx, paths, Random.nextInt(paths.size.coerceAtLeast(1)), true) }
        val onPlus: () -> Unit = { showAdd = true }
        val more: @Composable () -> Unit = {
            RoundButton(Icons.Rounded.MoreHoriz, "Ещё", true) { menu = true }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text("Изменить название, описание и обложку") },
                    leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                    onClick = { menu = false; showEdit = true },
                )
                if (songs.size > 1) {
                    DropdownMenuItem(
                        text = { Text("Изменить порядок треков") },
                        leadingIcon = { Icon(Icons.Rounded.SwapVert, null) },
                        onClick = { menu = false; reorder = true },
                    )
                }
                DropdownMenuItem(
                    text = { Text("Обложку альбома — всем трекам") },
                    leadingIcon = { Icon(Icons.Rounded.Image, null) },
                    enabled = songs.isNotEmpty(),
                    onClick = { menu = false; showApplyCover = true },
                )
                if (model.customCover != null) {
                    DropdownMenuItem(
                        text = { Text("Сбросить обложку") },
                        leadingIcon = { Icon(Icons.Rounded.RestartAlt, null) },
                        onClick = {
                            menu = false
                            if (uid != null) st.resetCover(uid) else if (tkey != null) st.resetTagCover(tkey)
                        },
                    )
                }
                if (tkey != null) {
                    DropdownMenuItem(
                        text = { Text("Сохранить как мой альбом") },
                        leadingIcon = { Icon(Icons.Rounded.LibraryAdd, null) },
                        onClick = {
                            menu = false
                            scope.launch {
                                st.createAlbum(model.title, model.description, paths, null)
                                toast(ctx, "Сохранено в «Мои альбомы»")
                            }
                        },
                    )
                    if (model.edited) {
                        DropdownMenuItem(
                            text = { Text("Сбросить все правки") },
                            leadingIcon = { Icon(Icons.Rounded.RestartAlt, null) },
                            onClick = { menu = false; showReset = true },
                        )
                    }
                }
                if (uid != null) {
                    DropdownMenuItem(
                        text = { Text("Удалить альбом") },
                        leadingIcon = { Icon(Icons.Rounded.Delete, null) },
                        onClick = { menu = false; showDelete = true },
                    )
                }
            }
        }

        Scaffold(
            containerColor = cs.background,
            topBar = {
                MusicTopBar("", env.back) {
                    if (reorder) TextButton(onClick = { reorder = false }) { Text("Готово") }
                }
            },
        ) { pad ->
            BoxWithConstraints(Modifier.padding(pad).fillMaxSize()) {
                val twoPane = maxWidth >= 640.dp
                if (twoPane) {
                    // Левая часть занимает почти половину экрана: обложка крупная, треки уезжают вправо
                    val paneW = (maxWidth * 0.46f).coerceIn(360.dp, 680.dp)
                    val side = minOf(paneW - 36.dp, maxHeight - 260.dp).coerceAtLeast(240.dp)
                    Row(Modifier.fillMaxSize()) {
                        Column(
                            Modifier.width(paneW).fillMaxHeight().verticalScroll(rememberScrollState())
                                .padding(start = 24.dp, end = 12.dp, top = 8.dp, bottom = 24.dp),
                        ) {
                            AlbumInfo(cover, model, meta, songs.isNotEmpty(), onPlay, onShuffle, onPlus, more, Modifier.width(side))
                        }
                        AlbumTracks(
                            reorder, Modifier.weight(1f).fillMaxHeight(), songs, now, acts,
                            onAdd = { showAdd = true }, onPlayAt = { i -> playQueue(ctx, paths, i, null) },
                            onOrder = setOrder,
                        )
                    }
                } else {
                    AlbumTracks(
                        reorder, Modifier.fillMaxSize(), songs, now, acts,
                        onAdd = { showAdd = true }, onPlayAt = { i -> playQueue(ctx, paths, i, null) },
                        onOrder = setOrder,
                        header = {
                            AlbumInfo(
                                cover, model, meta, songs.isNotEmpty(), onPlay, onShuffle, onPlus, more,
                                Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                            )
                        },
                    )
                }
            }
        }

        if (showAdd) {
            AddSongsSheet(
                songs = st.songs.orEmpty(),
                existing = paths.toSet(),
                onDismiss = { showAdd = false },
                onAdd = { picked ->
                    showAdd = false
                    if (picked.isNotEmpty()) addTracks(picked)
                },
            )
        }
        if (showEdit) {
            AlbumEditDialog(
                title = "Изменить альбом", initialName = model.title, initialDesc = model.description,
                initialSubtitle = if (tkey != null) model.kind else null,
                currentCover = cover, confirmText = "Сохранить",
                onDismiss = { showEdit = false },
                onConfirm = { name, desc, uri, sub ->
                    showEdit = false
                    scope.launch {
                        if (uid != null) st.editAlbum(uid, name, desc, uri)
                        else if (tkey != null) st.editTagAlbum(tkey, name, sub, desc, uri)
                    }
                },
            )
        }
        if (showDelete && uid != null) {
            AlertDialog(
                onDismissRequest = { showDelete = false },
                title = { Text("Удалить альбом «${model.title}»?") },
                text = { Text("Сами песни останутся на устройстве — удалится только альбом.") },
                confirmButton = {
                    TextButton(onClick = {
                        showDelete = false
                        st.deleteAlbum(uid)
                        env.back()
                    }) { Text("Удалить") }
                },
                dismissButton = { TextButton(onClick = { showDelete = false }) { Text("Отмена") } },
            )
        }
        if (showApplyCover) {
            AlertDialog(
                onDismissRequest = { showApplyCover = false },
                title = { Text("Обложка всем трекам?") },
                text = {
                    Text("Текущая обложка альбома будет записана в теги ${countText(songs.size)}. Файлы изменятся, у треков своя обложка заменится.")
                },
                confirmButton = {
                    TextButton(onClick = {
                        showApplyCover = false
                        applying = true
                        scope.launch {
                            val c = TagEdit.albumCover(model.customCover, paths)
                            if (c == null) {
                                toast(ctx, "У альбома нет обложки")
                            } else {
                                val n = TagEdit.applyCover(ctx, paths, c)
                                toast(ctx, "Обложка записана: $n из ${paths.size}")
                                st.refresh()
                            }
                            applying = false
                        }
                    }) { Text("Записать") }
                },
                dismissButton = { TextButton(onClick = { showApplyCover = false }) { Text("Отмена") } },
            )
        }
        if (applying) {
            AlertDialog(
                onDismissRequest = {},
                title = { Text("Записываю обложку…") },
                text = { CircularProgressIndicator() },
                confirmButton = {},
            )
        }
        if (showReset && tkey != null) {
            AlertDialog(
                onDismissRequest = { showReset = false },
                title = { Text("Сбросить правки альбома?") },
                text = { Text("Название, описание, обложка, добавленные и убранные треки и порядок вернутся к тому, что записано в тегах. Сами файлы не изменятся.") },
                confirmButton = {
                    TextButton(onClick = { showReset = false; st.resetTagAlbum(tkey) }) { Text("Сбросить") }
                },
                dismissButton = { TextButton(onClick = { showReset = false }) { Text("Отмена") } },
            )
        }
    }
}

/** Обычный список треков или, в режиме перестановки, список с ручками для перетаскивания. */
@Composable
private fun AlbumTracks(
    reorder: Boolean,
    modifier: Modifier,
    songs: List<Song>,
    now: Pair<String, Boolean>,
    acts: SongActions,
    onAdd: () -> Unit,
    onPlayAt: (Int) -> Unit,
    onOrder: (List<String>) -> Unit,
    header: (@Composable () -> Unit)? = null,
) {
    if (reorder) ReorderList(modifier, songs, onOrder, header)
    else TrackList(modifier, songs, now, acts, true, onAdd, onPlayAt, header)
}

private val ReorderRowHeight = 64.dp

/**
 * Перестановка: тянешь за ручку справа, строки уступают место. Порядок сохраняется, когда палец отпущен.
 * Высота строк одинаковая — по ней считается, когда менять места.
 */
@Composable
private fun ReorderList(
    modifier: Modifier,
    songs: List<Song>,
    onOrder: (List<String>) -> Unit,
    header: (@Composable () -> Unit)? = null,
) {
    val cs = MaterialTheme.colorScheme
    val rowPx = with(LocalDensity.current) { ReorderRowHeight.toPx() }
    val items = remember { mutableStateListOf<Song>().apply { addAll(songs) } }
    val listState = rememberLazyListState()
    var dragging by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }

    LazyColumn(modifier, state = listState, contentPadding = PaddingValues(bottom = 24.dp)) {
        if (header != null) item(key = "header") { header() }
        itemsIndexed(items, key = { _, s -> s.path }) { _, s ->
            val isDragged = dragging == s.path
            val cover = rememberSongCover(s.path, 120)
            val rowMod = if (isDragged) {
                Modifier.zIndex(1f).graphicsLayer { translationY = dragOffset }
            } else {
                Modifier.animateItem()
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(ReorderRowHeight)
                    .then(rowMod)
                    .padding(horizontal = 8.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (isDragged) cs.secondaryContainer else Color.Transparent)
                    .padding(start = 8.dp),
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
                Box(
                    Modifier.size(56.dp).pointerInput(s.path) {
                        detectDragGestures(
                            onDragStart = { dragging = s.path; dragOffset = 0f },
                            onDragEnd = {
                                dragging = null
                                dragOffset = 0f
                                onOrder(items.map { it.path })
                            },
                            onDragCancel = {
                                dragging = null
                                dragOffset = 0f
                                onOrder(items.map { it.path })
                            },
                            onDrag = { change, drag ->
                                change.consume()
                                dragOffset += drag.y
                                var i = items.indexOfFirst { it.path == s.path }
                                while (i >= 0 && dragOffset > rowPx / 2 && i < items.lastIndex) {
                                    items.add(i + 1, items.removeAt(i)); i++; dragOffset -= rowPx
                                }
                                while (i >= 0 && dragOffset < -rowPx / 2 && i > 0) {
                                    items.add(i - 1, items.removeAt(i)); i--; dragOffset += rowPx
                                }
                                // у края списка — прокручиваем
                                val info = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == s.path }
                                if (info != null) {
                                    val center = info.offset + info.size / 2f + dragOffset
                                    val d = when {
                                        center < listState.layoutInfo.viewportStartOffset + rowPx -> -18f
                                        center > listState.layoutInfo.viewportEndOffset - rowPx -> 18f
                                        else -> 0f
                                    }
                                    if (d != 0f) {
                                        listState.dispatchRawDelta(d)
                                        dragOffset += d
                                    }
                                }
                            },
                        )
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.DragHandle, contentDescription = "Перетащить", tint = cs.onSurfaceVariant)
                }
            }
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
            RoundButton(Icons.Rounded.Add, "Добавить песни", true, onPlus)
            Box { more() }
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
    onConfirm: (name: String, desc: String, cover: Uri?, subtitle: String) -> Unit,
    /** Строка под названием (исполнитель); null — не показывать. */
    initialSubtitle: String? = null,
) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    var name by remember { mutableStateOf(initialName) }
    var desc by remember { mutableStateOf(initialDesc) }
    var subtitle by remember { mutableStateOf(initialSubtitle.orEmpty()) }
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
                if (initialSubtitle != null) {
                    OutlinedTextField(
                        value = subtitle, onValueChange = { subtitle = it }, singleLine = true,
                        label = { Text("Исполнитель") }, modifier = Modifier.fillMaxWidth(),
                    )
                }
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
            TextButton(enabled = name.isNotBlank(), onClick = { onConfirm(name, desc, picked, subtitle) }) { Text(confirmText) }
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
