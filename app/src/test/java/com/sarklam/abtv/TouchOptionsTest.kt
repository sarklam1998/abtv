package com.sarklam.abtv

import com.sarklam.abtv.network.*
import kotlinx.serialization.encodeToString
import org.junit.Assert.*
import org.junit.Test

class TouchOptionsTest {
    @Test fun newPreferencesAreOptInAndSurviveRestart() {
        val old = json.decodeFromString<Options>("""{"quality":80,"theme":"Forest"}""")
        assertEquals(0, old.skipMode)
        assertEquals(80, old.startQuality(true))
        val changed = old.copy(skipMode = 2, skipTypes = setOf("sponsor", "intro"), cellularQuality = 32)
        val saved = json.decodeFromString<Options>(json.encodeToString(changed))
        assertEquals(changed, saved)
        assertEquals(32, saved.startQuality(true))
        assertEquals(80, saved.startQuality(false))
    }
    @Test fun swipeBoundsAndResponsiveGrid() {
        assertEquals(0L, swipeTarget(100L, -.5f, 10000L))
        assertEquals(9000L, swipeTarget(6000L, 1f, 9000L))
        assertEquals(61000L, swipeTarget(1000L, .5f, 600000L))
        assertEquals(2, gridColumns(390, 5))
        assertEquals(3, gridColumns(768, 5))
        assertEquals(5, gridColumns(1280, 5))
    }
    @Test fun filterBeforeDedupe() {
        val lines = listOf(Bullet(0,0,0xff00,"ok"), Bullet(1,1,0xffffff,"ok"),
            Bullet(2,2,0xffffff,"foo!"), Bullet(3,3,0xffffff,"bar!"))
        val options = Options(blockColor = true, hideRepeats = true, blockedWords = "foo， bar")
        assertEquals(listOf(lines[1]), options.filterBullets(lines))
    }
}
