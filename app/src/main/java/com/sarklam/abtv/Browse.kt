package com.sarklam.abtv

import com.sarklam.abtv.network.*

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.text.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.*
import coil.compose.AsyncImage

private val ranks = listOf(0 to "播放量", 1 to "点赞数", 2 to "投币数", 3 to "入站必刷", 4 to "全站榜")

@Composable fun ColumnScope.Browse(nav: Navigator, rail: FocusRequester) {
    val tab = nav.tab
    val feed = nav.feeds[tab]
    val header = remember { FocusRequester() }
    val previous = remember { FocusRequester() }
    val input = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val library = nav.library
    val account = nav.account
    val local = tab == 3 && nav.mine == 0
    val searching = tab == 2 && nav.query.isEmpty()
    val favorites = tab == 3 && nav.mine == 2
    var folders by remember { mutableStateOf<List<Folder>>(emptyList()) }
    var confirm by remember { mutableStateOf(false) }
    val narrow = windowWidth() < 640
    val columns = gridColumns(windowWidth(), library.options.columns)
    fun submit(text: String) {
        val query = text.trim()
        if (query.isEmpty()) {
            input.requestFocus()
            keyboard?.show()
            return
        }
        keyboard?.hide()
        nav.input = query; nav.query = query
        library.search(query)
        header.requestFocus()
        feed.reset()
    }
    LaunchedEffect(nav.rail) {
        if (!nav.rail) {
            withFrameNanos { }
            val restored = (feed.selected.isNotEmpty() || tab == 0) &&
                runCatching { previous.requestFocus() }.getOrDefault(false)
            if (!restored) {
                if (searching) input.requestFocus() else header.requestFocus()
            }
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 19.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (!narrow || tab == 0) Label(listOf("热门视频", "排行榜", "搜索", "我的")[tab], 25, bold = true)
        if (tab == 0) Label("全站热门", 14, palette.accent)
        if (!narrow && tab == 1 && nav.rank <= 2) Label("按热门前 50 条统计", 14, palette.accent)
        if (tab == 2) {
            var editing by remember { mutableStateOf(false) }
            BasicTextField(nav.input, { nav.input = it.take(80) },
                Modifier.weight(1f).focusRequester(input).onFocusChanged { editing = it.isFocused }
                    .background(palette.panel, Corners).border(2.dp, if (editing) palette.accent else palette.panel, Corners)
                    .padding(13.dp, 10.dp),
                textStyle = TextStyle(color = palette.text, fontSize = 16.sp), singleLine = true,
                cursorBrush = SolidColor(palette.accent), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { submit(nav.input) }),
                decorationBox = { field -> Box {
                    if (nav.input.isBlank()) Label("视频关键词", 15, palette.secondary)
                    field()
                } })
            Pill("搜索", Modifier.focusRequester(header), true) { submit(nav.input) }
            Pill("清空") { nav.input = ""; nav.query = ""; feed.reset() }
        } else {
            Spacer(Modifier.weight(1f))
            if (tab == 3) {
                if (account != null) {
                    AsyncImage(account.avatar, null, Modifier.size(32.dp))
                    if (!narrow) Label(account.name, 15, palette.accent, modifier = Modifier.widthIn(max = 180.dp))
                    Pill("账号管理") { nav.category = 5; nav.settingIndex = 0; nav.tab = 4 }
                } else {
                    if (!narrow) Label(nav.accountError.ifEmpty { "访客模式" }, 14, palette.secondary)
                    Pill("扫码登录") { nav.login = true }
                }
            }
            if (local) {
                Pill(if (confirm) "确认清除历史" else "清除历史") {
                    if (confirm) { library.record(null); feed.reset() }
                    confirm = !confirm
                }
            } else Pill("刷新", if (tab == 0) Modifier.focusRequester(header) else Modifier) { feed.reset() }
        }
    }
    when (tab) {
        1 -> LazyRow(horizontalArrangement = Arrangement.spacedBy(9.dp), contentPadding = PaddingValues(3.dp)) {
            items(ranks) { (id, name) ->
                Pill(name, if (nav.rank == id) Modifier.focusRequester(header) else Modifier, nav.rank == id) {
                    nav.rank = id; feed.reset()
                }
            }
        }
        2 -> if (library.searches.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(3.dp)) {
                item { Pill("清除记录") { header.requestFocus(); library.search("") } }
                items(library.searches) { word -> Pill(word, Modifier.widthIn(max = 200.dp), word == nav.query) { submit(word) } }
            }
        }
        3 -> {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val names = if (account == null) listOf("本地历史") else listOf("本地历史", "最近观看", "收藏夹")
                names.forEachIndexed { i, name ->
                    Pill(name, if (i == nav.mine) Modifier.focusRequester(header) else Modifier, i == nav.mine) {
                        confirm = false
                        if (nav.mine != i) { nav.mine = i; feed.reset() }
                    }
                }
            }
            if (favorites && folders.isNotEmpty()) LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(4.dp)) {
                items(folders) { folder ->
                    Pill(folder.name, Modifier.widthIn(max = 240.dp), folder.id == nav.folder) {
                        nav.folder = folder.id; feed.reset()
                    }
                }
            }
        }
    }
    if (searching) {
        return
    }
    val watched = if (local) library.history else emptyList()
    val videos = if (local) watched.map { it.video } else feed.list
    key(feed.version) {
        LazyVerticalGrid(GridCells.Fixed(columns), Modifier.weight(1f), state = feed.grid,
            contentPadding = PaddingValues(5.dp, 13.dp, 5.dp, 30.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(15.dp)) {
            itemsIndexed(videos, key = { i, v -> if (local) watched[i].cid.toString() else v.id }) { i, v ->
                val progress = watched.getOrNull(i)
                val ref = progress?.cid?.toString() ?: v.id
                val badge = when {
                    tab == 1 && nav.rank != 3 -> "TOP  ${i + 1}"
                    progress != null -> "P${progress.part + 1}  " +
                        if (progress.resume > 0) clock(progress.ms / 1000) else "已看完"
                    else -> ""
                }
                VideoCard(v, badge, Modifier.then(if (ref == feed.selected || (i == 0 && feed.selected.isEmpty())) Modifier.focusRequester(previous) else Modifier)
                    .onPreviewKeyEvent {
                        if (i % columns == 0 && it.type == KeyEventType.KeyDown && it.key == Key.DirectionLeft)
                            rail.requestFocus() else false
                    }, { feed.selected = ref }) { nav.open(v, progress?.cid) }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                when {
                    local -> if (videos.isEmpty()) Status("暂无观看记录")
                    feed.error.isNotBlank() -> Status(feed.error, {
                        header.requestFocus(); feed.error = ""
                    })
                    !feed.more -> Status(if (videos.isEmpty()) "暂无内容" else "已经到底了")
                    else -> {
                        Status("正在加载…")
                        LaunchedEffect(feed.page) {
                            attempt {
                                when (tab) {
                                    0 -> nav.api.popular(feed.page)
                                    1 -> nav.api.rank(nav.rank)
                                    2 -> nav.api.search(nav.query, feed.page)
                                    else -> if (favorites) {
                                        if (folders.isEmpty()) folders = nav.api.folders(account!!.mid)
                                        if (folders.none { it.id == nav.folder }) nav.folder = folders.firstOrNull()?.id ?: 0
                                        if (nav.folder == 0L) Page(emptyList()) else nav.api.favorites(nav.folder, feed.page)
                                    } else nav.api.recent()
                                }
                            }.onSuccess {
                                val merged = (feed.list + it.videos).distinctBy(Video::id)
                                feed.more = it.more && merged.size > feed.list.size
                                feed.list = merged
                                feed.page++
                            }.onFailure { feed.error = it.display() }
                        }
                    }
                }
            }
        }
    }
}
