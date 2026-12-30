package com.sarklam.abtv

import com.sarklam.abtv.network.*

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.*
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.key.*
import androidx.compose.ui.semantics.*

@Composable fun Details(nav: Navigator, entry: Entry) {
    var refresh by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf("") }
    var relatedError by remember { mutableStateOf("") }
    var expanded by remember { mutableStateOf(false) }
    val detail = entry.detail
    LaunchedEffect(refresh) {
        error = ""; relatedError = ""
        if (entry.detail == null) attempt { nav.api.detail(entry.id) }
            .onSuccess { entry.detail = it }.onFailure { error = it.display() }
        if (!nav.library.options.showDetails && entry.detail != null) return@LaunchedEffect
        if (refresh > 0 && entry.detail != null) entry.grid.scrollToItem(0)
        if (entry.detail != null && entry.related == null) attempt { nav.api.related(entry.id) }
            .onSuccess { entry.related = it }.onFailure { relatedError = it.display() }
    }
    if (detail == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (error.isEmpty()) Status("正在获取视频详情…") else Status(error, { refresh++ }, true)
        }
        return
    }
    val video = detail.video
    val prefs = nav.library.options
    val history = nav.library.history.takeIf { prefs.resume }?.firstOrNull {
        it.video.id == video.id && (entry.cid == null || entry.cid == it.cid)
    }
    val part = detail.parts.indexOfFirst { it.cid == (entry.cid ?: history?.cid) }.coerceAtLeast(0)
    if (!prefs.showDetails) {
        LaunchedEffect(part) { nav.playing = part }
        return
    }
    val context = androidx.compose.ui.platform.LocalContext.current
    val width = windowWidth()
    val stack = width < 760 || androidx.compose.ui.platform.LocalConfiguration.current.orientation ==
        android.content.res.Configuration.ORIENTATION_PORTRAIT
    LaunchedEffect(detail, part) {
        if (prefs.preload) nav.playback.preload(video.id, detail.parts[part].cid, prefs, prefs.startQuality(context.cellular()))
    }
    val target = remember { entry.focus }
    val focus = remember { FocusRequester() }
    val intro = remember { FocusRequester() }
    fun Modifier.initial(id: String) = if (id == target) focusRequester(focus) else this
    LaunchedEffect(detail, refresh) {
        withFrameNanos { }
        if (!runCatching { focus.requestFocus() }.getOrDefault(false)) {
            entry.grid.scrollToItem(0)
            withFrameNanos { }
            intro.requestFocus()
        }
    }
    LazyVerticalGrid(GridCells.Fixed(gridColumns(width, prefs.columns)), state = entry.grid,
        modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(if (stack) 14.dp else 34.dp, 16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            AdaptivePair(stack, Modifier.fillMaxWidth(), if (stack) 12 else 24, weighted = false) { body ->
                Cover(video.image, video.title, Modifier.fillMaxWidth(if (stack) 1f else .43f).aspectRatio(16f/9)
                    .clip(Corners).background(palette.panel).pointerInput(part) {
                        detectTapGestures { nav.playing = part }
                    })
                Column(body, verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (context.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_TOUCHSCREEN)) {
                            Label("‹ 返回", 15, palette.accent, true, modifier = Modifier.focusProperties { canFocus = false }
                                .clickable { nav.playback.clear(); nav.stack.remove(entry) }.padding(10.dp))
                        }
                        Label(video.title, 23, bold = true, lines = 2, modifier = Modifier.weight(1f))
                    }
                    Label("UP  ·  ${video.creator}", 16, palette.accent, true)
                    Label("${count(video.views)} 播放    ${count(detail.likes)} 赞    ${count(detail.coins)} 投币    ${count(detail.comments)} 弹幕", 14, palette.secondary)
                    Label(detail.desc.ifBlank { "暂无简介" }, 14, palette.secondary, lines = 2)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        val resume = history?.resume ?: 0
                        DetailButton(if (resume > 0) "▷  续播 P${part+1}  ${clock(resume/1000)}" else "▷  立即播放",
                            Modifier.focusRequester(intro).initial("play"), true, { entry.focus = "play" }) {
                            nav.playing = part
                        }
                        DetailButton("完整简介", Modifier.initial("summary"), onFocus = { entry.focus = "summary" }) {
                            expanded = true
                        }
                    }
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Label("选集  ·  ${detail.parts.size} P", 18, bold = true)
                LazyRow(state = entry.parts, horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(4.dp)) {
                    itemsIndexed(detail.parts) { index, p ->
                        Pill("P${index + 1}   ${p.title}   ${clock(p.seconds)}", Modifier.widthIn(max = 290.dp)
                            .initial("p$index"), part == index, { entry.focus = "p$index" }) { nav.playing = index }
                    }
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) { Label("相关推荐", 19, bold = true) }
        items(entry.related.orEmpty(), key = { it.id }) { v ->
            VideoCard(v, modifier = Modifier.initial(v.id), focus = { entry.focus = v.id }) { nav.open(v) }
        }
        if (entry.related.isNullOrEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
            when {
                relatedError.isNotEmpty() -> Status(relatedError, {
                    entry.focus = "play"
                    refresh++
                })
                entry.related == null -> Status("正在加载…")
                else -> Status("暂无相关视频")
            }
        }
    }
    if (expanded) InfoDialog(video.title, detail.desc.ifBlank { "暂无简介" }) { expanded = false }
}

// Separate touch, accessibility and DPAD activation. A tap never depends on focus acquisition.
@Composable private fun DetailButton(title: String, modifier: Modifier, primary: Boolean = false,
    onFocus: () -> Unit, activate: () -> Unit) {
    val click by rememberUpdatedState(activate)
    var focused by remember { mutableStateOf(false) }
    Box(modifier.heightIn(min = 48.dp).widthIn(min = 106.dp)
        .onFocusChanged { focused = it.isFocused; if (it.isFocused) onFocus() }
        .semantics { role = Role.Button; onClick { click(); true } }
        .pointerInput(Unit) { detectTapGestures { click() } }
        .onPreviewKeyEvent {
            if (it.key !in listOf(Key.Enter, Key.NumPadEnter, Key.DirectionCenter)) false
            else {
                if (it.type == KeyEventType.KeyUp) click()
                true
            }
        }.focusable().background(if (focused) palette.accent else palette.panel, Corners)
        .border(2.dp, if (focused) palette.text else if (primary) palette.accent else palette.secondary, Corners)
        .padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
        Label(title, 15, if (focused) palette.onAccent else palette.text, true)
    }
}
