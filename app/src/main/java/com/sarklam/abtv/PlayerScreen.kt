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
import kotlinx.coroutines.*

@Composable fun PlayerScreen(nav: Navigator, detail: Detail, initial: Int) {
    val prefs = nav.library.options
    var part by remember { mutableIntStateOf(initial) }
    var speed by remember { mutableFloatStateOf(prefs.speed) }
    var quality by remember { mutableIntStateOf(prefs.quality) }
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
    val player = remember {
        ExoPlayer.Builder(context, hardwareRenderers(context)).build().apply {
            setAudioAttributes(AudioAttributes.DEFAULT, true)
            setHandleAudioBecomingNoisy(true)
        }
    }
    val resume = remember { nav.library.history.firstOrNull { it.cid == part.cid }?.resume ?: 0L }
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
            error = message + "，按确定重试"
        }
    }
    DisposableEffect(player, lifecycle) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                loading = state == Player.STATE_BUFFERING
                ended = state == Player.STATE_ENDED
                if (state == Player.STATE_READY) {
                    started = true
                    if (player.duration > 0) duration = player.duration
                }
                if (ended) {
                    save()
                    if (next && settings.autoNext) onPart(index + 1) else mode = Mode.Actions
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
            if (started && pending < 0) pos = player.currentPosition
            if (++ticks % 40 == 0 && playing) save()
        }
    }
    LaunchedEffect(retry) {
        loading = true; error = ""
        attempt { nav.api.play(detail.video.id, part.cid, quality) }
            .onSuccess { streams = it }.onFailure { loading = false; error = it.display() + "，按确定重试" }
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
            val source = withContext(Dispatchers.Default) { data.source(nav.api.publicClient, quality, recovery) }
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
    LaunchedEffect(interaction, mode, playing) {
        if (playing && mode == Mode.Timeline) { delay(4200); mode = Mode.Hidden }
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
    val choices = remember(data, action) { when (action) {
        1 -> data?.videos.orEmpty().map { qualityName(it.id) }
        2 -> speeds.map { "$it ×" }
        4 -> detail.parts.mapIndexed { i, p -> "P${i+1}   ${p.title}" }
        else -> emptyList()
    } }
    fun pauseOrPlay() {
        if (ended) { player.seekTo(0); player.play() }
        else if (player.playWhenReady) player.pause() else player.play()
        mode = Mode.Timeline
    }
    fun seek(dir: Int) {
        if (duration > 0 && started) pending = ((if (pending >= 0) pending else pos) + dir * 10000)
            .coerceIn(0, duration)
        mode = Mode.Timeline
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
                else -> if (choices.isNotEmpty()) {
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
        mode = when {
            error.isNotEmpty() || mode == Mode.Hidden || mode == Mode.Timeline -> {
                nav.playing = null; Mode.Hidden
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
            when (key) {
                Remote.KEYCODE_DPAD_CENTER, Remote.KEYCODE_ENTER, Remote.KEYCODE_NUMPAD_ENTER ->
                    if (e.nativeKeyEvent.repeatCount == 0) ok()
                Remote.KEYCODE_MEDIA_PLAY_PAUSE, Remote.KEYCODE_SPACE -> pauseOrPlay()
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
                isFocusable = false
                descendantFocusability = android.view.ViewGroup.FOCUS_BLOCK_DESCENDANTS
                this.player = player
            }
        }, modifier = Modifier.fillMaxSize(), update = { it.keepScreenOn = playing || loading },
            onRelease = { it.player = null })
        if (enabled) bullets?.let { Danmaku(player, it, settings.opacity) }
        if (mode != Mode.Hidden || !playing) {
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
                0f to Color.Black.copy(.88f), .25f to Color.Transparent,
                .58f to Color.Transparent, 1f to Color.Black.copy(.95f))))
            Label("P${index + 1}   ${detail.video.title}", 20, bold = true, modifier = Modifier.padding(30.dp, 22.dp))
            Column(Modifier.align(Alignment.BottomCenter).padding(30.dp, 23.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val shown = if (pending >= 0) pending else pos
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Label("${clock(shown/1000)}   /   ${clock(duration/1000)}", 16, Mint, true)
                    Label(if (enabled && bulletError) "弹幕加载失败" else if (enabled && bullets?.isEmpty() == true)
                        "暂无弹幕" else "← → 快进快退    确定 播放 / 暂停    ↑ ↓ 控制栏", 14)
                }
                Box(Modifier.fillMaxWidth().height(5.dp).clip(Corners).background(White.copy(.35f))) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth((shown.toFloat() / duration.coerceAtLeast(1))
                        .coerceIn(0f, 1f)).background(Mint))
                }
                if (mode == Mode.Actions || mode == Mode.Choices) Row(
                    horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    actions.forEachIndexed { i, text ->
                        Label(text, 15, if (i == action) Night else White, true, modifier = Modifier.clip(Corners)
                            .background(if (i == action) Mint else Panel).padding(15.dp, 9.dp))
                    }
                }
            }
        }
        if (mode == Mode.Choices) {
            val state = rememberLazyListState(choice)
            LaunchedEffect(choice) { state.scrollToItem((choice - 2).coerceAtLeast(0)) }
            LazyColumn(Modifier.align(Alignment.CenterEnd).padding(end = 30.dp).width(300.dp)
                .fillMaxHeight(.52f).background(Night.copy(.96f), Corners), state,
                contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                itemsIndexed(choices) { i, text ->
                    Label(text, 16, if (i == choice) Night else White, true, modifier = Modifier.fillMaxWidth()
                        .clip(Corners).background(if (i == choice) Mint else Panel).padding(11.dp))
                }
            }
        }
        if (loading || error.isNotBlank()) Label(error.ifBlank { when { streams == null -> "正在获取播放地址…" ; recovery -> "正在尝试备用线路…" ; else -> "正在缓冲…" } }, 17, lines = 2,
            modifier = Modifier.align(Alignment.Center).background(Night.copy(.9f), Corners).padding(20.dp))
    }
}

@Composable private fun Danmaku(player: Player, bullets: List<Bullet>, opacity: Int) {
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
        val from = bullets.binarySearchBy(now - 8000) { it.ms }.let { if (it < 0) -it-1 else it }
        paint.textSize = 19.sp.toPx()
        for (i in from until bullets.size) {
            val b = bullets[i]
            if (b.ms > now) break
            paint.color = b.color or (0xff shl 24)
            paint.alpha = opacity * 255 / 100
            val x = size.width - (size.width + paint.measureText(b.text)) * ((now - b.ms) / 8000f)
            drawContext.canvas.nativeCanvas.drawText(b.text, x, (b.row + 1) * paint.textSize * 1.5f, paint)
        }
    }
}
