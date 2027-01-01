package dev.myfiles

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewmodel.compose.viewModel

class MainActivity : ComponentActivity() {
    private val vm: ExplorerViewModel by viewModels()

    /** Вернуть выбранные файлы приложению, которое запросило выбор. */
    fun finishPick(files: List<java.io.File>) {
        if (files.isEmpty()) return
        setResult(RESULT_OK, PickRequest.resultIntent(this, files, vm.pick?.persistable == true))
        finish()
    }

    /** Вернуть выбранную папку (ACTION_OPEN_DOCUMENT_TREE). */
    fun finishTree(dir: java.io.File) {
        setResult(RESULT_OK, PickRequest.treeResult(this, dir))
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        edgeToEdgeDark()
        super.onCreate(savedInstanceState)
        vm.pick = PickRequest.from(intent)
        setContent {
            FilesTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    ExplorerApp()
                }
            }
        }
    }
}

private fun hasStorageAccess(context: Context): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        Environment.isExternalStorageManager()
    } else {
        listOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE).all {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
    }

@Composable
fun ExplorerApp() {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(hasStorageAccess(context)) }

    // Возвращаемся из настроек / диалога разрешения — перепроверяем доступ
    LifecycleResumeEffect(Unit) {
        granted = hasStorageAccess(context)
        onPauseOrDispose { }
    }

    if (granted) {
        val vm: ExplorerViewModel = viewModel()
        LaunchedEffect(Unit) {
            Albums.attach(context.applicationContext)
            vm.releaseOldTrash()
        }
        BackHandler(enabled = vm.route != Route.Home || vm.selected.isNotEmpty()) { vm.back() }
        var miniShown by remember { mutableStateOf(false) }
        val wide = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 600
        val dock = !wide && vm.route == Route.Home      // телефон: панель вкладок плавает поверх страницы
        val sidebar = wide && vm.sidebarOpen            // планшет: боковое меню на всех экранах
        LaunchedEffect(sidebar) { if (sidebar) miniShown = false }
        // выбор нескольких файлов для другого приложения: панель видна на всех экранах, пока что-то отмечено
        val picking = vm.pick?.multiple == true && vm.selected.isNotEmpty()
        Row(Modifier.fillMaxSize()) {
            AnimatedVisibility(visible = sidebar, enter = expandHorizontally(spring(0.9f, 400f)), exit = shrinkHorizontally(tween(200))) {
                SideMenu(vm) { MiniPlayerHost(Modifier, MiniStyle.CARD) }
            }
            Box(Modifier.weight(1f).fillMaxHeight()) {
                val density = LocalDensity.current
                var bottomH by remember { mutableStateOf(0.dp) }
                Box(
                    Modifier.fillMaxSize()
                        // на главной телефона страница уходит под панель, на остальных экранах заканчивается над ней
                        .then(if (dock) Modifier else Modifier.padding(bottom = bottomH))
                        // на телефоне отступ под системную навигацию уже даёт нижний блок
                        .then(if (miniShown || !wide || picking) Modifier.consumeWindowInsets(WindowInsets.navigationBars) else Modifier),
                ) {
                    when (val r = vm.route) {
                        Route.Home -> HomeScreen(vm, wide, bottomPad = if (dock) bottomH else 0.dp)
                        Route.Files -> ExplorerScreen(vm)
                        Route.Apps -> AppsScreen(vm)
                        Route.Clean -> CleanScreen(vm)
                        is Route.Library ->
                            if (r.kind == LibKind.AUDIO && !r.folders && vm.pick == null) MusicScreen(vm) else LibraryScreen(vm, r.kind)
                    }
                }
                val page = MaterialTheme.colorScheme.background
                Column(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                        .onSizeChanged { bottomH = with(density) { it.height.toDp() } }
                        .then(
                            if (dock) Modifier.background(Brush.verticalGradient(0f to Color.Transparent, 0.35f to page.copy(alpha = 0.9f), 1f to page))
                            else Modifier
                        ),
                ) {
                    if (picking) {
                        PickBar(
                            vm,
                            Modifier.then(if (wide && !miniShown) Modifier.navigationBarsPadding() else Modifier),
                        ) { (context as? MainActivity)?.finishPick(vm.selectedFiles()) }
                    }
                    if (!wide) {
                        Column(
                            Modifier.fillMaxWidth().navigationBarsPadding()
                                .then(if (dock) Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 10.dp) else Modifier),
                        ) {
                            MiniPlayerHost(Modifier, if (dock) MiniStyle.FLOATING else MiniStyle.BAR, onShown = { miniShown = it })
                            // при выделении «Недавних» место вкладок занимает панель действий
                            if (dock && (vm.pick != null || vm.selected.isEmpty())) HomeTabBar(vm, Modifier.padding(top = if (miniShown) 8.dp else 0.dp))
                        }
                    } else if (!sidebar) {
                        MiniPlayerHost(Modifier.navigationBarsPadding(), MiniStyle.BAR, onShown = { miniShown = it })
                    }
                }
                if (wide && !sidebar) SideMenuHandle(vm, Modifier.align(Alignment.CenterStart))
            }
        }
    } else {
        PermissionScreen()
    }
}

@Composable
private fun PermissionScreen() {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }

    Column(
        modifier = Modifier.fillMaxSize().systemBarsPadding().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            Icons.Rounded.FolderOpen,
            contentDescription = null,
            modifier = Modifier.size(72.dp),
            tint = MaterialTheme.colorScheme.secondary,
        )
        Spacer(Modifier.height(20.dp))
        Text("Нужен доступ к файлам", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text(
            "Чтобы показывать и менять файлы на устройстве, приложению нужно разрешение на доступ ко всем файлам. Интернет приложение не использует.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val specific = Intent(
                    Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:${context.packageName}"),
                )
                try {
                    context.startActivity(specific)
                } catch (e: Exception) {
                    context.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                }
            } else {
                launcher.launch(
                    arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
                )
            }
        }) { Text("Выдать доступ") }
    }
}
