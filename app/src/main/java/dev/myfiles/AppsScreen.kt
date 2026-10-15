package dev.myfiles

import android.content.Intent
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.os.Environment
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private class AppEntry(
    val pkg: String,
    val label: String,
    val size: Long,
    val user: Boolean,
    val icon: ImageBitmap?,
    val apk: String,
)

/** Раздел «Программы»: список установленных приложений и действия над ними. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppsScreen(vm: ExplorerViewModel) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var apps by remember { mutableStateOf<List<AppEntry>?>(null) }
    var tab by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf<String?>(null) }
    var picked by remember { mutableStateOf<AppEntry?>(null) }
    val focus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        apps = withContext(Dispatchers.IO) {
            val pm = ctx.packageManager
            pm.getInstalledApplications(0).map { ai ->
                val system = ai.flags and ApplicationInfo.FLAG_SYSTEM != 0 &&
                    ai.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP == 0
                AppEntry(
                    pkg = ai.packageName,
                    label = pm.getApplicationLabel(ai).toString(),
                    size = runCatching { File(ai.sourceDir).length() }.getOrDefault(0L),
                    user = !system,
                    icon = runCatching { pm.getApplicationIcon(ai).toBitmap(96, 96).asImageBitmap() }.getOrNull(),
                    apk = ai.sourceDir,
                )
            }.sortedBy { it.label.lowercase() }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        if (query == null) {
                            Text("Программы")
                        } else {
                            TextField(
                                value = query ?: "",
                                onValueChange = { query = it },
                                singleLine = true,
                                placeholder = { Text("Поиск программ") },
                                colors = TextFieldDefaults.colors(
                                    focusedContainerColor = Color.Transparent,
                                    unfocusedContainerColor = Color.Transparent,
                                    focusedIndicatorColor = Color.Transparent,
                                    unfocusedIndicatorColor = Color.Transparent,
                                ),
                                modifier = Modifier.fillMaxWidth().focusRequester(focus),
                            )
                            LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = { if (query != null) query = null else vm.back() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                        }
                    },
                    actions = {
                        if (query == null) {
                            IconButton(onClick = { query = "" }) { Icon(Icons.Default.Search, contentDescription = "Поиск") }
                        } else {
                            IconButton(onClick = { query = "" }) { Icon(Icons.Default.Close, contentDescription = "Очистить") }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                )
                TabRow(selectedTabIndex = tab, containerColor = Color.Transparent) {
                    Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("ЗАГРУЖЕННЫЕ") })
                    Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("ВСЕ") })
                }
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            val all = apps
            if (all == null) {
                CircularProgressIndicator(Modifier.align(Alignment.Center))
            } else {
                val q = query?.trim().orEmpty()
                val list = all.filter { (tab == 1 || it.user) && (q.isEmpty() || it.label.contains(q, true) || it.pkg.contains(q, true)) }
                LazyColumn {
                    items(list, key = { it.pkg }) { app ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { picked = app }
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (app.icon != null) {
                                Image(app.icon, null, Modifier.size(46.dp).clip(RoundedCornerShape(12.dp)))
                            } else {
                                Spacer(Modifier.size(46.dp))
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(app.label, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${formatSize(app.size)} · ${app.pkg}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    picked?.let { app ->
        val launch = ctx.packageManager.getLaunchIntentForPackage(app.pkg)
        AlertDialog(
            onDismissRequest = { picked = null },
            title = { Text(app.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column {
                    Text(app.pkg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.size(8.dp))
                    if (launch != null) {
                        TextButton(onClick = {
                            picked = null
                            runCatching { ctx.startActivity(launch) }
                        }) { Text("Открыть") }
                    }
                    TextButton(onClick = {
                        picked = null
                        ctx.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${app.pkg}"))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }) { Text("Сведения") }
                    TextButton(onClick = {
                        picked = null
                        scope.launch {
                            val msg = withContext(Dispatchers.IO) {
                                runCatching {
                                    val dir = File(
                                        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                                        "APK",
                                    ).apply { mkdirs() }
                                    val safe = app.label.replace(Regex("[^\\p{L}\\p{N}._ -]"), "_")
                                    val out = FileOps.uniqueTarget(dir, "$safe-${app.pkg}.apk")
                                    File(app.apk).copyTo(out)
                                    "Сохранено: Download/APK/${out.name}"
                                }.getOrElse { "Ошибка: ${it.message}" }
                            }
                            Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
                        }
                    }) { Text("Сохранить APK") }
                    if (app.user) {
                        TextButton(onClick = {
                            picked = null
                            ctx.startActivity(
                                Intent(Intent.ACTION_DELETE, Uri.parse("package:${app.pkg}"))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }) { Text("Удалить") }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { picked = null }) { Text("Закрыть") } },
        )
    }
}
