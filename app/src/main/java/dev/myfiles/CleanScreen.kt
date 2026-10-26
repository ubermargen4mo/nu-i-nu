package dev.myfiles

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.launch
import java.util.Locale

private enum class Sheet { CACHE, UNUSED }

/** Экран «Очистка»: вкладки «Анализировать» и «Очистка» с карточками, как в Cx. */
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun CleanScreen(vm: ExplorerViewModel) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var reload by remember { mutableIntStateOf(0) }
    var sheet by remember { mutableStateOf<Sheet?>(null) }
    var askClear by remember { mutableStateOf(false) }
    var clearing by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    val pager = rememberPagerState { 2 }

    // вернулись из настроек доступа — пересчитываем
    LifecycleResumeEffect(Unit) {
        reload++
        onPauseOrDispose { }
    }
    val data by produceState<Cleaner.Data?>(null, reload) {
        value = Cleaner.scan(ctx, vm.roots.first().file)
    }

    Column(Modifier.fillMaxSize().background(cs.background).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { vm.back() }) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Назад")
            }
            Text("Основная память", fontSize = 20.sp, modifier = Modifier.weight(1f).padding(start = 12.dp))
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, contentDescription = "Ещё") }
                androidx.compose.material3.DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text("Обновить") },
                        onClick = { menu = false; reload++ },
                    )
                }
            }
        }
        CompactTabs(listOf("АНАЛИЗИРОВАТЬ", "ОЧИСТКА"), pager.currentPage) { i ->
            scope.launch { pager.animateScrollToPage(i) }
        }

        val d = data
        if (d == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { androidx.compose.material3.LoadingIndicator() }
        } else {
            HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { page ->
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (page == 0) Analyze(ctx, vm, d) { sheet = it } else Cleanup(ctx, d, clearing, { askClear = true }) { sheet = it }
                }
            }
        }
    }

    // ---- «Еще»: полные списки ----
    val d = data
    if (sheet != null && d?.apps != null) {
        val list = when (sheet) {
            Sheet.CACHE -> d.apps.filter { it.cache > 0 }.sortedByDescending { it.cache }.take(100)
            else -> unused(d).take(100)
        }
        ModalBottomSheet(onDismissRequest = { sheet = null }, containerColor = cs.surfaceContainer) {
            Text(
                if (sheet == Sheet.CACHE) "Кэш-файлы" else "Не используются",
                fontSize = 22.sp, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
            LazyColumn(Modifier.fillMaxWidth()) {
                items(list) { a -> AppRow(ctx, a, if (sheet == Sheet.CACHE) a.cache else a.size, Modifier.padding(horizontal = 16.dp)) }
            }
        }
    }

    // ---- подтверждение очистки ----
    if (askClear) {
        AlertDialog(
            onDismissRequest = { askClear = false },
            title = { Text("Очистить кэш?") },
            text = {
                Text(
                    if (Root.enabled) "Будет очищен кэш всех программ (через root). Данные и настройки программ не затрагиваются."
                    else "Без root Android позволяет очистить только кэш самого проводника. Кэш других программ можно очистить " +
                        "в настройках памяти или включить root-режим в настройках проводника."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    askClear = false
                    clearing = true
                    scope.launch {
                        val all = Cleaner.clearCaches(ctx)
                        clearing = false
                        reload++
                        Toast.makeText(ctx, if (all) "Кэш очищен" else "Очищен кэш проводника", Toast.LENGTH_SHORT).show()
                    }
                }) { Text("Очистить") }
            },
            dismissButton = {
                Row {
                    if (!Root.enabled) {
                        TextButton(onClick = {
                            askClear = false
                            runCatching { ctx.startActivity(Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS)) }
                        }) { Text("Настройки памяти") }
                    }
                    TextButton(onClick = { askClear = false }) { Text("Отмена") }
                }
            },
        )
    }
}

private fun unused(d: Cleaner.Data): List<Cleaner.AppInfo> {
    val limit = System.currentTimeMillis() - Cleaner.UNUSED_DAYS * 86_400_000L
    return d.apps.orEmpty().filter { it.user && it.lastUsed < limit }.sortedByDescending { it.size }
}

