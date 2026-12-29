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

@Composable fun InfoDialog(title: String, text: String, close: () -> Unit) {
    Dialog(onDismissRequest = close) {
        val focus = remember { FocusRequester() }
        val scroll = rememberScrollState()
        val scope = rememberCoroutineScope()
        Column(Modifier.background(Night, Corners).padding(22.dp)
            .onPreviewKeyEvent {
                val dir = when (it.key) { Key.DirectionUp -> -1; Key.DirectionDown -> 1; else -> 0 }
                if (dir != 0 && it.type == KeyEventType.KeyDown) {
                    scope.launch { scroll.scrollTo((scroll.value + dir * 140).coerceIn(0, scroll.maxValue)) }
                    true
                } else false
            }, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Label(title, 19, Mint, true, 2)
            Label(text, 15, lines = Int.MAX_VALUE, modifier = Modifier.weight(1f, fill = false).verticalScroll(scroll))
            Pill("关闭   ·   ↑ ↓ 滚动", Modifier.focusRequester(focus), click = close)
        }
        LaunchedEffect(Unit) { focus.requestFocus() }
    }
}

private data class Setting(val name: String, val value: String, val action: () -> Unit)
fun <T> List<T>.next(now: T) = get((indexOf(now) + 1) % size)
fun Boolean.switch() = if (this) "开启" else "关闭"

@Composable fun ColumnScope.Settings(nav: Navigator) {
    val options = nav.library.options
    val focus = remember { FocusRequester() }
    val current = nav.settingIndex
    var confirm by remember { mutableStateOf(false) }
    var about by remember { mutableStateOf(false) }
    val name = nav.account?.name
    val rows = listOf(
        Setting("默认清晰度", qualityName(options.quality)) {
            nav.library.update(options.copy(quality = listOf(16, 32, 64, 80, 112, 116, 120).next(options.quality)))
        },
        Setting("默认倍速", "${options.speed} ×") {
            nav.library.update(options.copy(speed = speeds.next(options.speed)))
        },
        Setting("自动播放下一 P", options.autoNext.switch()) { nav.library.update(options.copy(autoNext = !options.autoNext)) },
        Setting("显示弹幕", options.bullets.switch()) { nav.library.update(options.copy(bullets = !options.bullets)) },
        Setting("弹幕不透明度", "${options.opacity}%") {
            nav.library.update(options.copy(opacity = listOf(25, 50, 75, 100).next(options.opacity)))
        },
        Setting("卡片大小", when (options.columns) { 3 -> "大 · 三列"; 4 -> "中 · 四列"; else -> "小 · 五列" }) {
            nav.library.update(options.copy(columns = listOf(3, 4, 5).next(options.columns)))
        },
        Setting(name ?: "访客模式", when { name == null -> "扫码登录"; confirm -> "确认退出"; else -> "退出登录" }) {
            when {
                name == null -> nav.login = true
                confirm -> { nav.logout(); confirm = false }
                else -> confirm = true
            }
        },
        Setting("abtv   v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", "关于与开源说明") { about = true }
    )
    Row(Modifier.padding(top = 22.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Label("设置", 25, bold = true)
        Spacer(Modifier.weight(1f))
        Label("按确定键切换选项", 14, Soft)
    }
    val groups = mapOf(0 to "播放设置", 5 to "界面设置", 6 to "账号", 7 to "关于")
    LazyColumn(Modifier.weight(1f), state = nav.settings, contentPadding = PaddingValues(15.dp, 8.dp, 15.dp, 30.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        itemsIndexed(rows) { i, row ->
            Column {
                groups[i]?.let { Label(it, 16, Mint, true, modifier = Modifier.padding(0.dp, 8.dp)) }
                Target(row.action, Modifier.fillMaxWidth().then(if (i == current) Modifier.focusRequester(focus) else Modifier),
                    onFocus = { nav.settingIndex = i; if (i != 6) confirm = false }) { color ->
                    Row(Modifier.fillMaxWidth().padding(16.dp, 13.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Label(row.name, 16, color, true)
                        Label(row.value, 16, color)
                    }
                }
            }
        }
    }
    LaunchedEffect(nav.rail) {
        if (!nav.rail) {
            nav.settings.scrollToItem(nav.settingIndex)
            withFrameNanos { }
            runCatching { focus.requestFocus() }
        }
    }
    if (about) InfoDialog("abtv   v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", """
        非官方哔哩哔哩电视客户端，与平台无隶属关系。视频与弹幕归相应权利人所有。

        开源组件
        AndroidX Compose、TV、Media3、Kotlin、OkHttp、Coil、ZXing 和 kotlinx.serialization 使用 Apache License 2.0。
        https://www.apache.org/licenses/LICENSE-2.0

        界面交互参考 bv（MIT）。公开接口行为参考 PiliBTRTV，代码独立实现。
        账号信息只保存在本机。退出登录会清除当前会话，本地历史可在“我的”中单独清除。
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
                        nav.account = nav.api.account() ?: throw ApiError("未能保存登录状态，请重新扫码")
                        nav.accountError = ""
                        nav.login = false
                        return@attempt
                    }
                    86090L -> message = "扫码成功，请在手机上确认"
                    86101L -> message = "等待扫码"
                    86038L -> throw ApiError("二维码已过期，请刷新")
                    else -> throw ApiError("登录已取消，请刷新")
                }
            }
            throw ApiError("二维码已过期，请刷新")
        }.onFailure { image = null; message = it.display() }
    }
    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(44.dp, Alignment.CenterHorizontally)) {
        Box(Modifier.size(260.dp).background(Panel, Corners), contentAlignment = Alignment.Center) {
            image?.let { Image(it, "登录二维码", Modifier.fillMaxSize()) } ?: Label("abtv", 32, Mint, true)
        }
        Column(Modifier.width(335.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Label("扫码登录", 28, bold = true)
            Label("打开手机哔哩哔哩，使用扫一扫扫描左侧二维码并确认网页登录。", 16, Soft, lines = 3)
            Label(message, 16, Mint, true, 3)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Pill("刷新二维码", Modifier.focusRequester(focus)) { generation++ }
                Pill("返回") { nav.login = false }
            }
            Label("仅在可信设备登录，使用完毕可在设置中退出。", 13, Soft, lines = 2)
        }
    }
}
