package dev.myfiles

import android.graphics.BitmapFactory
import android.os.Environment
import android.webkit.MimeTypeMap
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.security.SecureRandom

// ======================= Свойства =======================

@Composable
private fun PropRow(label: String, value: String, mono: Boolean = false) {
    Column(Modifier.padding(vertical = 4.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        SelectionContainer {
            Text(
                value,
                style = MaterialTheme.typography.bodyMedium,
                fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default,
            )
        }
    }
}

@Composable
fun PropertiesDialog(file: File, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var size by remember { mutableStateOf<Long?>(null) }
    var count by remember { mutableStateOf<Int?>(null) }
    var dims by remember { mutableStateOf<String?>(null) }
    var sums by remember { mutableStateOf<Map<String, String>?>(null) }
    var summing by remember { mutableStateOf(false) }
    var sumError by remember { mutableStateOf(false) }

    LaunchedEffect(file) {
        val result = withContext(Dispatchers.IO) {
            var total = 0L
            var n = 0
            var d: String? = null
            if (file.isDirectory) {
                file.walkTopDown().forEach { if (it.isFile) { total += it.length(); n++ } }
            } else {
                total = file.length()
                if (Kind.fromName(file.name) == Kind.IMAGE) {
                    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(file.path, o)
                    if (o.outWidth > 0) d = "${o.outWidth} × ${o.outHeight}"
                }
            }
            Triple(total, n, d)
        }
        size = result.first
        count = if (file.isDirectory) result.second else null
        dims = result.third
    }

    val mime = if (file.isDirectory) "Папка"
    else MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase()) ?: "—"

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(file.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                PropRow("Путь", file.absolutePath)
                PropRow("Тип", mime)
                PropRow(
                    "Размер",
                    when {
                        size == null -> "Считаю…"
                        count != null -> "${formatSize(size!!)} · файлов: $count"
                        else -> "${formatSize(size!!)} (${size} Б)"
                    },
                )
                dims?.let { PropRow("Разрешение", it) }
                PropRow("Изменён", formatDate(file.lastModified()))
                PropRow(
                    "Доступ",
                    listOfNotNull(
                        if (file.canRead()) "чтение" else null,
                        if (file.canWrite()) "запись" else null,
                    ).joinToString(", ").ifEmpty { "нет" },
                )
                if (file.isFile) {
                    if (sums == null && !summing && !sumError) {
                        TextButton(onClick = {
                            scope.launch {
                                summing = true
                                val r = withContext(Dispatchers.IO) { runCatching { FileOps.checksums(file) } }
                                sums = r.getOrNull()
                                sumError = r.isFailure
                                summing = false
                            }
                        }) { Text("Вычислить контрольные суммы") }
                    }
                    if (summing) CircularProgressIndicator(Modifier.padding(8.dp).size(24.dp), strokeWidth = 2.dp)
                    if (sumError) Text("Не удалось прочитать файл", color = MaterialTheme.colorScheme.error)
                    sums?.forEach { (name, hex) -> PropRow(name, hex, mono = true) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Закрыть") } },
    )
}

// ======================= Выбор папки =======================

@Composable
fun FolderPickerDialog(start: File, onPick: (File) -> Unit, onDismiss: () -> Unit) {
    val root = remember { Environment.getExternalStorageDirectory() }
    var dir by remember { mutableStateOf(start) }
    val folders = remember(dir) {
        (dir.listFiles()?.filter { it.isDirectory && !it.name.startsWith(".") } ?: emptyList())
            .sortedBy { it.name.lowercase() }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Выберите папку") },
        text = {
            Column {
                Text(
                    dir.path,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.size(8.dp))
                LazyColumn(Modifier.heightIn(max = 320.dp)) {
                    val parent = dir.parentFile
                    if (dir.path != root.path && parent != null) {
                        item {
                            FolderRow("..") { dir = parent }
                        }
                    }
                    items(folders, key = { it.path }) { f -> FolderRow(f.name) { dir = f } }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onPick(dir) }) { Text("Выбрать эту папку") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}

@Composable
private fun FolderRow(name: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Folder, null, tint = androidx.compose.ui.graphics.Color(0xFFF5B83D))
        Spacer(Modifier.width(12.dp))
        Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// ======================= Пароли =======================

@Composable
private fun PasswordField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    show: Boolean,
    onToggleShow: () -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
        visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        trailingIcon = {
            IconButton(onClick = onToggleShow) {
                Icon(
                    if (show) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    contentDescription = "Показать пароль",
                )
            }
        },
    )
}

@Composable
fun PasswordDialog(wrong: Boolean, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var pw by remember { mutableStateOf("") }
    var show by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Введите пароль") },
        text = {
            Column {
                if (wrong) {
                    Text(
                        "Неверный пароль",
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                }
                PasswordField(pw, { pw = it }, "Пароль", show) { show = !show }
            }
        },
        confirmButton = { TextButton(enabled = pw.isNotEmpty(), onClick = { onConfirm(pw) }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}

private fun randomPassword(length: Int = 12): String {
    val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789"
    val rnd = SecureRandom()
    return buildString { repeat(length) { append(alphabet[rnd.nextInt(alphabet.length)]) } }
}

@Composable
fun CompressDialog(
    initialName: String,
    onConfirm: (name: String, password: String?) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(initialName) }
    var pw by remember { mutableStateOf("") }
    var show by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Сжать в ZIP") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Имя архива") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                PasswordField(pw, { pw = it }, "Пароль (необязательно)", show) { show = !show }
                TextButton(onClick = { pw = randomPassword(); show = true }) { Text("Случайный пароль") }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = { onConfirm(name.trim(), pw.ifEmpty { null }) },
            ) { Text("Сжать") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}

// ======================= Настройки просмотрщиков =======================

@Composable
fun SettingsDialog(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val kinds = listOf(
        Kind.IMAGE to "Встроенный просмотр изображений",
        Kind.VIDEO to "Встроенный видеоплеер",
        Kind.AUDIO to "Встроенный музыкальный плеер",
        Kind.TEXT to "Встроенный текстовый редактор",
    )
    val internal = remember { kinds.associate { it.first to mutableStateOf(ViewerPrefs.useInternal(ctx, it.first)) } }
    var seek by remember { mutableIntStateOf(ViewerPrefs.seekSeconds(ctx)) }
    var sub by remember { mutableIntStateOf(ViewerPrefs.subtitleSize(ctx)) }
    var wavy by remember { mutableStateOf(ViewerPrefs.wavySeek(ctx)) }
    var dot by remember { mutableStateOf(ViewerPrefs.seekDot(ctx)) }
    var coverCol by remember { mutableStateOf(ViewerPrefs.coverColors(ctx)) }
    var rootOn by remember { mutableStateOf(Root.enabled) }
    var rootBusy by remember { mutableStateOf(false) }
    var onlineLy by remember { mutableStateOf(ViewerPrefs.onlineLyrics(ctx)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Настройки просмотрщиков") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                kinds.forEach { (kind, label) ->
                    val state = internal.getValue(kind)
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = state.value, onCheckedChange = {
                            state.value = it
                            ViewerPrefs.setUseInternal(ctx, kind, it)
                        })
                    }
                }
                Text(
                    "Доступ",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 16.dp, bottom = 4.dp),
                )
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Действовать от имени root", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Для Android/data, Android/obb и системных папок. Нужен root на устройстве.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = rootOn,
                        enabled = !rootBusy,
                        onCheckedChange = { want ->
                            if (!want) { Root.disable(); rootOn = false }
                            else {
                                rootBusy = true
                                Root.runBackground({ if (!Root.enable()) error("denied") }) { ok ->
                                    rootBusy = false
                                    rootOn = ok
                                    android.widget.Toast.makeText(
                                        ctx,
                                        if (ok) "Root-доступ включён" else "Root не выдан",
                                        android.widget.Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            }
                        },
                    )
                }
                Text(
                    "Музыкальный плеер",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 16.dp, bottom = 4.dp),
                )
                listOf(
                    Triple("Волнистый прогресс", wavy) { v: Boolean -> wavy = v; ViewerPrefs.setWavySeek(ctx, v) },
                    Triple("Точка на конце шкалы", dot) { v: Boolean -> dot = v; ViewerPrefs.setSeekDot(ctx, v) },
                    Triple("Цвета по обложке", coverCol) { v: Boolean -> coverCol = v; ViewerPrefs.setCoverColors(ctx, v) },
                    Triple("Искать текст песен онлайн", onlineLy) { v: Boolean -> onlineLy = v; ViewerPrefs.setOnlineLyrics(ctx, v) },
                ).forEach { (label, value, set) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = value, onCheckedChange = set)
                    }
                }
                Text(
                    "Перемотка двойным тапом",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 16.dp, bottom = 4.dp),
                )
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ViewerPrefs.seekOptions.forEach { s ->
                        FilterChip(
                            selected = seek == s,
                            onClick = { seek = s; ViewerPrefs.setSeekSeconds(ctx, s) },
                            label = { Text("$s с") },
                        )
                    }
                }
                Text(
                    "Размер субтитров",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 16.dp, bottom = 4.dp),
                )
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ViewerPrefs.subtitleSizeLabels.forEachIndexed { i, label ->
                        FilterChip(
                            selected = sub == i,
                            onClick = { sub = i; ViewerPrefs.setSubtitleSize(ctx, i) },
                            label = { Text(label) },
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Готово") } },
    )
}