// ======================= Вкладка «Анализировать» =======================

@Composable
private fun Analyze(
    ctx: android.content.Context,
    vm: ExplorerViewModel,
    d: Cleaner.Data,
    openSheet: (Sheet) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val used = (d.total - d.free).coerceAtLeast(0L)
    val pct = if (d.total > 0) (used * 100 / d.total).toInt() else 0

    CleanCard("Основная память", "${formatGbWhole(d.free)} свободно", more = "ЕЩЕ", onMore = { vm.navigate(vm.roots.first().file) }) {
        Text(
            "$pct%", fontSize = 34.sp, modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        Box(Modifier.fillMaxWidth().padding(vertical = 8.dp).height(4.dp).background(cs.outlineVariant)) {
            Box(Modifier.fillMaxWidth(pct / 100f).height(4.dp).background(cs.primary))
        }
        val c = d.cats
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            Column(Modifier.weight(1f).padding(end = 10.dp)) {
                CatRow(Icons.Rounded.Image, Color(0xFF7B1FA2), "Фото", c.photo)
                CatRow(Icons.Rounded.PlayCircle, Color(0xFFC62828), "Видео", c.video)
                CatRow(Icons.Rounded.FolderZip, Color(0xFF78909C), "Сжатые файлы", c.archives)
            }
            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                CatRow(Icons.Rounded.MusicNote, Color(0xFF00897B), "Аудио", c.audio)
                CatRow(Icons.Rounded.Description, Color(0xFF2B5797), "Документы", c.docs)
                CatRow(Icons.Rounded.MoreHoriz, Color(0xFF78909C), "Другое", c.other)
            }
        }
    }

    if (d.apps == null) {
        UsageAccessCard(ctx)
    } else {
        val user = d.apps.filter { it.user }.sortedByDescending { it.size }
        CleanCard("Программы", sizeText(user.sumOf { it.size }), more = "ЕЩЕ", onMore = { vm.openApps() }) {
            user.take(2).forEach { AppRow(ctx, it, it.size) }
        }
    }

    CleanCard(
        "Большие файлы", sizeText(d.largeTotal), sub = "Файлы больше, чем 10 МБ",
        more = "ЕЩЕ", onMore = { vm.openLarge() },
    ) {
        val root = vm.roots.first().file.path
        d.large.take(2).forEach { f ->
            Row(
                Modifier.fillMaxWidth().clickable { Viewers.open(ctx, f.file, vm.sortBy, vm.ascending, vm.showHidden) }.padding(vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                KindBadge(f)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(f.name, fontSize = 15.sp, lineHeight = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        (f.file.parent ?: "").removePrefix(root).ifEmpty { "/" },
                        fontSize = 14.sp, lineHeight = 18.sp, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(formatSize(f.size), fontSize = 15.sp, color = cs.primary)
            }
        }
    }
}

// ======================= Вкладка «Очистка» =======================

@Composable
private fun Cleanup(
    ctx: android.content.Context,
    d: Cleaner.Data,
    clearing: Boolean,
    onClear: () -> Unit,
    openSheet: (Sheet) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val apps = d.apps
    if (apps == null) {
        UsageAccessCard(ctx)
        return
    }
    val cache = apps.filter { it.cache > 0 }.sortedByDescending { it.cache }
    CleanCard(
        "Кэш-файлы", sizeText(cache.sumOf { it.cache }),
        sub = "Кэш-файлы - это временные файлы, которые хранятся программами",
        more = "ЕЩЕ", onMore = { openSheet(Sheet.CACHE) },
        action = if (clearing) "ОЧИСТКА…" else "ОЧИСТИТЬ", onAction = { if (!clearing) onClear() },
    ) {
        cache.take(2).forEach { AppRow(ctx, it, it.cache) }
    }
    val un = unused(d)
    CleanCard("Не используются", sizeText(un.sumOf { it.size }), more = "ЕЩЕ", onMore = { openSheet(Sheet.UNUSED) }) {
        if (un.isEmpty()) {
            Text("Все программы использовались за последние ${Cleaner.UNUSED_DAYS} дней", color = cs.onSurfaceVariant, fontSize = 14.sp, modifier = Modifier.padding(vertical = 8.dp))
        }
        un.take(2).forEach { AppRow(ctx, it, it.size) }
    }
}

// ======================= Элементы =======================

private fun sizeText(bytes: Long): String =
    if (bytes >= 1L shl 30) String.format(Locale.getDefault(), "%.2f ГБ", bytes / 1073741824.0) else formatSize(bytes)

@Composable
private fun CleanCard(
    title: String,
    value: String,
    sub: String? = null,
    more: String? = null,
    onMore: () -> Unit = {},
    action: String? = null,
    onAction: () -> Unit = {},
    content: @Composable () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(cs.surfaceContainer).padding(top = 16.dp)) {
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.Bottom) {
            Text(title, fontSize = 21.sp, lineHeight = 28.sp)
            Spacer(Modifier.width(10.dp))
            Text(value, fontSize = 21.sp, lineHeight = 28.sp, color = cs.primary)
        }
        if (sub != null) {
            Text(sub, fontSize = 14.sp, color = cs.onSurfaceVariant, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp))
        }
        Column(Modifier.padding(horizontal = 16.dp).padding(top = 6.dp)) { content() }
        if (more != null || action != null) {
            HorizontalDivider(Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp), color = cs.outlineVariant)
            Row(Modifier.fillMaxWidth().height(52.dp)) {
                if (action != null) {
                    Box(Modifier.weight(1f).fillMaxSize().clickable(onClick = onAction), contentAlignment = Alignment.Center) {
                        Text(action, fontSize = 14.sp, letterSpacing = 1.5.sp, color = cs.primary)
                    }
                }
                if (more != null) {
                    Box(Modifier.weight(1f).fillMaxSize().clickable(onClick = onMore), contentAlignment = Alignment.Center) {
                        Text(more, fontSize = 14.sp, letterSpacing = 1.5.sp)
                    }
                }
            }
        } else {
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun CatRow(icon: ImageVector, tint: Color, label: String, size: Long) {
    val cs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().height(34.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(20.dp), tint = tint)
        Spacer(Modifier.width(10.dp))
        Text(label, fontSize = 15.sp, lineHeight = 20.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(formatSize(size), fontSize = 13.sp, lineHeight = 18.sp, color = cs.onSurfaceVariant)
    }
}

@Composable
private fun AppRow(ctx: android.content.Context, a: Cleaner.AppInfo, size: Long, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val icon by produceState<ImageBitmap?>(null, a.pkg) { value = AppIcons.forPackage(ctx, a.pkg) }
    Row(
        modifier.fillMaxWidth()
            .clickable {
                runCatching {
                    ctx.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${a.pkg}"))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
            }
            .padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(38.dp).clip(RoundedCornerShape(8.dp)).background(cs.secondaryContainer)) {
            icon?.let { Image(it, null, Modifier.fillMaxSize()) }
        }
        Spacer(Modifier.width(12.dp))
        Text(a.name, fontSize = 16.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(formatSize(size), fontSize = 15.sp, color = cs.primary)
    }
}

@Composable
private fun KindBadge(item: FileItem) {
    val cs = MaterialTheme.colorScheme
    Box(
        Modifier.size(34.dp).clip(RoundedCornerShape(8.dp)).background(kindColor(item.kind, cs.onSurfaceVariant)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(kindIcon(item.kind), null, Modifier.size(20.dp), tint = Color.White)
    }
}

@Composable
private fun UsageAccessCard(ctx: android.content.Context) {
    CleanCard("Нужен доступ", "", sub = "Чтобы показать размеры программ и кэша, Android требует выдать доступ к статистике использования. Данные остаются на устройстве.",
        more = "ВЫДАТЬ ДОСТУП", onMore = {
            runCatching {
                ctx.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }) { }
}
