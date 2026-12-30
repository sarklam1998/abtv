package com.sarklam.abtv

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme
import androidx.tv.material3.lightColorScheme

enum class AppTheme(
    val title: String, val background: Color, val glow: Color, val panel: Color,
    val accent: Color, val text: Color, val secondary: Color, val light: Boolean = false
) {
    Midnight("深海夜色", Color(0xff09121f), Color(0xff14283b), Color(0xff19293d),
        Color(0xff69f1d2), Color(0xfff4f8ff), Color(0xffadbed2)),
    Pink("B站粉", Color(0xff210f1c), Color(0xff42182e), Color(0xff391d30),
        Color(0xfffb7299), Color(0xfffff4f8), Color(0xffe1bacd)),
    Day("云朵浅色", Color(0xfff6f8fc), Color(0xffe0e9f8), Color.White,
        Color(0xff3449a4), Color(0xff152039), Color(0xff475675), light = true),
    Blue("极光蓝", Color(0xff071637), Color(0xff123667), Color(0xff132e53),
        Color(0xff74caff), Color(0xfff1f8ff), Color(0xffb3cce4)),
    Forest("松林绿", Color(0xff081c17), Color(0xff173c2b), Color(0xff19352a),
        Color(0xffa9ea82), Color(0xfff0fff3), Color(0xffb2d2bd)),
    Black("纯黑", Color.Black, Color.Black, Color(0xff191919),
        Color(0xffffcc76), Color.White, Color(0xffc6c6c6));

    val selected = lerp(panel, accent, .09f)
    val rail = lerp(background, if (light) accent else Color.Black, if (light) .06f else .35f)
    val gradient = Brush.linearGradient(listOf(glow, background, background))
    val onAccent = if (light) Color.White else background
}

// Use stable names instead of list positions. Build 6 only saved a black-background flag.
fun Options.palette() = AppTheme.entries.firstOrNull { it.name == theme }
    ?: if (black) AppTheme.Black else AppTheme.Midnight

val LocalPalette = staticCompositionLocalOf { AppTheme.Midnight }
val palette: AppTheme @Composable get() = LocalPalette.current

@Composable fun AbtvTheme(theme: AppTheme, content: @Composable () -> Unit) {
    val scheme = remember(theme) {
        val base = if (theme.light) lightColorScheme() else darkColorScheme()
        base.copy(primary = theme.accent, onPrimary = theme.onAccent,
            surface = theme.panel, onSurface = theme.text, background = theme.background,
            onBackground = theme.text)
    }
    CompositionLocalProvider(LocalPalette provides theme) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}

@Composable fun ThemePicker(current: AppTheme, close: () -> Unit, select: (AppTheme) -> Unit) {
    val focus = remember { FocusRequester() }
    Dialog(onDismissRequest = close) {
        Column(Modifier.widthIn(max = 490.dp).background(palette.background, Corners)
            .verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Label("界面主题", 20, bold = true)
            AppTheme.entries.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    pair.forEach { item ->
                        val active = item == current
                        Target({ select(item) }, Modifier.weight(1f)
                            .then(if (active) Modifier.focusRequester(focus) else Modifier),
                            selected = active, card = true) {
                            Row(Modifier.fillMaxWidth().background(item.gradient).padding(14.dp, 17.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Box(Modifier.size(28.dp).background(item.accent, Corners), Alignment.Center) {
                                    if (active) Label("✓", 16, item.onAccent, true)
                                }
                                Label(item.title, 15, item.text, true)
                            }
                        }
                    }
                }
            }
        }
        LaunchedEffect(Unit) { focus.requestFocus() }
    }
}
