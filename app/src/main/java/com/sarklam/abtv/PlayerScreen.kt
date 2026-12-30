@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.sarklam.abtv

import com.sarklam.abtv.network.*

import android.graphics.Paint
import android.view.KeyEvent as Remote
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.*
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.*
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.analytics.AnalyticsListener
import android.os.SystemClock
import kotlinx.coroutines.*

@Composable fun PlayerScreen(nav: Navigator, detail: Detail, initial: Int) {
    val prefs = nav.library.options
    var part by remember { mutableIntStateOf(initial) }
    var speed by remember { mutableFloatStateOf(prefs.speed) }
    val context = LocalContext.current
    var quality by remember { mutableIntStateOf(prefs.startQuality(context.cellular())) }
    var enabled by remember { mutableStateOf(prefs.bullets) }
    key(part) {
        Watch(nav, detail, part, speed, quality, enabled, { speed = it }, { quality = it },
            { enabled = !enabled }, { part = it })
    }
}

private enum class Mode { Hidden, Timeline, Actions, Choices }

@Composable private fun Watch(
    nav: Navigator, detail: Detail, index: Int, speed: Float, quality: Int, enabled: Boolean,
    onSpeed: (Float) -> Unit, onQuality: (Int) -> Unit, toggleBullets: () -> Unit, onPart: (Int) -> Unit
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val part = detail.parts[index]
    val next = index < detail.parts.lastIndex
    val settings = nav.library.options
    val focus = remember { FocusRequester() }
    var debugHidden by remember { mutableStateOf(false) }
    var decoder by remember { mutableStateOf("—") }
    var videoNode by remember { mutableStateOf("—") }
    var audioNode by remember { mutableStateOf("—") }
    var timing by remember { mutableStateOf("等待地址") }
    var buffered by remember { mutableLongStateOf(0L) }
    var firstFrame by remember { mutableLongStateOf(0L) }
    var opened by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    val player = remember {
        val control = DefaultLoadControl.Builder()
            .setBufferDurationsMs(10_000, settings.buffer * 1000,
                if (settings.quickStart) 400 else 900, 1800).build()
        ExoPlayer.Builder(context, hardwareRenderers(context)).setLoadControl(control).build().apply {
            addAnalyticsListener(object : AnalyticsListener {
                override fun onVideoDecoderInitialized(eventTime: AnalyticsListener.EventTime,
                    decoderName: String, initializedTimestampMs: Long, initializationDurationMs: Long) {
                    decoder = decoderName
                }
            })
            setAudioAttributes(AudioAttributes.DEFAULT, true)
            setHandleAudioBecomingNoisy(true)
        }
    }
    val resume = remember { nav.library.history.takeIf { settings.resume }?.firstOrNull { it.cid == part.cid }?.resume ?: 0L }
    var pos by remember { mutableLongStateOf(resume) }
    var duration by remember { mutableLongStateOf(part.seconds * 1000) }
    var streams by remember { mutableStateOf<Streams?>(null) }
    var bullets by remember { mutableStateOf<List<Bullet>?>(null) }
    var bulletError by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var retry by remember { mutableIntStateOf(0) }
    var recovery by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var playing by remember { mutableStateOf(false) }
    var ended by remember { mutableStateOf(false) }
    var mode by remember { mutableStateOf(Mode.Timeline) }
    var action by remember { mutableIntStateOf(0) }
    var choice by remember { mutableIntStateOf(0) }
    var interaction by remember { mutableIntStateOf(0) }
    var started by remember { mutableStateOf(false) }
    var pending by remember { mutableLongStateOf(-1) }

    var preview by remember { mutableLongStateOf(-1L) }
    var segments by remember { mutableStateOf(emptyList<SkipSegment>()) }
    val dismissed = remember { mutableStateListOf<String>() }
    val active = segments.firstOrNull { it.key !in dismissed && it.active(pos, duration) }
        ?.takeIf { started && preview < 0 && pending < 0 && error.isEmpty() }
    fun skip(segment: SkipSegment) {
        if (segment.key in dismissed) return
        dismissed.add(segment.key)
        pos = minOf(duration, segment.end)
        player.seekTo(pos)
    }
    LaunchedEffect(part.cid, retry) {
        if (settings.skipMode != 0 && settings.skipTypes.isNotEmpty()) {
            segments = attempt { nav.api.segments(detail.video.id, part.cid, settings.skipTypes) }
                .getOrDefault(emptyList())
        }
    }
    // Latch off after playback starts. Pauses, seeking and controls must not reopen the overlay.
    LaunchedEffect(playing, firstFrame, retry) {
        if (settings.debug && playing && firstFrame > 0 && !debugHidden) {
            delay(1800)
            debugHidden = true
        }
    }
    LaunchedEffect(active, playing) {
        if (active != null && playing && settings.skipMode == 2 &&
            active.active(player.currentPosition, duration)) skip(active)
    }
    fun save() {
        if (!started) return
        val ms = if (ended) duration else player.currentPosition
        if (ms > 0) nav.library.record(Watched(detail.video, part.cid, index, ms, duration))
    }
    fun recover(message: String) {
        if (!recovery && streams != null) {
            recovery = true
            loading = true
        } else {
            loading = false
            error = message
        }
    }
    DisposableEffect(player, lifecycle) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                if (firstFrame == 0L) firstFrame = (SystemClock.elapsedRealtime() - opened).coerceAtLeast(1L)
            }
            override fun onPlaybackStateChanged(state: Int) {
                loading = state == Player.STATE_BUFFERING
                ended = state == Player.STATE_ENDED
                if (state == Player.STATE_READY) {
                    started = true
                    if (player.duration > 0) duration = player.duration
                }
                if (ended) {
                    save()
                    when {
                        settings.loop -> { player.seekTo(0); player.play() }
                        next && settings.autoNext -> onPart(index + 1)
                        !next && settings.exitEnd -> nav.closePlayer()
                        else -> mode = Mode.Actions
                    }
                }
            }
            override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
            override fun onPlayerError(e: PlaybackException) {
                recover("播放失败（${e.errorCode}）")
            }
        }
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) { player.pause(); save() }
        }
        player.addListener(listener)
        lifecycle.addObserver(observer)
        onDispose {
            save()
            lifecycle.removeObserver(observer)
            player.removeListener(listener)
            player.release()
        }
    }
    LaunchedEffect(Unit) {
        focus.requestFocus()
        var ticks = 0
        while (true) {
            delay(250)
            if (settings.debug && !debugHidden) buffered = player.totalBufferedDuration
            if (started && pending < 0) pos = player.currentPosition
            if (++ticks % 40 == 0 && playing) save()
        }
    }
    LaunchedEffect(retry) {
        loading = true; error = ""
        opened = SystemClock.elapsedRealtime()
        debugHidden = false
        firstFrame = 0L
        timing = "等待地址"
        attempt { nav.playback.load(detail.video.id, part.cid, quality, settings) }
            .onSuccess {
                timing = (if (it.preloaded) "预取" else "地址") + " ${it.requestMs} ms   解析选轨 ${it.parseMs} ms"
                streams = it.streams
            }.onFailure { loading = false; error = it.display() }
    }
    LaunchedEffect(loading, streams, quality, recovery) {
        if (!loading || streams == null) return@LaunchedEffect
        // A server can trickle data forever without hitting a socket timeout.
        delay(if (recovery) 20_000L else 12_000L)
        if (loading && player.playbackState == Player.STATE_BUFFERING) {
            player.stop()
            recover("媒体缓冲超时")
        }
    }
    LaunchedEffect(streams, quality, recovery) {
        val data = streams ?: return@LaunchedEffect
        val start = if (started) player.currentPosition else resume
        if (data.lengthMs > 0) duration = data.lengthMs
        val autoPlay = !started || player.playWhenReady || player.playerError != null
        loading = true
        attempt {
            videoNode = "—"; audioNode = "—"
            val source = withContext(Dispatchers.Default) {
                data.source(nav.api.publicClient, quality, recovery, settings) { video, host ->
                    if (settings.debug && !debugHidden) {
                        if (video) videoNode = host else audioNode = host
                    }
                }
            }
            player.setMediaSource(source, start)
            player.prepare()
            player.setPlaybackSpeed(speed)
            player.playWhenReady = autoPlay && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        }.onFailure { recover("媒体信息异常") }
    }
    LaunchedEffect(speed) { player.setPlaybackSpeed(speed) }
    LaunchedEffect(enabled, retry) {
        if (enabled && bullets == null) {
            bulletError = false
            attempt { nav.api.bullets(part.cid) }.onSuccess { bullets = it }.onFailure { bulletError = true }
        }
    }
    var touchControls by remember { mutableStateOf(false) }
    LaunchedEffect(interaction, mode, playing, touchControls, preview >= 0) {
        if (playing && preview < 0 && (mode == Mode.Timeline || (mode == Mode.Actions && touchControls))) { delay(settings.hideSeconds * 1000L); mode = Mode.Hidden }
    }
    LaunchedEffect(pending) {
        if (pending >= 0) {
            delay(240)
            player.seekTo(pending)
            pos = pending
            pending = -1
        }
    }
    val data = streams
    val actions = listOf(if (ended) "重播" else if (playing) "暂停" else "播放",
        data?.let { qualityName(it.pick(quality).id) } ?: "清晰度",
        "$speed ×", if (enabled) "弹幕 开" else "弹幕 关", "选集", if (next) "下一 P" else "从头看")
    fun choicesFor(target: Int): List<String> = when (target) {
        1 -> data?.videos.orEmpty().map { qualityName(it.id) }
        2 -> speeds.map { "$it ×" }
        4 -> detail.parts.mapIndexed { i, p -> "P${i+1}   ${p.title}" }
        else -> emptyList()
    }
    val choices = remember(data, action) { choicesFor(action) }
    fun pauseOrPlay() {
        if (ended) { player.seekTo(0); player.play() }
        else if (player.playWhenReady) player.pause() else player.play()
        mode = Mode.Timeline
    }
    fun seek(dir: Int) {
        if (duration > 0 && started) pending = ((if (pending >= 0) pending else pos) + settings.seekMs(dir))
            .coerceIn(0, duration)
        mode = Mode.Timeline
    }
    fun previewAt(ms: Long) {
        if (!started) return
        preview = ms
        mode = Mode.Timeline
        interaction++
    }
    fun seekTo(ms: Long) {
        preview = -1
        if (!started || duration <= 0) return
        pending = -1
        pos = ms.coerceIn(0, duration)
        player.seekTo(pos)
        mode = Mode.Timeline
        interaction++
    }
    fun ok() {
        if (error.isNotEmpty()) {
            streams = null; recovery = false; retry++; mode = Mode.Timeline
        } else if (data == null) {
            mode = Mode.Timeline
        } else if (mode == Mode.Choices) {
            when (action) {
                1 -> data?.videos?.getOrNull(choice)?.let { recovery = false; onQuality(it.id) }
                2 -> onSpeed(speeds[choice])
                4 -> onPart(choice)
            }
            mode = Mode.Timeline
        } else if (mode == Mode.Actions) {
            when (action) {
                0 -> pauseOrPlay()
                3 -> toggleBullets()
                5 -> if (next) onPart(index + 1) else { player.seekTo(0); player.play(); mode = Mode.Timeline }
                else -> if (choicesFor(action).isNotEmpty()) {
                    choice = when (action) {
                        1 -> data!!.videos.indexOf(data.pick(quality))
                        2 -> speeds.indexOf(speed)
                        else -> index
                    }.coerceAtLeast(0)
                    mode = Mode.Choices
                }
            }
        } else pauseOrPlay()
    }
    BackHandler {
        if (active != null && settings.skipMode == 1 && mode in listOf(Mode.Hidden, Mode.Timeline)) {
            dismissed.add(active.key)
            return@BackHandler
        }
        mode = when {
            error.isNotEmpty() || mode == Mode.Hidden || mode == Mode.Timeline -> {
                nav.closePlayer(); Mode.Hidden
            }
            mode == Mode.Choices -> Mode.Actions
            else -> Mode.Timeline
        }
    }
    Box(Modifier.fillMaxSize().background(Color.Black).focusRequester(focus)
        .onPreviewKeyEvent { e ->
            val key = e.nativeKeyEvent.keyCode
            if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            interaction++
            touchControls = false
            when (key) {
                Remote.KEYCODE_DPAD_CENTER, Remote.KEYCODE_ENTER, Remote.KEYCODE_NUMPAD_ENTER ->
                    if (e.nativeKeyEvent.repeatCount == 0) {
                        if (active != null && settings.skipMode == 1 && mode in listOf(Mode.Hidden, Mode.Timeline))
                            skip(active) else ok()
                    }
                Remote.KEYCODE_MEDIA_PLAY_PAUSE, Remote.KEYCODE_SPACE -> pauseOrPlay()
                Remote.KEYCODE_MEDIA_SKIP_FORWARD -> if (active != null) skip(active) else seek(1)
                Remote.KEYCODE_MEDIA_PLAY -> player.play()
                Remote.KEYCODE_MEDIA_PAUSE -> player.pause()
                Remote.KEYCODE_MEDIA_NEXT -> if (next) onPart(index + 1)
                Remote.KEYCODE_DPAD_LEFT, Remote.KEYCODE_DPAD_RIGHT -> {
                    val dir = if (key == Remote.KEYCODE_DPAD_LEFT) -1 else 1
                    when (mode) {
                        Mode.Actions -> action = (action + dir).coerceIn(actions.indices)
                        Mode.Choices -> mode = Mode.Actions
                        else -> seek(dir)
                    }
                }
                Remote.KEYCODE_DPAD_UP, Remote.KEYCODE_DPAD_DOWN, Remote.KEYCODE_MENU -> {
                    val dir = if (key == Remote.KEYCODE_DPAD_UP) -1 else 1
                    when (mode) {
                        Mode.Choices -> choice = (choice + dir).coerceIn(choices.indices)
                        Mode.Actions -> mode = Mode.Timeline
                        else -> mode = Mode.Actions
                    }
                }
                else -> return@onPreviewKeyEvent false
            }
            true
        }.focusable()) {
        AndroidView(factory = { ctx ->
            PlayerView(ctx).apply {
                useController = false
                resizeMode = when (settings.fit) {
                    1 -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    2 -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                    else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                }
                isFocusable = false
                descendantFocusability = android.view.ViewGroup.FOCUS_BLOCK_DESCENDANTS
                this.player = player
            }
        }, modifier = Modifier.fillMaxSize(), update = { it.keepScreenOn = playing || loading },
            onRelease = { it.player = null })
        if (enabled) bullets?.let { Danmaku(player, it, settings) }
        VideoTouches(pos, duration, toggle = {
            interaction++
            touchControls = true
            mode = if (mode == Mode.Hidden || mode == Mode.Timeline) Mode.Actions else Mode.Hidden
        }, playPause = { interaction++; pauseOrPlay() }, preview = ::previewAt, commit = ::seekTo)
        val narrow = windowWidth() < 640
        if (mode != Mode.Hidden || ended) {
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
                0f to Color.Black.copy(.88f), .25f to Color.Transparent,
                .58f to Color.Transparent, 1f to Color.Black.copy(.95f))))
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Label("‹ 返回", 16, bold = true, modifier = Modifier.focusProperties { canFocus = false }
                    .clickable { nav.closePlayer() }.padding(12.dp))
                Label("P${index + 1}   ${detail.video.title}", if (narrow) 15 else 20, bold = true,
                    modifier = Modifier.weight(1f))
            }
            Column(Modifier.align(Alignment.BottomCenter).padding(if (narrow) 16.dp else 30.dp, 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val shown = if (preview >= 0) preview else if (pending >= 0) pending else pos
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Label("${clock(shown/1000)}   /   ${clock(duration/1000)}", 16, palette.accent, true)
                    Label(if (enabled && bulletError) "弹幕加载失败" else if (enabled && bullets?.isEmpty() == true)
                        "暂无弹幕" else "", 14)
                }
                SeekTrack(shown, duration, segments, ::previewAt, ::seekTo)
                if (mode == Mode.Actions || mode == Mode.Choices) {
                    val buttons = rememberLazyListState()
                    LaunchedEffect(action) { if (!touchControls) buttons.scrollToItem(action) }
                    LazyRow(state = buttons, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        itemsIndexed(actions) { i, text ->
                            Label(text, 15, if (i == action) palette.onAccent else palette.text, true,
                                modifier = Modifier.clip(Corners)
                                    .background(if (i == action) palette.accent else palette.panel)
                                    .focusProperties { canFocus = false }.clickable {
                                        interaction++; touchControls = true; action = i; mode = Mode.Actions; ok()
                                    }.padding(15.dp, 13.dp))
                        }
                    }
                }
            }
        }
        if (mode == Mode.Choices) {
            val state = rememberLazyListState(choice)
            LaunchedEffect(choice) { state.scrollToItem((choice - 2).coerceAtLeast(0)) }
            LazyColumn(Modifier.align(Alignment.CenterEnd).padding(end = 30.dp).width(300.dp)
                .fillMaxHeight(.52f).background(palette.background.copy(.96f), Corners), state,
                contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                itemsIndexed(choices) { i, text ->
                    Label(text, 16, if (i == choice) palette.background else palette.text, true, modifier = Modifier.fillMaxWidth()
                        .clip(Corners).background(if (i == choice) palette.accent else palette.panel)
                            .focusProperties { canFocus = false }.clickable { interaction++; choice = i; ok() }.padding(13.dp))
                }
            }
        }
        if (settings.bottomBar && mode == Mode.Hidden && duration > 0) {
            Box(Modifier.align(Alignment.BottomStart).height(3.dp)
                .fillMaxWidth((pos.toFloat() / duration).coerceIn(0f, 1f)).background(palette.accent))
        }
        if (settings.debug && !debugHidden && mode != Mode.Choices) {
            val track = data?.pick(quality)
            val status = when {
                error.isNotEmpty() -> "失败"
                streams == null -> "获取地址"
                loading -> "缓冲"
                ended -> "结束"
                playing -> "播放"
                else -> "暂停"
            }
            val bottom = when {
                mode == Mode.Actions -> 168
                mode == Mode.Hidden -> 14
                else -> 98
            }
            Column(Modifier.align(Alignment.BottomStart).padding(start = 18.dp, bottom = bottom.dp)
                .widthIn(max = 360.dp).background(Color.Black.copy(.72f), Corners).padding(10.dp, 6.dp)) {
                Label("$timing   首帧 ${if (firstFrame > 0) firstFrame else "—"} ms", 11, palette.accent)
                Label("V  $videoNode", 11)
                if (data?.audio != null) Label("A  $audioNode", 11)
                if (track != null) Label("${qualityName(track.id)}  ${track.width}×${track.height}  ${track.bandwidth / 1000} kbps", 11)
                Label("$status  ${buffered / 100 / 10.0} s   ${if (recovery) "备用" else "主线路"}", 11)
                Label("解码  $decoder", 11)
            }
        }
        if (active != null && settings.skipMode == 1 && mode != Mode.Choices) {
            Row(Modifier.align(Alignment.CenterStart).padding(14.dp).background(Color.Black.copy(.85f), Corners)) {
                Label("跳过 · ${skipCategories[active.category]}", 15, palette.accent, true,
                    modifier = Modifier.focusProperties { canFocus = false }.clickable { skip(active) }.padding(14.dp))
                Label("保留", 15, Color.White, modifier = Modifier.focusProperties { canFocus = false }
                    .clickable { dismissed.add(active.key) }.padding(14.dp))
            }
        }
        if (error.isNotBlank()) {
            Column(Modifier.align(Alignment.Center).background(palette.background.copy(.9f), Corners).padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Label(error, 17, lines = 2)
                Pill("重试") { ok() }
            }
        } else if (loading) {
            val state = when {
                streams == null -> "正在获取播放地址…"
                recovery -> "正在尝试备用线路…"
                else -> "正在缓冲…"
            }
            Label(state, 17, modifier = Modifier.align(Alignment.Center).background(palette.background.copy(.9f), Corners).padding(20.dp))
        }
    }
}

