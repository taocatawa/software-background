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
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.zIndex
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.graphics.TransformOrigin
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

private val Ok = Color(0xFF8EE0C2)
private val Bad = Color(0xFFFFB4B4)
private val Ink = Color.White.copy(alpha = 0.94f)
private val InkSecondary = Color(0xA3EBEBF5)
private val EaseOut = CubicBezierEasing(0f, 0f, 0.58f, 1f)
private val EaseIn = CubicBezierEasing(0.42f, 0f, 1f, 1f)
private val ExpoOut = Easing { t -> if (t >= 1f) 1f else 1f - 2f.pow(-10f * t) }

class MainActivity : ComponentActivity() {
    private var toastToken by mutableIntStateOf(0)
    private var toastText by mutableStateOf("")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        NotificationHelper.ensureChannel(this)
        setContent { SoftwareBackground() }
    }

    private fun toast(message: String) {
        runOnUiThread {
            toastToken += 1
            toastText = message
        }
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
            toast("无法打开 Shizuku")
        }
    }

    private fun openWebsite() {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://in.taoawa.me")))
        } catch (_: Exception) {
            toast("没有可用的浏览器")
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
                ) { toast("已请求添加磁贴") }
            } catch (_: RuntimeException) {
                toast("请在快速设置里手动添加")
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
        var diffusion by rememberSaveable { mutableFloatStateOf(0.32f) }
        var haptics by rememberSaveable { mutableStateOf(true) }
        var connectedTick by remember { mutableIntStateOf(0) }
        var entries by remember { mutableStateOf<List<BackgroundApps.Entry>>(emptyList()) }
        var error by remember { mutableStateOf<String?>(null) }
        var loading by remember { mutableStateOf(false) }
        var busy by remember { mutableStateOf(false) }
        var dismissing by remember { mutableStateOf(false) }
        var peeling by remember { mutableStateOf(setOf<String>()) }
        var introduced by remember { mutableStateOf(setOf<String>()) }
        var refreshGen by remember { mutableIntStateOf(0) }
        var notif by rememberSaveable { mutableStateOf(false) }

        val notifPermission = rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission(),
        ) { granted ->
            if (granted && NotificationHelper.showShortcut(this)) {
                notif = true
                toast("通知栏快捷已开启")
            } else if (!granted) {
                notif = false
                toast("未开启通知权限")
            } else {
                notif = false
                toast("无法创建通知")
            }
        }

        fun refresh() {
            val generation = refreshGen + 1
            refreshGen = generation
            loading = true
            error = null
            val previous = entries
            BackgroundApps.load(this) { loaded, failure ->
                if (generation != refreshGen) return@load
                loading = false
                val message = failure?.trim()?.takeIf { it.isNotEmpty() }
                if (message != null && loaded.isEmpty() && previous.isNotEmpty()) {
                    entries = previous
                    error = message
                } else {
                    entries = loaded
                    error = message
                }
            }
        }

        fun clearOne(entry: BackgroundApps.Entry) {
            if (busy || dismissing || entry.packageName in peeling) return
            busy = true
            BackgroundApps.clearOne(this, entry) { result ->
                busy = false
                if (result.ok) {
                    toast("已结束「${entry.label}」")
                    peeling = peeling + entry.packageName
                } else {
                    toast(shortStatus(nonempty(result.error, result.stderr, "清理失败")))
                }
            }
        }

        fun clearAll() {
            if (busy || dismissing || entries.isEmpty()) return
            busy = true
            BackgroundApps.clearAll(this) { result ->
                busy = false
                if (result.ok) {
                    toast(shortStatus(firstLine(result.stdout)))
                    dismissing = true
                } else {
                    toast(shortStatus(nonempty(result.error, result.stderr, "清理失败")))
                }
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
                        toast("未授予权限")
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
        LaunchedEffect(dismissing) {
            if (!dismissing) return@LaunchedEffect
            delay(170)
            entries = emptyList()
            dismissing = false
            refresh()
        }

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
                Box(Modifier.fillMaxSize().padding(insets)) {
                    AnimatedContent(
                        targetState = page,
                        modifier = Modifier.fillMaxSize(),
                        transitionSpec = {
                            (fadeIn(tween(240, easing = EaseOut)) +
                                slideInVertically(tween(240, easing = EaseOut)) { 18 }) togetherWith
                                fadeOut(tween(150, easing = EaseIn))
                        },
                        label = "page",
                    ) { current ->
                        when (current) {
                            Page.Apps -> LiquidListPage(
                                contentPadding = PaddingValues(bottom = 12.dp),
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
                                        canClear = entries.isNotEmpty() && !dismissing,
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
                                if (loading && entries.isEmpty() && error == null) {
                                    items(4, key = { "skeleton-$it" }) { SkeletonRow() }
                                } else if (!loading && shown.isEmpty()) {
                                    item {
                                        if (entries.isEmpty()) {
                                            EmptyApps(
                                                title = if (error == null) "没有正在运行的用户应用" else "暂时无法读取后台",
                                                body = error
                                                    ?: "点刷新再查一次。这里只列出用户应用，不显示系统服务。",
                                            )
                                        } else {
                                            FilterEmpty { filter = "all"; query = "" }
                                        }
                                    }
                                }
                                itemsIndexed(shown, key = { _, entry -> entry.packageName }) { index, entry ->
                                    AppRow(
                                        entry = entry,
                                        index = index,
                                        enabled = !busy && !loading && !dismissing,
                                        peeling = entry.packageName in peeling,
                                        fadingOut = dismissing,
                                        fresh = entry.packageName !in introduced,
                                        onIntroduced = { introduced = introduced + entry.packageName },
                                        onPeeled = {
                                            if (entry.packageName in peeling) {
                                                peeling = peeling - entry.packageName
                                                entries = entries.filterNot { it.packageName == entry.packageName }
                                            }
                                        },
                                        onClear = { clearOne(entry) },
                                    )
                                }
                            }
                            Page.Quick -> QuickPage(
                                available = available,
                                permitted = permitted,
                                notif = notif,
                                onNotif = { next ->
                                    if (!next) {
                                        val manager = getSystemService(android.app.NotificationManager::class.java)
                                        manager?.cancel(NotificationHelper.NOTIFICATION_ID)
                                        notif = false
                                        toast("已关闭通知栏快捷")
                                    } else if (Build.VERSION.SDK_INT >= 33 &&
                                        checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                                    ) {
                                        notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else if (NotificationHelper.showShortcut(this@MainActivity)) {
                                        notif = true
                                        toast("通知栏快捷已开启")
                                    } else {
                                        toast("无法创建通知")
                                    }
                                },
                                onTile = { addQuickSettingsTile() },
                                onGrant = { requestShizuku() },
                                onOpenShizuku = { openShizuku() },
                            )
                            Page.About -> AboutPage(
                                diffusion = diffusion,
                                haptics = haptics,
                                onDiffusion = { diffusion = it },
                                onHaptics = { haptics = it },
                                onSite = { openWebsite() },
                            )
                        }
                    }
                    StatusToast(
                        token = toastToken,
                        text = toastText,
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = 12.dp).zIndex(2f),
                        onDone = { token ->
                            if (token == toastToken) toastText = ""
                        },
                    )
                }
            }
        }
    }

    private fun requestShizuku() {
        if (!ShizukuRunner.binderAvailable()) {
            toast("请先启动 Shizuku")
            return
        }
        if (ShizukuRunner.hasPermission()) {
            toast("已有 Shizuku 权限")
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
        val animatedCount by animateIntAsState(
            targetValue = count,
            animationSpec = tween(durationMillis = 1200, easing = ExpoOut),
            label = "runningCount",
        )
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("SHIZUKU · 后台进程管理", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
            Text("软件后台", color = Ink, style = MaterialTheme.typography.headlineLarge)
            Text(
                "查看正在运行的用户应用，并按需结束进程。",
                color = InkSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            LiquidPane(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (available) "Shizuku 已连接" else "Shizuku 未连接",
                        color = if (available) Ok else Bad,
                        maxLines = 1,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        if (permitted) "已授权，可以结束用户应用" else "未授权。先启动 Shizuku，再点请求授权。",
                        color = InkSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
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
                    loading && count == 0 -> "正在读取后台应用"
                    error != null && count == 0 -> "暂时无法读取后台应用"
                    else -> "正在运行 $animatedCount 个用户应用"
                },
                color = if (error != null && count == 0 && !loading) Bad else Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
            )
            Text(
                if (!error.isNullOrBlank()) error else "只结束进程，不清除数据，也不卸载。",
                color = if (!error.isNullOrBlank()) Bad else InkSecondary,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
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
            AnimatedVisibility(
                visible = showSearch,
                enter = expandVertically(tween(220, easing = EaseOut)) + fadeIn(tween(180, easing = EaseOut)),
                exit = shrinkVertically(tween(150, easing = EaseIn)) + fadeOut(tween(120, easing = EaseIn)),
            ) {
                LiquidPane(Modifier.fillMaxWidth()) {
                    BasicTextField(
                        value = query,
                        onValueChange = onQuery,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            color = Ink,
                            fontFeatureSettings = "tnum",
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                        decorationBox = { inner ->
                            if (query.isEmpty()) {
                                Text("搜索应用或包名", color = InkSecondary, maxLines = 1)
                            }
                            inner()
                        },
                    )
                }
            }
        }
    }

    @Composable
    private fun AppRow(
        entry: BackgroundApps.Entry,
        index: Int,
        enabled: Boolean,
        peeling: Boolean,
        fadingOut: Boolean,
        fresh: Boolean,
        onIntroduced: () -> Unit,
        onPeeled: () -> Unit,
        onClear: () -> Unit,
    ) {
        val bitmap = remember(entry.packageName) {
            entry.icon.toBitmap(128, 128).asImageBitmap()
        }
        val appear = remember { Animatable(0f) }
        val peel = remember { Animatable(0f) }
        val fade by animateFloatAsState(
            targetValue = if (fadingOut) 1f else 0f,
            animationSpec = tween(durationMillis = 160, easing = EaseIn),
            label = "rowFade",
        )
        LaunchedEffect(entry.packageName) {
            if (!fresh) {
                appear.snapTo(1f)
                return@LaunchedEffect
            }
            onIntroduced()
            delay((index.coerceAtMost(6) * 40).toLong())
            appear.animateTo(1f, tween(durationMillis = 200, easing = EaseOut))
        }
        LaunchedEffect(peeling) {
            if (!peeling) return@LaunchedEffect
            peel.animateTo(1f, tween(durationMillis = 180, easing = EaseIn))
            onPeeled()
        }
        val motion = Modifier.layout { measurable, constraints ->
            val placeable = measurable.measure(constraints)
            val left = (placeable.height * (1f - peel.value)).roundToInt()
            layout(placeable.width, left) { placeable.place(0, 0) }
        }.graphicsLayer {
            val shown = appear.value * (1f - peel.value) * (1f - fade)
            alpha = shown
            translationY = (1f - appear.value) * 6.dp.toPx() - peel.value * 8.dp.toPx()
            translationX = peel.value * 18.dp.toPx()
            rotationZ = -3.2f * peel.value
            scaleX = 1f - 0.04f * peel.value
            scaleY = (0.96f + 0.04f * appear.value) * (1f - 0.04f * peel.value)
            transformOrigin = TransformOrigin(0.92f, 0.15f)
        }
        LiquidPane(
            motion
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    bitmap,
                    contentDescription = null,
                    modifier = Modifier.size(48.dp).clip(RoundedCornerShape(16.dp)),
                )
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(
                        entry.label,
                        color = Ink,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        entry.packageName,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = InkSecondary,
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    )
                }
                LiquidButton(
                    title = "清理",
                    onClick = onClear,
                    enabled = enabled && !peeling,
                    size = GlassButtonSize.Small,
                )
            }
        }
    }

    @Composable
    private fun QuickPage(
        available: Boolean,
        permitted: Boolean,
        notif: Boolean,
        onNotif: (Boolean) -> Unit,
        onTile: () -> Unit,
        onGrant: () -> Unit,
        onOpenShizuku: () -> Unit,
    ) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("快捷", color = Ink, style = MaterialTheme.typography.headlineLarge)
            Text(
                "通知栏可以留一颗清理按钮，快速设置可以加「清理后台」磁贴。",
                color = InkSecondary,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            LiquidPane(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f).padding(end = 12.dp)) {
                        Text("通知栏快捷操作", color = Ink, maxLines = 1, style = MaterialTheme.typography.titleMedium)
                        Text(
                            "在通知栏结束正在运行的用户应用，不清除数据。",
                            color = InkSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    LiquidSwitch(checked = notif, onCheckedChange = onNotif)
                }
            }
            LiquidButton(title = "添加快速设置磁贴", onClick = onTile, modifier = Modifier.fillMaxWidth())
            LiquidPane(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (available) "Shizuku 已连接" else "Shizuku 未连接",
                        color = if (available) Ok else Bad,
                        maxLines = 1,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        if (permitted) "已授权，可以结束用户应用" else "未授权。先启动 Shizuku，再点请求授权。",
                        color = InkSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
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
        diffusion: Float,
        haptics: Boolean,
        onDiffusion: (Float) -> Unit,
        onHaptics: (Boolean) -> Unit,
        onSite: () -> Unit,
    ) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("关于", color = Ink, style = MaterialTheme.typography.headlineLarge)
            Text(
                "软件后台 1.1.2",
                color = Ink,
                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
            )
            Text(
                "清理使用 Shizuku，只对正在运行的用户应用执行 force-stop。不清除数据，也不卸载。需要 Android 12 或更新版本，以及 arm64 设备。",
                color = InkSecondary,
            )
            LiquidPane(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("玻璃扩散", color = Ink, style = MaterialTheme.typography.titleMedium)
                    Text(
                        "偏低时玻璃更薄，背后的颜色更清楚；偏高会变雾。",
                        color = InkSecondary,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    LiquidSlider(value = diffusion, onValueChange = onDiffusion, valueRange = 0f..1f)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("触感", modifier = Modifier.weight(1f), color = Ink, style = MaterialTheme.typography.titleMedium)
                        LiquidSwitch(checked = haptics, onCheckedChange = onHaptics)
                    }
                }
            }
            LiquidButton(title = "打开 in.taoawa.me", onClick = onSite, modifier = Modifier.fillMaxWidth())
        }
    }
}

