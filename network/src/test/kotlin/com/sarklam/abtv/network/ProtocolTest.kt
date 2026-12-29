package com.sarklam.abtv.network

import org.junit.Assert.*
import org.junit.Test

class ProtocolTest {
    @Test fun signaturesStayOnApiHost() {
        val signed = Endpoint.entries.filter { it.signed }
        assertEquals(setOf(Endpoint.Search, Endpoint.Play, Endpoint.Ranking), signed.toSet())
        assertTrue(signed.all { it.url.startsWith("https://api.bilibili.com/x/") })
        assertTrue(Endpoint.Poll.url.startsWith("https://passport.bilibili.com/"))
    }

    @Test fun matchingHardwareCanOverrideAvcPreference() {
        val response = json.parseToJsonElement("""{"dash":{"video":[
            {"id":80,"baseUrl":"https://a","codecs":"avc1","width":1920},
            {"id":80,"baseUrl":"https://b","codecs":"hev1","width":1920}
        ]}}""") as kotlinx.serialization.json.JsonObject
        val stream = response.streams { it.codec == "hev1" && it.width <= 1920L }
        assertEquals("hev1", stream.pick(80).codec)
        assertThrows(ApiError::class.java) { response.streams { false } }
    }
}
