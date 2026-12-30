package com.sarklam.abtv

import com.sarklam.abtv.network.*
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.*
import org.junit.Test

class OptionsTest {
    @Test fun upgradePreferencesAndDebugSwitch() {
        val old = json.decodeFromString<Options>("""{"debug":false}""")
        assertFalse(old.debug)
        assertEquals(UpdateRoute.Direct, UpdateRoute.saved(old.updateHost))
        for (route in UpdateRoute.entries) {
            val saved = old.copy(updateHost = route.host)
            assertEquals(saved, json.decodeFromString<Options>(json.encodeToString(saved)))
        }
    }

    @Test fun previousPreferencesSurviveUpgrade() {
        val old = json.decodeFromString<Options>("""{"quality":64,"opacity":25,"bullets":false}""")
        assertEquals(64, old.startQuality())
        assertTrue(old.debug)
        assertFalse(old.bullets)
        val changed = old.copy(debug = false, codec = "hev", quickStart = true, backward = 5, forward = 30)
        assertEquals(changed, json.decodeFromString<Options>(json.encodeToString(changed)))
        assertEquals(32, changed.startQuality())
        assertEquals(16, changed.copy(quality = 16).startQuality())
        assertEquals(-5000L, changed.seekMs(-1))
        assertEquals(30000L, changed.seekMs(1))
    }
    @Test fun preferencesRespectDecodersAndAudioBitrate() {
        val data = json.parseToJsonElement("""{"dash":{"video":[
            {"id":80,"codecs":"avc1","baseUrl":"https://a"},
            {"id":80,"codecs":"hvc1","baseUrl":"https://b"}],
            "audio":[{"codecs":"mp4a","bandwidth":64,"baseUrl":"https://c"},
            {"codecs":"mp4a","bandwidth":128,"baseUrl":"https://d"}]}}""").jsonObject
        val low = data.streams("hev", true) { true }
        assertEquals("hvc1", low.pick(80).codec)
        assertEquals(64L, low.audio!!.bandwidth)
        val fallback = data.streams("hev", false) { it.codec.startsWith("avc") }
        assertEquals("avc1", fallback.pick(80).codec)
        assertEquals(128L, fallback.audio!!.bandwidth)
    }
}