@Composable private fun Danmaku(player: Player, all: List<Bullet>, options: Options) {
    val bullets = remember(all, options) {
        options.filterBullets(all)
    }
    val travel = options.bulletSeconds * 1000L
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply {
        isFakeBoldText = true
        setShadowLayer(4f, 1f, 2f, android.graphics.Color.BLACK)
    } }
    val position = remember { mutableLongStateOf(0L) }
    LaunchedEffect(player) {
        while (true) withFrameMillis { position.longValue = player.currentPosition }
    }
    Canvas(Modifier.fillMaxSize()) {
        val now = position.longValue
        val from = bullets.binarySearchBy(now - travel) { it.ms }.let { if (it < 0) -it-1 else it }
        paint.textSize = options.bulletSize.sp.toPx()
        for (i in from until bullets.size) {
            val b = bullets[i]
            if (b.ms > now) break
            if (b.row >= options.bulletRows) continue
            paint.color = if (options.mono) android.graphics.Color.WHITE else b.color or (0xff shl 24)
            paint.alpha = options.opacity * 255 / 100
            val x = size.width - (size.width + paint.measureText(b.text)) * ((now - b.ms) / travel.toFloat())
            drawContext.canvas.nativeCanvas.drawText(b.text, x, (b.row + 1) * paint.textSize * 1.5f, paint)
        }
    }
}
