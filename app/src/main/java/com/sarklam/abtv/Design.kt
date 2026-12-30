package com.sarklam.abtv

import com.sarklam.abtv.network.*

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.tv.material3.Text
import coil.compose.AsyncImage

val LocalOptions = staticCompositionLocalOf { Options() }
val Corners = RoundedCornerShape(10.dp)

@Composable fun Label(value: String, size: Int = 15, color: Color = palette.text, bold: Boolean = false,
                      lines: Int = 1, modifier: Modifier = Modifier) {
    Text(value, modifier, color = color, fontSize = size.sp, lineHeight = (size + 5).sp,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        maxLines = lines, overflow = TextOverflow.Ellipsis)
}

@Composable fun Target(
    click: () -> Unit, modifier: Modifier = Modifier, selected: Boolean = false,
    card: Boolean = false, onFocus: () -> Unit = {}, content: @Composable (Color) -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused && LocalOptions.current.focusZoom) 1.035f else 1f, tween(140), label = "focus")
    val solid = focused && !card
    Box(modifier.zIndex(if (focused) 1f else 0f)
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .onFocusChanged {
            focused = it.isFocused
            if (focused) onFocus()
        }
        .clip(Corners)
        .background(when {
            solid -> palette.accent
            selected -> palette.selected
            else -> palette.panel
        })
        .border(if (focused) 2.dp else 1.dp,
            when { focused -> if (card) palette.accent else palette.text; selected -> palette.accent.copy(.65f)
                else -> palette.text.copy(.10f) }, Corners)
        .clickable(onClick = click), contentAlignment = Alignment.Center) {
        content(when { solid -> palette.onAccent; selected -> palette.accent; else -> palette.text })
    }
}

@Composable fun Pill(title: String, modifier: Modifier = Modifier, selected: Boolean = false,
                     onFocus: () -> Unit = {}, click: () -> Unit) {
    Target(click, modifier.heightIn(min = 44.dp), selected, onFocus = onFocus) { color ->
        Label(title, 15, color, true, modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp))
    }
}

@Composable fun VideoCard(v: Video, badge: String = "", modifier: Modifier = Modifier,
                          focus: () -> Unit = {}, click: () -> Unit) {
    Target(click, modifier.fillMaxWidth(), card = true, onFocus = focus) {
        Column {
            Box(Modifier.fillMaxWidth().aspectRatio(16f/9).background(palette.selected)) {
                Label("ABTV", 20, palette.secondary.copy(.5f), true, modifier = Modifier.align(Alignment.Center))
                Cover(v.image, v.title, Modifier.matchParentSize())
                Box(Modifier.fillMaxWidth().fillMaxHeight(.45f).align(Alignment.BottomCenter)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(.8f)))))
                Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(8.dp, 4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    if (LocalOptions.current.showViews && v.views > 0) Label("▷  " + count(v.views), 12, Color.White)
                    Spacer(Modifier.weight(1f))
                    Label(v.length, 12, Color.White, bold = true)
                }
                if (badge.isNotEmpty()) Label(badge, 12, palette.onAccent, true, modifier = Modifier
                    .padding(7.dp).clip(RoundedCornerShape(5.dp)).background(palette.accent).padding(6.dp, 2.dp))
            }
            Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                Label(v.title, 15, bold = true, lines = 2, modifier = Modifier.height(41.dp))
                if (LocalOptions.current.showAuthor) Label(v.creator, 13, palette.secondary, modifier = Modifier.padding(top = 3.dp))
            }
        }
    }
}

@Composable fun Status(text: String, retry: (() -> Unit)? = null, auto: Boolean = false) {
    Column(Modifier.fillMaxWidth().padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Label(text, 16, palette.secondary, lines = 3)
        if (retry != null) {
            val req = remember { FocusRequester() }
            Pill("重新加载", Modifier.focusRequester(req), click = retry)
            if (auto) LaunchedEffect(Unit) { req.requestFocus() }
        }
    }
}

@Composable fun Cover(url: String, title: String, modifier: Modifier) {
    if (url.isBlank()) return
    var pass by remember(url) { mutableIntStateOf(0) }
    var failed by remember(url) { mutableStateOf(false) }
    LaunchedEffect(url, pass, failed) {
        if (failed && pass < 2) {
            kotlinx.coroutines.delay(if (pass == 0) 450L else 1500L)
            failed = false
            pass++
        }
    }
    key(url, pass) {
        AsyncImage(url, title, modifier, contentScale = ContentScale.Crop, onError = { failed = true })
    }
}

@Composable fun windowWidth() = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp *
    100 / LocalOptions.current.scale

fun gridColumns(width: Int, desired: Int) = minOf(desired, when {
    width < 300 -> 1
    width < 560 -> 2
    width < 820 -> 3
    else -> desired
})

@Composable fun AdaptivePair(stacked: Boolean, modifier: Modifier, gap: Int,
    weighted: Boolean = true, content: @Composable (Modifier) -> Unit) {
    if (stacked) Column(modifier, verticalArrangement = Arrangement.spacedBy(gap.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        content(if (weighted) Modifier.weight(1f).fillMaxWidth() else Modifier.fillMaxWidth())
    } else Row(modifier, horizontalArrangement = Arrangement.spacedBy(gap.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically) { content(Modifier.weight(1f)) }
}

fun android.content.Context.cellular(): Boolean {
    val service = getSystemService(android.net.ConnectivityManager::class.java)
    return service.getNetworkCapabilities(service.activeNetwork)
        ?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR) == true
}
