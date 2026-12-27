package com.taoawa.softwarebackground

import android.Manifest
import android.app.AlertDialog
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import dev.liquiddroid.compose.GlassButtonSize
import dev.liquiddroid.compose.GlassSettings
import dev.liquiddroid.compose.LiquidButton
import dev.liquiddroid.compose.LiquidDock
import dev.liquiddroid.compose.LiquidDockItem
import dev.liquiddroid.compose.LiquidDroidApp
import dev.liquiddroid.compose.LiquidListPage
import dev.liquiddroid.compose.LiquidPane
import dev.liquiddroid.compose.LiquidScaffold
import dev.liquiddroid.compose.LiquidSegments
import dev.liquiddroid.compose.LiquidSlider
import dev.liquiddroid.compose.LiquidSwitch
import dev.liquiddroid.liquid.ButtonStyle
import dev.liquiddroid.liquid.GlassAppearance
import io.github.neoruaa.glasmio.icons.SfSymbol
import rikka.shizuku.Shizuku

private enum class Page { Apps, Quick, About }

private val Ok = Color(0xFF6DDCAE)
private val Bad = Color(0xFFFF8F94)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        NotificationHelper.ensureChannel(this)
        setContent { SoftwareBackground() }
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    private fun openShizuku() {
        try {
            val launch = packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")
            if (launch != null) {
                startActivity(launch)
                return
            }
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/download/")))
        } catch (_: Exception) {
            toast("无法打开 Shizuku 页面")
        }
    }

    private fun openWebsite() {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://in.taoawa.me")))
        } catch (_: Exception) {
            toast("没有可用的浏览器打开网站")
        }
    }

    private fun addQuickSettingsTile() {
        if (Build.VERSION.SDK_INT >= 34) {
            try {
                val manager = getSystemService(StatusBarManager::class.java)
                    ?: throw IllegalStateException("System tile API unavailable")
                manager.requestAddTileService(
                    ComponentName(this, CleanupTileService::class.java),
                    getString(R.string.tile_label),
                    Icon.createWithResource(this, R.drawable.ic_tile_clean),
                    mainExecutor,
                ) { toast("已向系统请求添加磁贴；请在系统提示中确认") }
            } catch (_: RuntimeException) {
                toast("无法弹出磁贴添加提示，请从通知栏编辑快速设置并手动添加“清理后台”")
            }
        } else {
            AlertDialog.Builder(this)
                .setTitle("添加快速设置磁贴")
                .setMessage("下拉打开系统通知栏，点编辑按钮，在可用磁贴中找到“清理后台”并拖入快捷区域。")
                .setPositiveButton("知道了", null)
                .show()
        }
    }

    @Composable
    private fun SoftwareBackground() {
        var page by rememberSaveable { mutableStateOf(Page.Apps) }
        var filter by rememberSaveable { mutableStateOf("all") }
        var query by rememberSaveable { mutableStateOf("") }
        var showSearch by rememberSaveable { mutableStateOf(false) }
        var diffusion by rememberSaveable { mutableFloatStateOf(0.55f) }
        var haptics by rememberSaveable { mutableStateOf(true) }
        var connectedTick by remember { mutableIntStateOf(0) }
        var entries by remember { mutableStateOf<List<BackgroundApps.Entry>>(emptyList()) }
        var error by remember { mutableStateOf<String?>(null) }
        var loading by remember { mutableStateOf(false) }
        var busy by remember { mutableStateOf(false) }
        var notif by rememberSaveable { mutableStateOf(false) }

        val notifPermission = rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission(),
        ) { granted ->
            if (granted && NotificationHelper.showShortcut(this)) {
                notif = true
                toast("通知栏快捷清理已开启")
            } else if (!granted) {
                notif = false
                toast("未开启通知权限；仍可添加快速设置磁贴")
            } else {
                notif = false
                toast("无法创建通知栏快捷操作")
            }
        }

        fun refresh() {
            if (loading) return
            loading = true
            error = null
            BackgroundApps.load(this) { loaded, failure ->
                loading = false
                entries = loaded
                error = failure?.trim()?.takeIf { it.isNotEmpty() }
            }
        }

        fun clearOne(entry: BackgroundApps.Entry) {
            if (busy) return
            busy = true
            BackgroundApps.clearOne(this, entry) { result ->
                busy = false
                toast(if (result.ok) "已结束「${entry.label}」" else nonempty(result.error, result.stderr, "清理失败"))
                refresh()
            }
        }

        fun clearAll() {
            if (busy || entries.isEmpty()) return
            busy = true
            BackgroundApps.clearAll(this) { result ->
                busy = false
                toast(
                    if (result.ok) firstLine(result.stdout)
                    else nonempty(result.error, result.stderr, "请检查 Shizuku 是否正在运行并已授权"),
                )
                refresh()
            }
        }

        DisposableEffect(this) {
            val received = Shizuku.OnBinderReceivedListener {
                connectedTick++
                if (ShizukuRunner.hasPermission()) refresh()
            }
            val dead = Shizuku.OnBinderDeadListener { connectedTick++ }
            val permission = Shizuku.OnRequestPermissionResultListener { code, result ->
                if (code == ShizukuRunner.PERMISSION_REQUEST_CODE) {
                    connectedTick++
                    if (result == PackageManager.PERMISSION_GRANTED) {
                        toast("Shizuku 已授权")
                        refresh()
                    } else {
                        toast("未授予 Shizuku 权限")
                    }
                }
            }
            Shizuku.addBinderReceivedListenerSticky(received)
            Shizuku.addBinderDeadListener(dead)
            Shizuku.addRequestPermissionResultListener(permission)
            onDispose {
                runCatching { Shizuku.removeBinderReceivedListener(received) }
                runCatching { Shizuku.removeBinderDeadListener(dead) }
                runCatching { Shizuku.removeRequestPermissionResultListener(permission) }
            }
        }

        LaunchedEffect(Unit) { refresh() }

        val available = remember(connectedTick) { ShizukuRunner.binderAvailable() }
        val permitted = remember(connectedTick) { ShizukuRunner.hasPermission() }
        val shown = entries.filter { entry ->
            val updated = isUpdatedSystem(entry.packageName)
            val kindOk = when (filter) {
                "user" -> !updated
                "updated" -> updated
                else -> true
            }
            kindOk && (query.isBlank() ||
                entry.label.contains(query, ignoreCase = true) ||
                entry.packageName.contains(query, ignoreCase = true))
        }

        LiquidDroidApp(
            settings = GlassSettings(
                appearance = GlassAppearance.Dark,
                haptics = haptics,
                refraction = true,
                diffusion = diffusion,
                adaptiveColor = true,
            ),
            strongHaptics = haptics,
            preserveMaterialTheme = false,
        ) {
            LiquidScaffold(
                modifier = Modifier.fillMaxSize(),
                bottomBar = {
                    LiquidDock(
                        items = listOf(
                            LiquidDockItem(Page.Apps, "后台", SfSymbol.SquareStack, selectedSymbol = SfSymbol.SquareStackFilled),
                            LiquidDockItem(Page.Quick, "快捷", SfSymbol.Gearshape),
                            LiquidDockItem(Page.About, "关于", SfSymbol.InfoCircle),
                        ),
                        selectedKey = page,
                        onSelected = { page = it },
                        onSearch = {
                            page = Page.Apps
                            showSearch = !showSearch
                        },
                        searchContentDescription = "搜索后台应用",
                    )
                },
            ) { insets ->
                when (page) {
                    Page.Apps -> LiquidListPage(
                        contentPadding = insets,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        item {
                            AppsHeader(
                                available = available,
                                permitted = permitted,
                                count = entries.size,
                                error = error,
                                loading = loading,
                                busy = busy,
                                canClear = entries.isNotEmpty(),
                                filter = filter,
                                showSearch = showSearch,
                                query = query,
                                onQuery = { query = it },
                                onFilter = { filter = it },
                                onGrant = { requestShizuku() },
                                onOpenShizuku = { openShizuku() },
                                onRefresh = { refresh() },
                                onClearAll = { clearAll() },
                            )
                        }
                        if (!loading && shown.isEmpty()) {
                            item {
                                Text(
                                    if (entries.isEmpty()) {
                                        error?.let { "请确认 Shizuku 正在运行且已授权，然后点“刷新后台列表”重试。" }
                                            ?: "当前没有检测到正在运行的后台用户应用。"
                                    } else {
                                        "没有符合筛选的应用。"
                                    },
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        items(shown, key = { it.packageName }) { entry ->
                            AppRow(entry, enabled = !busy && !loading) { clearOne(entry) }
                        }
                    }
                    Page.Quick -> QuickPage(
                        insets = insets,
                        available = available,
                        permitted = permitted,
                        notif = notif,
                        onNotif = { next ->
                            if (!next) {
                                val manager = getSystemService(android.app.NotificationManager::class.java)
                                manager?.cancel(NotificationHelper.NOTIFICATION_ID)
                                notif = false
                                toast("已关闭通知栏快捷操作")
                            } else if (Build.VERSION.SDK_INT >= 33 &&
                                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                            ) {
                                notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else if (NotificationHelper.showShortcut(this@MainActivity)) {
                                notif = true
                                toast("通知栏快捷清理已开启")
                            } else {
                                toast("无法创建通知栏快捷操作")
                            }
                        },
                        onTile = { addQuickSettingsTile() },
                        onGrant = { requestShizuku() },
                        onOpenShizuku = { openShizuku() },
                    )
                    Page.About -> AboutPage(
                        insets = insets,
                        diffusion = diffusion,
                        haptics = haptics,
                        onDiffusion = { diffusion = it },
                        onHaptics = { haptics = it },
                        onSite = { openWebsite() },
                    )
                }
            }
        }
    }

    private fun requestShizuku() {
        if (!ShizukuRunner.binderAvailable()) {
            toast("请先打开 Shizuku 并启动服务")
            return
        }
        if (ShizukuRunner.hasPermission()) {
            toast("Shizuku 已有权限")
            return
        }
        ShizukuRunner.requestPermission()
    }

    private fun isUpdatedSystem(packageName: String): Boolean {
        return try {
            val info = packageManager.getApplicationInfo(packageName, 0)
            info.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP != 0
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }

    @Composable
    private fun AppsHeader(
        available: Boolean,
        permitted: Boolean,
        count: Int,
        error: String?,
        loading: Boolean,
        busy: Boolean,
        canClear: Boolean,
        filter: String,
        showSearch: Boolean,
        query: String,
        onQuery: (String) -> Unit,
        onFilter: (String) -> Unit,
        onGrant: () -> Unit,
        onOpenShizuku: () -> Unit,
        onRefresh: () -> Unit,
        onClearAll: () -> Unit,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("SHIZUKU · 后台进程管理", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
            Text("软件后台", style = MaterialTheme.typography.headlineLarge)
            Text(
                "查看正在运行的用户应用，并按需结束进程。",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LiquidPane(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        if (available) "Shizuku：服务已连接" else "Shizuku：尚未启动或连接",
                        color = if (available) Ok else Bad,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        if (permitted) "权限：已授权，可读取后台进程并结束用户应用"
                        else "权限：未授权。请在 Shizuku 服务运行后点下方授权按钮。",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LiquidButton(
                            title = "请求授权",
                            onClick = onGrant,
                            enabled = available && !permitted,
                            modifier = Modifier.weight(1f),
                            size = GlassButtonSize.Medium,
                        )
                        LiquidButton(
                            title = "打开 Shizuku",
                            onClick = onOpenShizuku,
                            modifier = Modifier.weight(1f),
                            size = GlassButtonSize.Medium,
                        )
                    }
                }
            }
            Text(
                when {
                    loading -> "正在读取后台应用…"
                    error != null -> "暂时无法读取后台应用\n$error"
                    else -> "正在运行 $count 个用户应用"
                },
                color = if (error != null && !loading) Bad else MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                "仅结束用户安装的应用进程；不会清除应用数据或卸载应用。",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
            LiquidButton(
                title = "一键清理全部后台应用",
                onClick = onClearAll,
                enabled = canClear && !busy && !loading && permitted,
                loading = busy,
                style = ButtonStyle.Prominent,
                modifier = Modifier.fillMaxWidth(),
            )
            LiquidButton(
                title = "刷新后台列表",
                onClick = onRefresh,
                enabled = !loading && !busy,
                loading = loading,
                modifier = Modifier.fillMaxWidth(),
            )
            LiquidSegments(
                items = listOf("all" to "全部", "user" to "用户应用", "updated" to "系统更新"),
                selected = filter,
                onSelected = onFilter,
                modifier = Modifier.fillMaxWidth(),
                height = 40.dp,
            )
            if (showSearch) {
                LiquidPane(Modifier.fillMaxWidth()) {
                    BasicTextField(
                        value = query,
                        onValueChange = onQuery,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                        decorationBox = { inner ->
                            if (query.isEmpty()) {
                                Text("搜索应用或包名", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            inner()
                        },
                    )
                }
            }
        }
    }

    @Composable
    private fun AppRow(entry: BackgroundApps.Entry, enabled: Boolean, onClear: () -> Unit) {
        val bitmap = remember(entry.packageName) {
            entry.icon.toBitmap(128, 128).asImageBitmap()
        }
        LiquidPane(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    bitmap,
                    contentDescription = null,
                    modifier = Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)),
                )
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(entry.label, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                    Text(
                        entry.packageName,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                LiquidButton(
                    title = "清理",
                    onClick = onClear,
                    enabled = enabled,
                    size = GlassButtonSize.Small,
                )
            }
        }
    }

    @Composable
    private fun QuickPage(
        insets: androidx.compose.foundation.layout.PaddingValues,
        available: Boolean,
        permitted: Boolean,
        notif: Boolean,
        onNotif: (Boolean) -> Unit,
        onTile: () -> Unit,
        onGrant: () -> Unit,
        onOpenShizuku: () -> Unit,
    ) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(insets).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("快捷", style = MaterialTheme.typography.headlineLarge)
            Text(
                "通知栏可以留一颗清理按钮，快速设置可以加「清理后台」磁贴。",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LiquidPane(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f).padding(end = 12.dp)) {
                        Text("通知栏快捷操作", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "在通知栏快速结束正在运行的用户应用，不清除数据。",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    LiquidSwitch(
                        checked = notif,
                        onCheckedChange = onNotif,
                        modifier = Modifier,
                    )
                }
            }
            LiquidButton(title = "添加快速设置磁贴", onClick = onTile, modifier = Modifier.fillMaxWidth())
            LiquidPane(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (available) "Shizuku：服务已连接" else "Shizuku：尚未启动或连接",
                        color = if (available) Ok else Bad,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        if (permitted) "权限：已授权，可读取后台进程并结束用户应用"
                        else "权限：未授权。请在 Shizuku 服务运行后点下方授权按钮。",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    LiquidButton(
                        title = "请求 Shizuku 授权",
                        onClick = onGrant,
                        enabled = available && !permitted,
                        style = ButtonStyle.Prominent,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    LiquidButton(title = "打开 Shizuku", onClick = onOpenShizuku, modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }

    @Composable
    private fun AboutPage(
        insets: androidx.compose.foundation.layout.PaddingValues,
        diffusion: Float,
        haptics: Boolean,
        onDiffusion: (Float) -> Unit,
        onHaptics: (Boolean) -> Unit,
        onSite: () -> Unit,
    ) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(insets).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("关于", style = MaterialTheme.typography.headlineLarge)
            Text("软件后台 1.1.0", style = MaterialTheme.typography.titleMedium)
            Text(
                "清理使用 Shizuku UserService，以 Shell 权限调用 am force-stop。只处理正在运行的用户应用和用户更新过的系统应用，并排除自己。不会清除数据或卸载。需要 Android 12 或更新版本，以及 arm64 设备。",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LiquidPane(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("玻璃扩散", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "这块滑杆来自 LiquidDroid，会改变整页液态玻璃的扩散。",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    LiquidSlider(value = diffusion, onValueChange = onDiffusion, valueRange = 0f..1f)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("触感", modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        LiquidSwitch(checked = haptics, onCheckedChange = onHaptics)
                    }
                }
            }
            LiquidButton(title = "打开 in.taoawa.me", onClick = onSite, modifier = Modifier.fillMaxWidth())
        }
    }
}

private fun firstLine(value: String?): String {
    if (value.isNullOrBlank()) return "清理完成"
    return value.lineSequence().first().trim().ifEmpty { "清理完成" }
}

private fun nonempty(first: String?, second: String?, fallback: String): String {
    if (!first.isNullOrBlank()) return first.trim()
    if (!second.isNullOrBlank()) return second.trim()
    return fallback
}