private fun shortStatus(value: String): String {
    val line = value.lineSequence().first().trim().ifEmpty { "清理完成" }
    return if (line.length <= 42) line else line.take(41) + "…"
}

@Composable
private fun StatusToast(token: Int, text: String, modifier: Modifier, onDone: (Int) -> Unit) {
    LaunchedEffect(token, text) {
        if (text.isEmpty()) return@LaunchedEffect
        delay(3500)
        onDone(token)
    }
    var held by remember { mutableStateOf("") }
    if (text.isNotEmpty()) held = text
    AnimatedVisibility(
        visible = text.isNotEmpty(),
        modifier = modifier,
        enter = fadeIn(tween(180, easing = EaseOut)) + slideInVertically(tween(180, easing = EaseOut)) { -it / 2 },
        exit = fadeOut(tween(140, easing = EaseIn)),
    ) {
        LiquidPane {
            Text(
                if (text.isNotEmpty()) text else held,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                color = Ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun EmptyApps(title: String, body: String) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier.size(48.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(16.dp).clip(CircleShape).background(InkSecondary))
        }
        Text(title, color = Ink, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
        Text(body, color = InkSecondary, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun FilterEmpty(onReset: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "没有符合筛选的应用",
            modifier = Modifier.weight(1f),
            color = InkSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        LiquidButton(title = "显示全部", onClick = onReset, size = GlassButtonSize.Small)
    }
}

@Composable
private fun SkeletonRow() {
    val band by rememberInfiniteTransition(label = "skeleton").animateFloat(
        initialValue = 0.28f,
        targetValue = 0.62f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 1200), RepeatMode.Reverse),
        label = "band",
    )
    LiquidPane(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).graphicsLayer { alpha = band }) {
        Row(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.10f)))
            Column(Modifier.weight(1f).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.height(16.dp).width(120.dp).clip(RoundedCornerShape(4.dp)).background(Color.White.copy(alpha = 0.12f)))
                Box(Modifier.height(12.dp).width(180.dp).clip(RoundedCornerShape(4.dp)).background(Color.White.copy(alpha = 0.08f)))
            }
            Box(Modifier.height(32.dp).width(64.dp).clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.10f)))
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
