package com.sarklam.abtv

import com.sarklam.abtv.network.*

import android.graphics.Bitmap
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.key.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.*
import coil.imageLoader

@Composable fun InfoDialog(title: String, text: String, close: () -> Unit) {
    Dialog(onDismissRequest = close) {
        val focus = remember { FocusRequester() }
        val scroll = rememberScrollState()
        val scope = rememberCoroutineScope()
        Column(Modifier.background(palette.background, Corners).padding(22.dp)
            .onPreviewKeyEvent {
                val dir = when (it.key) { Key.DirectionUp -> -1; Key.DirectionDown -> 1; else -> 0 }
                if (dir != 0 && it.type == KeyEventType.KeyDown) {
                    scope.launch { scroll.scrollTo((scroll.value + dir * 140).coerceIn(0, scroll.maxValue)) }
                    true
                } else false
            }, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Label(title, 19, palette.accent, true, 2)
            Label(text, 15, lines = Int.MAX_VALUE, modifier = Modifier.weight(1f, fill = false).verticalScroll(scroll))
            Pill("关闭", Modifier.focusRequester(focus), click = close)
        }
        LaunchedEffect(Unit) { focus.requestFocus() }
    }
}

private val steps = listOf(5, 10, 15, 30, 60)
private data class Setting(val name: String, val value: String, val action: () -> Unit)
fun <T> List<T>.next(now: T) = get((indexOf(now) + 1) % size)
fun Boolean.switch() = if (this) "开启" else "关闭"

