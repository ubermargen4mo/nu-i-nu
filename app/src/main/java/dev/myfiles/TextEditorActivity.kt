package dev.myfiles

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Redo
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

class TextEditorActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        edgeToEdgeDark()
        super.onCreate(savedInstanceState)
        val path = intent.getStringExtra(Viewers.EXTRA_PATH)
        if (path == null) {
            finish()
            return
        }
        val file = File(path)
        setContent {
            FilesTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    EditorScreen(file) { finish() }
                }
            }
        }
    }
}

private const val MAX_SIZE = 2L * 1024 * 1024
private const val MAX_MATCHES = 20_000
private const val MAX_HISTORY = 100
private val CHARSETS = listOf("UTF-8", "windows-1251", "KOI8-R", "ISO-8859-1")
private val BOM = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())

private class Loaded(val bytes: ByteArray, val charset: String, val bom: Boolean, val crlf: Boolean, val text: String)

private fun hasUtf8Bom(b: ByteArray) =
    b.size >= 3 && b[0] == BOM[0] && b[1] == BOM[1] && b[2] == BOM[2]

private fun isValidUtf8(b: ByteArray): Boolean = try {
    Charsets.UTF_8.newDecoder()
        .onMalformedInput(CodingErrorAction.REPORT)
        .onUnmappableCharacter(CodingErrorAction.REPORT)
        .decode(ByteBuffer.wrap(b))
    true
} catch (e: CharacterCodingException) {
    false
}

/** Декодирует байты и приводит переводы строк к \n (CRLF запоминается отдельно). */
private fun decode(bytes: ByteArray, charset: String): String {
    val skip = if (charset == "UTF-8" && hasUtf8Bom(bytes)) 3 else 0
    return String(bytes, skip, bytes.size - skip, Charset.forName(charset)).replace("\r\n", "\n")
}

private fun load(file: File): Loaded {
    if (file.length() > MAX_SIZE) throw IllegalStateException("Файл слишком большой для редактора (больше 2 МБ)")
    val bytes = file.readBytes()
    if (bytes.any { it == 0.toByte() }) throw IllegalStateException("Это не текстовый файл")
    val cs = if (isValidUtf8(bytes)) "UTF-8" else "windows-1251"
    val skip = if (cs == "UTF-8" && hasUtf8Bom(bytes)) 3 else 0
    val raw = String(bytes, skip, bytes.size - skip, Charset.forName(cs))
    return Loaded(bytes, cs, skip == 3, raw.contains("\r\n"), raw.replace("\r\n", "\n"))
}

/** Позиции всех вхождений [query] в [text]. */
private fun findAll(text: String, query: String, matchCase: Boolean): List<Int> {
    if (query.isEmpty()) return emptyList()
    val out = ArrayList<Int>()
    var i = text.indexOf(query, 0, ignoreCase = !matchCase)
    while (i >= 0 && out.size < MAX_MATCHES) {
        out += i
        i = text.indexOf(query, i + query.length, ignoreCase = !matchCase)
    }
    return out
}

