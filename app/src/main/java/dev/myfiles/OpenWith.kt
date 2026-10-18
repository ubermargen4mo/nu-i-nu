package dev.myfiles

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Выбор приложения для открытия файла и запоминание выбора («Всегда»). */
object OpenWith {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("files_prefs", Context.MODE_PRIVATE)
    private fun key(f: File) = "ow_" + f.extension.lowercase()

    fun mime(f: File): String =
        MimeTypeMap.getSingleton().getMimeTypeFromExtension(f.extension.lowercase()) ?: "*/*"

    fun viewIntent(ctx: Context, f: File): Intent =
        Intent(Intent.ACTION_VIEW)
            .setDataAndType(FileOps.uriFor(ctx, f), mime(f))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

    fun saved(ctx: Context, f: File): String? = prefs(ctx).getString(key(f), null)

    fun forget(ctx: Context, f: File) { prefs(ctx).edit().remove(key(f)).apply() }

    fun remember(ctx: Context, f: File, value: String) { prefs(ctx).edit().putString(key(f), value).apply() }

    /** Сброс всех запомненных выборов. */
    fun forgetAll(ctx: Context) {
        val p = prefs(ctx)
        val e = p.edit()
        p.all.keys.filter { it.startsWith("ow_") }.forEach { e.remove(it) }
        e.apply()
    }

    /** Запускает запомненное приложение; false — выбора нет или приложение исчезло. */
    fun launchSaved(ctx: Context, f: File): Boolean {
        val s = saved(ctx, f) ?: return false
        if (s == "builtin") return false
        val cn = ComponentName.unflattenFromString(s) ?: return false
        return try {
            ctx.startActivity(viewIntent(ctx, f).setComponent(cn).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (e: Exception) {
            forget(ctx, f)
            false
        }
    }
}

private class Choice(val label: String, val icon: ImageBitmap?, val component: ComponentName?)

/**
 * «Открыть с помощью»: список приложений с переключателями и кнопки «Только сейчас» / «Всегда».
 * [builtIn] — запуск встроенного просмотрщика, если он есть для этого типа.
 */
@Composable
fun OpenWithDialog(file: File, builtIn: (() -> Unit)?, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val choices by produceState<List<Choice>>(emptyList(), file.path) {
        value = withContext(Dispatchers.IO) {
            val pm = ctx.packageManager
            val list = ArrayList<Choice>()
            if (builtIn != null) {
                val own = runCatching { pm.getApplicationIcon(ctx.packageName).toBitmap(96, 96).asImageBitmap() }.getOrNull()
                list += Choice("Встроенный просмотр", own, null)
            }
            val found = pm.queryIntentActivities(OpenWith.viewIntent(ctx, file), PackageManager.MATCH_DEFAULT_ONLY)
                .filter { it.activityInfo.packageName != ctx.packageName }
                .map {
                    Choice(
                        it.loadLabel(pm).toString(),
                        runCatching { it.loadIcon(pm).toBitmap(96, 96).asImageBitmap() }.getOrNull(),
                        ComponentName(it.activityInfo.packageName, it.activityInfo.name),
                    )
                }
                .distinctBy { it.component }
                .sortedBy { it.label.lowercase() }
            list += found
            list
        }
    }
    var selected by remember { mutableIntStateOf(0) }

    fun go(always: Boolean) {
        val c = choices.getOrNull(selected)
        if (c == null) { onDismiss(); return }
        if (c.component == null) {
            if (always) OpenWith.remember(ctx, file, "builtin")
            builtIn?.invoke()
        } else {
            if (always) OpenWith.remember(ctx, file, c.component.flattenToString())
            try {
                ctx.startActivity(OpenWith.viewIntent(ctx, file).setComponent(c.component).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (e: Exception) {
                Toast.makeText(ctx, "Не удалось открыть в этом приложении", Toast.LENGTH_SHORT).show()
            }
        }
        onDismiss()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Открыть с помощью") },
        text = {
            if (choices.isEmpty()) {
                Text("Нет приложения для открытия этого файла", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                LazyColumn(Modifier.heightIn(max = 460.dp)) {
                    itemsIndexed(choices) { i, c ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                                .clickable { selected = i }.padding(vertical = 8.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (c.icon != null) {
                                Image(c.icon, null, Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)))
                            } else {
                                Spacer(Modifier.size(44.dp))
                            }
                            Spacer(Modifier.width(16.dp))
                            Text(
                                c.label, style = MaterialTheme.typography.bodyLarge,
                                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                            )
                            RadioButton(selected = i == selected, onClick = { selected = i })
                        }
                    }
                }
            }
        },
        dismissButton = { TextButton(onClick = { go(false) }, enabled = choices.isNotEmpty()) { Text("Только сейчас") } },
        confirmButton = { TextButton(onClick = { go(true) }, enabled = choices.isNotEmpty()) { Text("Всегда") } },
    )
}
