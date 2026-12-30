package com.sarklam.abtv

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.sarklam.abtv.network.SkipSegment

fun swipeTarget(position: Long, delta: Float, duration: Long): Long =
    (position + (delta * minOf(duration, 120_000L)).toLong()).coerceIn(0, duration.coerceAtLeast(0))

@Composable fun VideoTouches(position: Long, duration: Long, toggle: () -> Unit,
    playPause: () -> Unit, preview: (Long) -> Unit, commit: (Long) -> Unit) {
    val tap by rememberUpdatedState(toggle)
    val double by rememberUpdatedState(playPause)
    val current by rememberUpdatedState(position)
    val startPreview by rememberUpdatedState(preview)
    val finish by rememberUpdatedState(commit)
    Box(Modifier.fillMaxSize().pointerInput(Unit) {
        detectTapGestures(onTap = { tap() }, onDoubleTap = { double() })
    }.pointerInput(duration) {
        var start = 0L
        var delta = 0f
        detectHorizontalDragGestures(
            onDragStart = { start = current; delta = 0f },
            onDragCancel = { startPreview(-1) },
            onDragEnd = { finish(swipeTarget(start, delta, duration)) }
        ) { change, distance ->
            change.consume()
            delta += distance / size.width.coerceAtLeast(1)
            startPreview(swipeTarget(start, delta, duration))
        }
    })
}

@Composable fun SeekTrack(position: Long, duration: Long, segments: List<SkipSegment>,
    preview: (Long) -> Unit, commit: (Long) -> Unit) {
    val accent = palette.accent
    val finish by rememberUpdatedState(commit)
    val update by rememberUpdatedState(preview)
    Canvas(Modifier.fillMaxWidth().height(36.dp)
        .pointerInput(duration) { detectTapGestures { finish((it.x / size.width * duration).toLong()) } }
        .pointerInput(duration) {
            var target = 0L
            detectHorizontalDragGestures(
                onDragStart = { target = (it.x / size.width * duration).toLong() },
                onDragEnd = { finish(target) }, onDragCancel = { update(-1) }
            ) { change, _ ->
                change.consume()
                target = (change.position.x / size.width * duration).toLong().coerceIn(0, duration)
                update(target)
            }
        }) {
        fun point(ms: Long) = Offset(size.width * (ms.toFloat() / duration.coerceAtLeast(1)).coerceIn(0f, 1f), center.y)
        drawLine(Color.White.copy(.35f), point(0), point(duration), 5.dp.toPx(), StrokeCap.Round)
        drawLine(accent, point(0), point(position), 5.dp.toPx(), StrokeCap.Round)
        for (s in segments) if (s.start < duration && s.end <= duration + 1000) {
            drawLine(Color(0xffffad42), point(s.start), point(s.end), 6.dp.toPx(), StrokeCap.Round)
        }
        drawCircle(Color.White, 6.dp.toPx(), point(position))
    }
}