/** Подсвечивает найденные фрагменты, текущий — ярче. */
private class HighlightTransformation(
    val matches: List<Int>,
    val length: Int,
    val current: Int,
    val normal: androidx.compose.ui.graphics.Color,
    val strong: androidx.compose.ui.graphics.Color,
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        if (matches.isEmpty()) return TransformedText(text, OffsetMapping.Identity)
        val b = AnnotatedString.Builder(text)
        matches.forEachIndexed { i, start ->
            val end = (start + length).coerceAtMost(text.length)
            if (start < end) b.addStyle(SpanStyle(background = if (i == current) strong else normal), start, end)
        }
        return TransformedText(b.toAnnotatedString(), OffsetMapping.Identity)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditorScreen(file: File, onClose: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val clipboard = LocalClipboardManager.current
    val scroll = rememberScrollState()

    var raw by remember { mutableStateOf<ByteArray?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var charset by remember { mutableStateOf("UTF-8") }
    var hasBom by remember { mutableStateOf(false) }
    var crlf by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf("") }
    var original by remember { mutableStateOf("") }
    var fontSize by remember { mutableIntStateOf(15) }
    var askDiscard by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }

    // Отмена / повтор
    val undo = remember { ArrayDeque<String>() }
    val redo = remember { ArrayDeque<String>() }
    var historyVersion by remember { mutableIntStateOf(0) }
    var lastPush by remember { mutableStateOf(0L) }

    // Поиск и замена
    var findOpen by remember { mutableStateOf(false) }
    var replaceMode by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var replacement by remember { mutableStateOf("") }
    var matchCase by remember { mutableStateOf(false) }
    var current by remember { mutableIntStateOf(0) }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }

    val modified = text != original
    val matches = remember(text, query, matchCase, findOpen) {
        if (findOpen) findAll(text, query, matchCase) else emptyList()
    }
    val cur = if (matches.isEmpty()) 0 else current.coerceIn(0, matches.size - 1)

    fun pushUndo(previous: String) {
        undo.addLast(previous)
        if (undo.size > MAX_HISTORY) undo.removeFirst()
        redo.clear()
        historyVersion++
    }

    fun setText(new: String, forcePush: Boolean = false) {
        if (new == text) return
        val now = System.currentTimeMillis()
        if (forcePush || now - lastPush > 700 || kotlin.math.abs(new.length - text.length) > 20) {
            pushUndo(text)
            lastPush = now
        } else {
            redo.clear()
            historyVersion++
        }
        text = new
    }

    LaunchedEffect(file) {
        val result = withContext(Dispatchers.IO) { runCatching { load(file) } }
        result.onSuccess {
            raw = it.bytes
            charset = it.charset
            hasBom = it.bom
            crlf = it.crlf
            text = it.text
            original = it.text
        }.onFailure { error = it.message ?: "Не удалось прочитать файл" }
    }

    // Прокрутка к текущему совпадению
    LaunchedEffect(cur, matches.size, query) {
        val l = layout
        if (findOpen && matches.isNotEmpty() && l != null) {
            val offset = matches[cur].coerceIn(0, l.layoutInput.text.length)
            val y = l.getLineTop(l.getLineForOffset(offset))
            scroll.animateScrollTo((y - 200f).toInt().coerceAtLeast(0))
        }
    }

    fun save(thenClose: Boolean) {
        scope.launch {
            val data = if (crlf) text.replace("\n", "\r\n") else text
            val bytes = data.toByteArray(Charset.forName(charset))
            val out = if (hasBom && charset == "UTF-8") BOM + bytes else bytes
            val r = withContext(Dispatchers.IO) { runCatching { file.writeBytes(out) } }
            if (r.isSuccess) {
                raw = out
                original = text
                if (thenClose) onClose() else snackbar.showSnackbar("Сохранено")
            } else {
                snackbar.showSnackbar("Ошибка: ${r.exceptionOrNull()?.message}")
            }
        }
    }

    fun doUndo() {
        val prev = undo.removeLastOrNull() ?: return
        redo.addLast(text)
        text = prev
        historyVersion++
    }

    fun doRedo() {
        val next = redo.removeLastOrNull() ?: return
        undo.addLast(text)
        text = next
        historyVersion++
    }

    fun replaceCurrent() {
        if (matches.isEmpty()) return
        val start = matches[cur]
        setText(text.substring(0, start) + replacement + text.substring(start + query.length), forcePush = true)
    }

    fun replaceAll() {
        if (matches.isEmpty()) return
        val sb = StringBuilder()
        var last = 0
        for (s in matches) {
            sb.append(text, last, s).append(replacement)
            last = s + query.length
        }
        sb.append(text, last, text.length)
        val count = matches.size
        setText(sb.toString(), forcePush = true)
        scope.launch { snackbar.showSnackbar("Заменено: $count") }
    }

    val requestClose = { if (modified) askDiscard = true else onClose() }
    BackHandler {
        if (findOpen) findOpen = false else requestClose()
    }

    val canUndo = historyVersion >= 0 && undo.isNotEmpty()
    val canRedo = historyVersion >= 0 && redo.isNotEmpty()

    Scaffold(
        containerColor = cs.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                file.name + if (modified) " •" else "",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(charset, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = { requestClose() }) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Назад")
                        }
                    },
                    actions = {
                        if (modified) {
                            IconButton(onClick = { save(false) }) { Icon(Icons.Rounded.Save, contentDescription = "Сохранить") }
                        }
                        IconButton(enabled = canUndo, onClick = { doUndo() }) {
                            Icon(Icons.Rounded.Undo, contentDescription = "Отменить")
                        }
                        IconButton(enabled = canRedo, onClick = { doRedo() }) {
                            Icon(Icons.Rounded.Redo, contentDescription = "Повторить")
                        }
                        IconButton(onClick = { findOpen = !findOpen }) {
                            Icon(Icons.Rounded.Search, contentDescription = "Найти")
                        }
                        Box {
                            IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, contentDescription = "Ещё") }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(
                                    text = { Text("Найти и заменить") },
                                    onClick = { menu = false; findOpen = true; replaceMode = true },
                                )
                                DropdownMenuItem(
                                    text = { Text("Копировать всё") },
                                    onClick = {
                                        menu = false
                                        clipboard.setText(AnnotatedString(text))
                                        scope.launch { snackbar.showSnackbar("Текст скопирован") }
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Шрифт крупнее") },
                                    onClick = { if (fontSize < 32) fontSize++ },
                                )
                                DropdownMenuItem(
                                    text = { Text("Шрифт мельче") },
                                    onClick = { if (fontSize > 9) fontSize-- },
                                )
                                Text(
                                    if (modified) "Кодировка (сначала сохраните)" else "Кодировка",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = cs.primary,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                )
                                CHARSETS.forEach { name ->
                                    DropdownMenuItem(
                                        text = { Text(if (name == charset) "✓ $name" else name) },
                                        enabled = !modified && raw != null,
                                        onClick = {
                                            menu = false
                                            raw?.let {
                                                charset = name
                                                text = decode(it, name)
                                                original = text
                                                undo.clear()
                                                redo.clear()
                                                historyVersion++
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = cs.background),
                )
                if (findOpen) {
                    FindBar(
                        query = query,
                        onQuery = { query = it; current = 0 },
                        replacement = replacement,
                        onReplacement = { replacement = it },
                        replaceMode = replaceMode,
                        onToggleReplace = { replaceMode = !replaceMode },
                        matchCase = matchCase,
                        onMatchCase = { matchCase = !matchCase; current = 0 },
                        count = matches.size,
                        index = cur,
                        onPrev = { if (matches.isNotEmpty()) current = (cur - 1 + matches.size) % matches.size },
                        onNext = { if (matches.isNotEmpty()) current = (cur + 1) % matches.size },
                        onReplace = { replaceCurrent() },
                        onReplaceAll = { replaceAll() },
                        onClose = { findOpen = false },
                    )
                }
            }
        },
    ) { padding ->
        val err = error
        when {
            err != null -> Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(err, color = cs.onSurfaceVariant, modifier = Modifier.padding(32.dp))
            }
            raw == null -> Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            else -> Box(
                Modifier
                    .padding(padding)
                    .fillMaxSize()
                    .imePadding()
                    .verticalScroll(scroll),
            ) {
                val highlight = remember(matches, query.length, cur, cs.primaryContainer, cs.secondary) {
                    HighlightTransformation(
                        matches = matches,
                        length = query.length,
                        current = cur,
                        normal = cs.primaryContainer,
                        strong = cs.secondary.copy(alpha = 0.55f),
                    )
                }
                BasicTextField(
                    value = text,
                    onValueChange = { setText(it) },
                    textStyle = TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = fontSize.sp,
                        lineHeight = (fontSize * 1.45f).sp,
                        color = cs.onSurface,
                    ),
                    cursorBrush = SolidColor(cs.primary),
                    visualTransformation = highlight,
                    onTextLayout = { layout = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 400.dp)
                        .padding(16.dp),
                )
            }
        }
    }

    if (askDiscard) {
        AlertDialog(
            onDismissRequest = { askDiscard = false },
            title = { Text("Сохранить изменения?") },
            text = { Text("В «${file.name}» есть несохранённые правки.") },
            confirmButton = { TextButton(onClick = { askDiscard = false; save(true) }) { Text("Сохранить") } },
            dismissButton = {
                Row {
                    TextButton(onClick = { askDiscard = false }) { Text("Отмена") }
                    TextButton(onClick = { askDiscard = false; onClose() }) { Text("Не сохранять") }
                }
            },
        )
    }
}

