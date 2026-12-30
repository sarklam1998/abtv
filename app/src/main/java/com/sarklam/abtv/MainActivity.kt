package com.sarklam.abtv

import com.sarklam.abtv.network.*

import android.os.Bundle
import kotlinx.coroutines.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.key.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.core.view.*
import androidx.tv.material3.*
import coil.Coil
import coil.ImageLoader

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
        val api = Api(Session(applicationContext), ::supportsVideo)
        Coil.setImageLoader(ImageLoader.Builder(applicationContext).okHttpClient(api.publicClient).build())
        val library = Library(applicationContext)
        setContent {
            AbtvTheme(library.options.palette()) {
                val scope = rememberCoroutineScope()
                val opts = library.options
                val density = LocalDensity.current
                CompositionLocalProvider(LocalOptions provides opts,
                    LocalDensity provides Density(density.density * opts.scale / 100, density.fontScale)) {
                    App(remember { Navigator(api, library, scope) })
                }
            }
        }
    }
}

class Feed {
    var list by mutableStateOf(emptyList<Video>())
    var page by mutableIntStateOf(1)
    var more by mutableStateOf(true)
    var error by mutableStateOf("")
    var version by mutableIntStateOf(0)
    var selected by mutableStateOf("")
    var grid = LazyGridState()
    fun reset() {
        list = emptyList(); page = 1; more = true; error = ""; selected = ""
        grid = LazyGridState(); version++
    }
}
class Entry(val id: String, val cid: Long?) {
    var detail by mutableStateOf<Detail?>(null)
    var related by mutableStateOf<List<Video>?>(null)
    val grid = LazyGridState()
    val parts = androidx.compose.foundation.lazy.LazyListState()
    var focus = "play"
}
class Navigator(val api: Api, val library: Library, scope: CoroutineScope) {
    val playback = PlaybackRequests(api, scope)
    var tab by mutableIntStateOf(library.options.startup)
    var rail by mutableStateOf(true)
    val feeds = List(5) { Feed() }
    var rank by mutableIntStateOf(0)
    var input by mutableStateOf("")
    var query by mutableStateOf("")
    var mine by mutableIntStateOf(0)
    var folder by mutableLongStateOf(0)
    var account by mutableStateOf<Account?>(null)
    var accountError by mutableStateOf("")
    var login by mutableStateOf(false)
    val stack = mutableStateListOf<Entry>()
    var playing by mutableStateOf<Int?>(null)
    var category by mutableIntStateOf(0)
    var settingIndex by mutableIntStateOf(0)
    fun open(v: Video, cid: Long? = null) {
        stack.add(Entry(v.id, cid))
    }
    fun logout() {
        playback.clear()
        api.session.clear()
        account = null; accountError = ""; mine = 0; folder = 0; feeds[3].reset()
    }
}

fun Navigator.closePlayer() {
    playing = null
    if (!library.options.showDetails && stack.isNotEmpty()) stack.removeAt(stack.lastIndex)
}

private val tabs = listOf("首页" to Icons.Default.Home, "排行" to Icons.Default.Star,
    "搜索" to Icons.Default.Search, "我的" to Icons.Default.Person, "设置" to Icons.Default.Settings)

@Composable private fun App(nav: Navigator) {
    val current = nav.stack.lastOrNull()
    val playing = nav.playing
    val rail = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        attempt { nav.api.account() }.onSuccess { nav.account = it }.onFailure { nav.accountError = it.display() }
    }
    BackHandler(nav.login || current != null || !nav.rail || nav.tab != 0) {
        when {
            nav.login -> nav.login = false
            playing != null -> nav.closePlayer()
            current != null -> { nav.playback.clear(); nav.stack.removeAt(nav.stack.lastIndex) }
            !nav.rail -> rail.requestFocus()
            else -> nav.tab = 0
        }
    }
    val options = nav.library.options
    val narrow = windowWidth() < 640
    Box(Modifier.fillMaxSize().background(palette.gradient).displayCutoutPadding()) {
        when {
            nav.login -> Login(nav)
            playing != null && current?.detail != null -> {
                // Video overlays always sit on a black scrim, including in the light theme.
                val overlay = if (palette.light) AppTheme.Blue else palette
                CompositionLocalProvider(LocalPalette provides overlay) {
                    PlayerScreen(nav, current.detail!!, playing)
                }
            }
            current != null -> key(current) { Details(nav, current) }
            else -> AdaptivePair(narrow, Modifier.fillMaxSize(), 0) { body ->
                if (narrow) {
                    Row(Modifier.fillMaxWidth().background(palette.rail).padding(6.dp),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        tabs.forEachIndexed { i, (name, icon) ->
                            val active = nav.tab == i
                            Target({ nav.tab = i; nav.rail = false }, Modifier.weight(1f)
                                .then(if (active) Modifier.focusRequester(rail) else Modifier),
                                active, onFocus = { nav.rail = true }) { tint ->
                                Column(Modifier.padding(vertical = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(icon, name, Modifier.size(18.dp), tint)
                                    Label(name, 12, tint, true)
                                }
                            }
                        }
                    }
                } else Column(Modifier.fillMaxHeight().width(if (options.compact) 68.dp else 118.dp).background(palette.rail).verticalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(painterResource(R.drawable.mark), null, Modifier.size(32.dp))
                        if (!options.compact) Label("ABTV", 21, bold = true)
                    }
                    Spacer(Modifier.height(10.dp))
                    tabs.forEachIndexed { i, (name, icon) ->
                        val active = nav.tab == i
                        Target({ nav.tab = i; nav.rail = false },
                            Modifier.fillMaxWidth().then(if (active) Modifier.focusRequester(rail) else Modifier)
                                .onPreviewKeyEvent {
                                    if (it.type == KeyEventType.KeyDown && it.key == Key.DirectionRight) {
                                        nav.tab = i; nav.rail = false; true
                                    } else false
                                }, active, onFocus = { nav.rail = true }) { tint ->
                            Row(Modifier.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(icon, name, Modifier.size(19.dp), tint)
                                if (!options.compact) Label(name, 16, tint, true)
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    if (!options.compact) Label(nav.account?.name ?: "访客模式", 13, palette.secondary)
                }
                LaunchedEffect(nav.rail, nav.tab) { if (nav.rail) rail.requestFocus() }
                key(nav.tab) {
                    Column(body.fillMaxHeight().padding(horizontal = if (narrow) 10.dp else 22.dp)
                        .onFocusChanged { if (it.hasFocus) nav.rail = false }.focusGroup()) {
                        if (nav.tab == 4) Settings(nav) else Browse(nav, rail)
                    }
                }
            }
        }
    }
}