@OptIn(coil.annotation.ExperimentalCoilApi::class)
@Composable fun ColumnScope.Settings(nav: Navigator) {
    val o = nav.library.options
    val groups = listOf("播放", "弹幕", "界面", "网络", "存储", "账号", "设备与关于", "空降助手")
    val group = nav.category
    val narrow = windowWidth() < 640
    var editingWords by remember { mutableStateOf(false) }
    val categoryFocus = remember { FocusRequester() }
    val focus = remember { FocusRequester() }
    val context = androidx.compose.ui.platform.LocalContext.current
    val loader = context.imageLoader
    val scope = rememberCoroutineScope()
    var cache by remember { mutableStateOf("—") }
    var confirm by remember(group) { mutableStateOf("") }
    var pickingTheme by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }
    var about by remember { mutableStateOf(false) }
    var codecs by remember { mutableStateOf<String?>(null) }
    var move by remember { mutableIntStateOf(0) }
    val name = nav.account?.name
    fun update(value: Options) = nav.library.update(value)
    fun cacheSize() {
        scope.launch {
            cache = withContext(Dispatchers.IO) {
                val bytes = (loader.diskCache?.size ?: 0L) + (loader.memoryCache?.size ?: 0)
                "${bytes / 1048576} MB"
            }
        }
    }
    LaunchedEffect(group) { if (group == 4) cacheSize() }
    fun destructive(title: String, value: String, run: () -> Unit) =
        Setting(title, if (confirm == title) "确认" else value) {
            if (confirm == title) { confirm = ""; run() } else confirm = title
        }
    val rows = when (group) {
        0 -> listOf(
            Setting("默认清晰度", qualityName(o.quality)) { update(o.copy(quality = qualities.keys.toList().next(o.quality))) },
            Setting("移动网络清晰度", if (o.cellularQuality == 0) "跟随默认" else qualityName(o.cellularQuality)) {
                update(o.copy(cellularQuality = (listOf(0) + qualities.keys).next(o.cellularQuality)))
            },
            Setting("优先视频编码", mapOf("avc" to "AVC", "hev" to "HEVC", "av01" to "AV1").getValue(o.codec)) {
                update(o.copy(codec = listOf("avc", "hev", "av01").next(o.codec)))
            },
            Setting("音频码率", if (o.audioLow) "节省流量" else "最高可用") { update(o.copy(audioLow = !o.audioLow)) },
            Setting("默认倍速", "${o.speed} ×") { update(o.copy(speed = speeds.next(o.speed))) },
            Setting("起播位置", if (o.resume) "上次进度" else "从头播放") { update(o.copy(resume = !o.resume)) },
            Setting("画面比例", listOf("适应", "裁切铺满", "拉伸")[o.fit]) { update(o.copy(fit = (o.fit + 1) % 3)) },
            Setting("快进步长", "${o.forward} 秒") { update(o.copy(forward = steps.next(o.forward))) },
            Setting("快退步长", "${o.backward} 秒") { update(o.copy(backward = steps.next(o.backward))) },
            Setting("自动下一 P", o.autoNext.switch()) { update(o.copy(autoNext = !o.autoNext, loop = false)) },
            Setting("单集循环", o.loop.switch()) { update(o.copy(loop = !o.loop, autoNext = false, exitEnd = false)) },
            Setting("末集播完退出", o.exitEnd.switch()) { update(o.copy(exitEnd = !o.exitEnd, loop = false)) },
            Setting("进度条隐藏时间", "${o.hideSeconds} 秒") { update(o.copy(hideSeconds = listOf(2, 4, 6, 10).next(o.hideSeconds))) },
            Setting("底部常驻进度条", o.bottomBar.switch()) { update(o.copy(bottomBar = !o.bottomBar)) },
            Setting("播放调试信息", o.debug.switch()) { update(o.copy(debug = !o.debug)) }
        )
        1 -> listOf(
            Setting("显示弹幕", o.bullets.switch()) { update(o.copy(bullets = !o.bullets)) },
            Setting("不透明度", "${o.opacity}%") { update(o.copy(opacity = listOf(25, 50, 75, 100).next(o.opacity))) },
            Setting("字号", "${o.bulletSize} sp") { update(o.copy(bulletSize = listOf(14, 16, 19, 22, 26).next(o.bulletSize))) },
            Setting("显示区域", "${o.bulletRows} 行") { update(o.copy(bulletRows = listOf(1, 3, 5, 7).next(o.bulletRows))) },
            Setting("滚动时长", "${o.bulletSeconds} 秒") { update(o.copy(bulletSeconds = listOf(5, 8, 10, 12).next(o.bulletSeconds))) },
            Setting("统一白色", o.mono.switch()) { update(o.copy(mono = !o.mono)) },
            Setting("屏蔽彩色弹幕", o.blockColor.switch()) { update(o.copy(blockColor = !o.blockColor)) },
            Setting("弹幕屏蔽词", if (o.blockedWords.isBlank()) "未设置" else "已设置") { editingWords = true },
            Setting("过滤重复内容", o.hideRepeats.switch()) { update(o.copy(hideRepeats = !o.hideRepeats)) }
        )
        2 -> listOf(
            Setting("启动栏目", listOf("首页", "排行", "搜索", "我的")[o.startup]) { update(o.copy(startup = (o.startup + 1) % 4)) },
            Setting("界面主题", o.palette().title) { pickingTheme = true },
            Setting("界面缩放", "${o.scale}%") { update(o.copy(scale = listOf(80, 90, 100, 110).next(o.scale))) },
            Setting("卡片布局", "${o.columns} 列") { update(o.copy(columns = listOf(3, 4, 5, 6).next(o.columns))) },
            Setting("精简侧栏", o.compact.switch()) { update(o.copy(compact = !o.compact)) },
            Setting("焦点放大", o.focusZoom.switch()) { update(o.copy(focusZoom = !o.focusZoom)) },
            Setting("卡片播放量", o.showViews.switch()) { update(o.copy(showViews = !o.showViews)) },
            Setting("卡片作者", o.showAuthor.switch()) { update(o.copy(showAuthor = !o.showAuthor)) },
            Setting("播放前显示详情", o.showDetails.switch()) { update(o.copy(showDetails = !o.showDetails)) }
        )
        3 -> listOf(
            Setting("详情页预取播放地址", o.preload.switch()) { update(o.copy(preload = !o.preload)) },
            Setting("起播画质", if (o.quickStart) "快速 · 最高 480P" else "默认清晰度") { update(o.copy(quickStart = !o.quickStart)) },
            Setting("最大缓冲时长", "${o.buffer} 秒") { update(o.copy(buffer = listOf(15, 30, 60, 90).next(o.buffer))) },
            Setting("媒体仅 IPv4", o.ipv4.switch()) { update(o.copy(ipv4 = !o.ipv4)) },
            Setting("媒体 CDN", if (o.official) "主备与官方镜像" else "仅接口主备") { update(o.copy(official = !o.official)) }
        )
        4 -> listOf(
            Setting("保存观看记录", o.saveHistory.switch()) { update(o.copy(saveHistory = !o.saveHistory)) },
            Setting("本地记录上限", "${o.historyLimit} 条") { update(o.copy(historyLimit = listOf(50, 100, 150, 300).next(o.historyLimit))) },
            Setting("保存搜索记录", o.saveSearch.switch()) { update(o.copy(saveSearch = !o.saveSearch)) },
            destructive("清空观看记录", "${nav.library.history.size} 条") { nav.library.record(null); nav.feeds[3].reset() },
            destructive("清空搜索记录", "${nav.library.searches.size} 条") { nav.library.search("") },
            destructive("清理图片缓存", cache) {
                scope.launch {
                    loader.memoryCache?.clear()
                    withContext(Dispatchers.IO) { loader.diskCache?.clear() }
                    cacheSize()
                }
            },
            destructive("恢复默认设置", "重置") { update(Options()) }
        )
        5 -> listOf(if (name == null) Setting("访客模式", "扫码登录") { nav.login = true }
            else destructive(name, "退出登录") { nav.logout() })
        7 -> listOf(
            Setting("空降助手", listOf("关闭", "提示跳过", "自动跳过")[o.skipMode]) {
                update(o.copy(skipMode = (o.skipMode + 1) % 3))
            }
        ) + skipCategories.map { (id, title) ->
            Setting(title, (id in o.skipTypes).switch()) {
                update(o.copy(skipTypes = if (id in o.skipTypes) o.skipTypes - id else o.skipTypes + id))
            }
        }
        else -> listOf(
            Setting("更新线路", UpdateRoute.saved(o.updateHost).title) {
                update(o.copy(updateHost = UpdateRoute.entries.next(UpdateRoute.saved(o.updateHost)).host))
            },
            Setting("检查更新", "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})") { checking = true },
            Setting("设备与系统", android.os.Build.MODEL) {
                val m = context.resources.displayMetrics
                val disk = android.os.StatFs(context.filesDir.path)
                val memory = android.app.ActivityManager.MemoryInfo()
                context.getSystemService(android.app.ActivityManager::class.java).getMemoryInfo(memory)
                codecs = "${android.os.Build.MANUFACTURER}  ${android.os.Build.MODEL}\nAndroid ${android.os.Build.VERSION.RELEASE}  ·  API ${android.os.Build.VERSION.SDK_INT}\n" +
                    "${m.widthPixels} × ${m.heightPixels}   ${m.densityDpi} dpi\n${android.os.Build.SUPPORTED_ABIS.joinToString()}\n" +
                    "内存  ${memory.totalMem / 1048576} MB\n可用存储  ${disk.availableBytes / 1048576} MB"
            },
            Setting("媒体解码器", "MediaCodec") {
                scope.launch {
                    codecs = withContext(Dispatchers.Default) {
                        android.media.MediaCodecList(android.media.MediaCodecList.REGULAR_CODECS).codecInfos
                            .filterNot { it.isEncoder }.joinToString("\n") { it.name + "   " + it.supportedTypes.joinToString() }
                    }
                }
            },
            Setting("ABTV   v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", "关于与开源说明") { about = true }
        )
    }
    Label("设置   /   ${groups[group]}", 23, bold = true, modifier = Modifier.padding(vertical = 16.dp))
    AdaptivePair(narrow, Modifier.weight(1f).fillMaxWidth(), if (narrow) 6 else 14) { body ->
        val categories = rememberLazyListState(group)
        if (narrow) LazyRow(state = categories, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(groups) { i, title ->
                Pill(title, if (i == group) Modifier.focusRequester(categoryFocus) else Modifier, i == group) {
                    nav.category = i; nav.settingIndex = 0; move++
                }
            }
        } else LazyColumn(Modifier.width(126.dp), state = categories, contentPadding = PaddingValues(5.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)) {
            itemsIndexed(groups) { i, title ->
                fun enter() { nav.category = i; nav.settingIndex = 0; move++ }
                Target({ enter() }, Modifier.fillMaxWidth()
                    .then(if (i == group) Modifier.focusRequester(categoryFocus) else Modifier)
                    .onPreviewKeyEvent {
                        if (it.key == Key.DirectionRight && it.type == KeyEventType.KeyDown) { enter(); true } else false
                    }, i == group) { color -> Label(title, 15, color, true, modifier = Modifier.padding(vertical = 12.dp)) }
            }
        }
        key(group) {
            val list = rememberLazyListState(nav.settingIndex)
            LazyColumn(body, state = list, contentPadding = PaddingValues(10.dp, 5.dp, 10.dp, 25.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)) {
                itemsIndexed(rows) { i, row ->
                    Target(row.action, Modifier.fillMaxWidth()
                        .then(if (i == nav.settingIndex) Modifier.focusRequester(focus) else Modifier)
                        .onPreviewKeyEvent {
                            if (it.key == Key.DirectionLeft && it.type == KeyEventType.KeyDown) {
                                scope.launch { categories.scrollToItem(group); withFrameNanos { }; categoryFocus.requestFocus() }
                                true
                            } else false
                        }, onFocus = { nav.settingIndex = i; if (confirm != row.name) confirm = "" }) { color ->
                        Row(Modifier.fillMaxWidth().padding(14.dp, 13.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Label(row.name, 15, color, true, modifier = Modifier.weight(1f))
                            Label(row.value, 15, color)
                        }
                    }
                }
            }
            LaunchedEffect(move, nav.rail) {
                if (!nav.rail) {
                    list.scrollToItem(nav.settingIndex)
                    withFrameNanos { }
                    runCatching { focus.requestFocus() }
                }
            }
        }
    }
    if (checking) UpdateDialog(UpdateRoute.saved(o.updateHost), { host -> update(o.copy(updateHost = host)) }) {
        checking = false
    }
    if (editingWords) {
        var input by remember { mutableStateOf(o.blockedWords) }
        Dialog(onDismissRequest = { editingWords = false }) {
            Column(Modifier.background(palette.background, Corners).padding(18.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Label("弹幕屏蔽词", 19, bold = true)
                androidx.compose.foundation.text.BasicTextField(input, { input = it.take(512) },
                    Modifier.fillMaxWidth().heightIn(min = 90.dp).background(palette.panel, Corners).padding(12.dp),
                    textStyle = androidx.compose.ui.text.TextStyle(color = palette.text),
                    cursorBrush = SolidColor(palette.accent), maxLines = 5)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Pill("保存") { update(o.copy(blockedWords = input.trim())); editingWords = false }
                    Pill("取消") { editingWords = false }
                }
            }
        }
    }
    if (pickingTheme) ThemePicker(o.palette(), { pickingTheme = false }) {
        update(o.copy(theme = it.name, black = false))
        pickingTheme = false
    }
    codecs?.let { InfoDialog("设备信息", it) { codecs = null } }
    if (about) InfoDialog("ABTV   v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", """
        非官方哔哩哔哩电视客户端，与平台无隶属关系。视频与弹幕归相应权利人所有。

        ABTV 采用 MIT 许可证，© 2026 Sark Lam。

        开源组件
        AndroidX Compose、TV、Media3、Kotlin、OkHttp、Coil、ZXing 和 kotlinx.serialization 使用 Apache License 2.0。
        https://www.apache.org/licenses/LICENSE-2.0

        界面交互参考 bv（MIT）。公开接口行为参考 PiliBTRTV，代码独立实现。
        账号信息只保存在本机。退出登录会清除当前会话。
    """.trimIndent()) { about = false }
}