@Composable
private fun FindBar(
    query: String,
    onQuery: (String) -> Unit,
    replacement: String,
    onReplacement: (String) -> Unit,
    replaceMode: Boolean,
    onToggleReplace: () -> Unit,
    matchCase: Boolean,
    onMatchCase: () -> Unit,
    count: Int,
    index: Int,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onReplace: () -> Unit,
    onReplaceAll: () -> Unit,
    onClose: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = query,
                onValueChange = onQuery,
                placeholder = { Text("Найти") },
                singleLine = true,
                modifier = Modifier.weight(1f),
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { onQuery("") }) { Icon(Icons.Rounded.Close, contentDescription = "Очистить") }
                    }
                },
            )
            Text(
                if (query.isEmpty()) "" else if (count == 0) "0" else "${index + 1}/$count",
                style = MaterialTheme.typography.labelMedium,
                color = cs.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
            IconButton(onClick = onPrev) { Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Предыдущее") }
            IconButton(onClick = onNext) { Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Следующее") }
        }
        if (replaceMode) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = replacement,
                    onValueChange = onReplacement,
                    placeholder = { Text("Заменить на") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                TextButton(enabled = count > 0, onClick = onReplace) { Text("Заменить") }
                TextButton(enabled = count > 0, onClick = onReplaceAll) { Text("Все") }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = matchCase, onCheckedChange = { onMatchCase() })
            Text("Учитывать регистр", style = MaterialTheme.typography.bodySmall)
            Box(Modifier.weight(1f))
            TextButton(onClick = onToggleReplace) { Text(if (replaceMode) "Только поиск" else "Замена") }
            IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, contentDescription = "Закрыть поиск") }
        }
    }
}
