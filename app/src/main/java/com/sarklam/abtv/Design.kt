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
val Night = Color(0xff09121f)
val Panel = Color(0xff19293d)
val Mint = Color(0xff69f1d2)
val Warm = Color(0xffffa078)
val Soft = Color(0xffadbed2)
val White = Color(0xfff4f8ff)
val Corners = RoundedCornerShape(10.dp)

@Composable fun Label(value: String, size: Int = 15, color: Color = White, bold: Boolean = false,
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
            solid -> Mint
            selected -> Color(0xff204144)
            else -> Panel
        })
        .border(if (focused) 2.dp else 1.dp,
            when { focused -> if (card) Mint else White; selected -> Mint.copy(.65f)
                else -> Color.White.copy(.055f) }, Corners)
        .clickable(onClick = click), contentAlignment = Alignment.Center) {
        content(when { solid -> Night; selected -> Mint; else -> White })
    }
}

@Composable fun Pill(title: String, modifier: Modifier = Modifier, selected: Boolean = false,
                     onFocus: () -> Unit = {}, click: () -> Unit) {
    Target(click, modifier, selected, onFocus = onFocus) { color ->
        Label(title, 15, color, true, modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp))
    }
}

@Composable fun VideoCard(v: Video, badge: String = "", modifier: Modifier = Modifier,
                          focus: () -> Unit = {}, click: () -> Unit) {
    Target(click, modifier.fillMaxWidth(), card = true, onFocus = focus) {
        Column {
            Box(Modifier.fillMaxWidth().aspectRatio(16f/9).background(Color(0xff24364c))) {
                Label("ABTV", 20, Soft.copy(.5f), true, modifier = Modifier.align(Alignment.Center))
                Cover(v.image, v.title, Modifier.matchParentSize())
                Box(Modifier.fillMaxWidth().fillMaxHeight(.45f).align(Alignment.BottomCenter)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(.8f)))))
                Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(8.dp, 4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    if (LocalOptions.current.showViews && v.views > 0) Label("▷  " + count(v.views), 12)
                    Spacer(Modifier.weight(1f))
                    Label(v.length, 12, bold = true)
                }
                if (badge.isNotEmpty()) Label(badge, 12, Night, true, modifier = Modifier
                    .padding(7.dp).clip(RoundedCornerShape(5.dp)).background(Mint).padding(6.dp, 2.dp))
            }
            Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                Label(v.title, 15, bold = true, lines = 2, modifier = Modifier.height(41.dp))
                if (LocalOptions.current.showAuthor) Label(v.creator, 13, Soft, modifier = Modifier.padding(top = 3.dp))
            }
        }
    }
}

@Composable fun Status(text: String, retry: (() -> Unit)? = null, auto: Boolean = false) {
    Column(Modifier.fillMaxWidth().padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Label(text, 16, Soft, lines = 3)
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
