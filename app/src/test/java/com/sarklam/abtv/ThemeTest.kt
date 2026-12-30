package com.sarklam.abtv

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.sarklam.abtv.network.json
import kotlinx.serialization.encodeToString
import org.junit.Assert.*
import org.junit.Test

class ThemeTest {
    @Test fun upgradeFromBackgroundToggle() {
        assertEquals(AppTheme.Black, json.decodeFromString<Options>("""{"black":true}""").palette())
        assertEquals(AppTheme.Midnight, json.decodeFromString<Options>("{}").palette())
        assertEquals(AppTheme.Midnight, Options(theme = "unknown").palette())
    }

    @Test fun choicesRoundTripWithoutChangingOtherPreferences() {
        assertEquals(6, AppTheme.entries.map { it.title }.distinct().size)
        for (choice in AppTheme.entries) {
            val options = Options(theme = choice.name, debug = false, quality = 64)
            val saved = json.decodeFromString<Options>(json.encodeToString(options))
            assertEquals(choice, saved.palette())
            assertEquals(options, saved)
        }
    }

    @Test fun foregroundAndFocusContrast() {
        fun check(theme: AppTheme, a: Color, b: Color) {
            val x = a.luminance()
            val y = b.luminance()
            val ratio = (maxOf(x, y) + .05f) / (minOf(x, y) + .05f)
            assertTrue("$theme $a / $b = $ratio", ratio >= 4.5f)
        }
        for (t in AppTheme.entries) {
            for (bg in listOf(t.background, t.panel, t.rail, t.glow)) {
                check(t, t.text, bg)
                check(t, t.secondary, bg)
                check(t, t.accent, bg)
            }
            check(t, t.accent, t.onAccent)
            check(t, t.accent, t.selected)
        }
    }
}