private fun qrBitmap(url: String): ImageBitmap {
    require(url.startsWith("https://"))
    val matrix = QRCodeWriter().encode(url, BarcodeFormat.QR_CODE, 640, 640)
    val pixels = IntArray(640 * 640) { if (matrix[it % 640, it / 640]) 0xff09121f.toInt() else -1 }
    return Bitmap.createBitmap(pixels, 640, 640, Bitmap.Config.ARGB_8888).asImageBitmap()
}

@Composable fun Login(nav: Navigator) {
    var generation by remember { mutableIntStateOf(0) }
    var image by remember { mutableStateOf<ImageBitmap?>(null) }
    var message by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    LaunchedEffect(generation) {
        image = null
        message = "正在生成二维码…"
        attempt {
            val (url, key) = nav.api.qr()
            image = withContext(Dispatchers.Default) { qrBitmap(url) }
            message = "等待扫码"
            repeat(90) {
                delay(2000)
                when (nav.api.poll(key)) {
                    0L -> {
                        message = "已确认，正在获取账号信息…"
                        nav.account = nav.api.account() ?: throw ApiError("未能保存登录状态")
                        nav.accountError = ""
                        nav.login = false
                        return@attempt
                    }
                    86090L -> message = "等待确认"
                    86101L -> message = "等待扫码"
                    86038L -> throw ApiError("二维码已过期")
                    else -> throw ApiError("登录已取消")
                }
            }
            throw ApiError("二维码已过期")
        }.onFailure { image = null; message = it.display() }
    }
    val narrow = windowWidth() < 680
    AdaptivePair(narrow, Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        if (narrow) 20 else 44, weighted = false) { body ->
        Box(Modifier.size(260.dp).background(palette.panel, Corners), contentAlignment = Alignment.Center) {
            image?.let { Image(it, "登录二维码", Modifier.fillMaxSize()) } ?: Label("ABTV", 32, palette.accent, true)
        }
        Column(body, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Label("扫码登录", 28, bold = true)
            Label(message, 16, palette.accent, true, 3)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Pill("刷新二维码", Modifier.focusRequester(focus)) { generation++ }
                Pill("返回") { nav.login = false }
            }
        }
    }
}