/** Строка выбора с радиокнопкой для диалогов-списков. */
@Composable
fun RadioRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Text(label)
    }
}


// ======================= Установка APK =======================

private class ApkInfo(val label: String, val pkg: String, val version: String, val code: Long, val installedCode: Long?, val installedName: String?)

@Suppress("DEPRECATION")
private fun readApk(ctx: android.content.Context, file: File): ApkInfo? = runCatching {
    val pm = ctx.packageManager
    val pi = pm.getPackageArchiveInfo(file.absolutePath, 0) ?: return null
    val ai = pi.applicationInfo
    val label = ai?.let {
        it.sourceDir = file.absolutePath
        it.publicSourceDir = file.absolutePath
        it.loadLabel(pm).toString()
    } ?: pi.packageName
    val code = if (android.os.Build.VERSION.SDK_INT >= 28) pi.longVersionCode else pi.versionCode.toLong()
    val installed = runCatching { pm.getPackageInfo(pi.packageName, 0) }.getOrNull()
    val ic = installed?.let { if (android.os.Build.VERSION.SDK_INT >= 28) it.longVersionCode else it.versionCode.toLong() }
    ApkInfo(label, pi.packageName, "${pi.versionName ?: "?"} ($code)", code, ic, installed?.versionName)
}.getOrNull()

/** Окно при нажатии на APK: сведения о пакете и кнопки «Установить» / «Отмена». */
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ApkDialog(file: File, onInstall: () -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val icon by androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, file.path) {
        value = AppIcons.forApk(ctx, file)
    }
    var loaded by remember { mutableStateOf(false) }
    val info by androidx.compose.runtime.produceState<ApkInfo?>(null, file.path) {
        value = withContext(Dispatchers.IO) { readApk(ctx, file) }
        loaded = true
    }
    val inf = info
    val installedCode = inf?.installedCode
    val action = when {
        inf == null || installedCode == null -> "Установить"
        inf.code > installedCode -> "Обновить"
        inf.code == installedCode -> "Переустановить"
        else -> "Заменить версией ниже"
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val img = icon
                if (img != null) {
                    androidx.compose.foundation.Image(img, null, Modifier.size(44.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp)))
                } else {
                    Icon(Icons.Rounded.Android, null, Modifier.size(44.dp), tint = MaterialTheme.colorScheme.primary)
                }
                Spacer(Modifier.width(14.dp))
                Text(file.name, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleLarge)
            }
        },
        text = {
            Column {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    if (inf != null) PropRow("Имя", inf.label)
                    PropRow("Размер", formatSize(file.length()))
                    PropRow("Изменено", formatDate(file.lastModified()))
                    when {
                        inf != null -> {
                            PropRow("О приложении", inf.pkg + "\n" + inf.version)
                            if (inf.installedName != null) PropRow("Сейчас установлено", inf.installedName)
                        }
                        loaded -> PropRow("О приложении", "Не удалось прочитать пакет (возможно, это набор частей)")
                        else -> PropRow("О приложении", "Читаю…")
                    }
                }
                Spacer(Modifier.size(16.dp))
                androidx.compose.material3.Button(
                    onClick = onInstall, modifier = Modifier.fillMaxWidth(),
                    shapes = androidx.compose.material3.ButtonDefaults.shapes(),
                ) { Text(action) }
                Spacer(Modifier.size(8.dp))
                androidx.compose.material3.FilledTonalButton(
                    onClick = onDismiss, modifier = Modifier.fillMaxWidth(),
                    shapes = androidx.compose.material3.ButtonDefaults.shapes(),
                ) { Text("Отмена") }
            }
        },
        confirmButton = {},
    )
}
