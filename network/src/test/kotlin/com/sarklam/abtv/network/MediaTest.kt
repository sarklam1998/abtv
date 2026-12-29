package com.sarklam.abtv.network

import org.junit.Assert.*
import org.junit.Test
import okhttp3.*
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicInteger

class MediaTest {
    private val track = Track(80, listOf("https://a.bilivideo.com/upgcxcode/x?a=a%2Bb&b=2"),
        "avc1", 1000, "0-9", "10-15", 1280, 720)

    @Test fun mirrorsPreserveQueryAndNeverRewriteRelay() {
        assertEquals(3, track.nodes().size)
        assertTrue(track.nodes().all { it.encodedQuery == "a=a%2Bb&b=2" })
        assertEquals(1, track.copy(urls = listOf(track.urls.first() + "&os=mcdn")).nodes().size)
        assertEquals(1, track.copy(urls = listOf("https://a.akamaized.net/upgcxcode/x")).nodes().size)
    }

    @Test fun rangesAreCheckedBeforeHandingBytesToPlayer() {
        assertFalse(validRange("bytes=8-12", 200, null))
        assertFalse(validRange("bytes=8-12", 206, "bytes 0-12/100"))
        assertTrue(validRange("bytes=8-12", 206, "bytes 8-12/100"))
        assertTrue(validRange("bytes=8-", 206, "bytes 8-19/20"))
    }

    @Test fun failedNodeIsNotRetriedForEverySegment() {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val hits = AtomicInteger()
        server.createContext("/") { x ->
            val bad = x.requestURI.path == "/bad"
            if (bad) hits.incrementAndGet()
            val h = x.requestHeaders
            val ok = h.getFirst("Referer") == REFERER && h.getFirst("User-Agent") == UA &&
                h.getFirst("Range") == "bytes=8-10" && h.getFirst("Cookie") == null
            x.responseHeaders.set("Content-Range", "bytes 8-10/11")
            x.sendResponseHeaders(if (!ok) 403 else if (bad) 200 else 206, 3)
            x.responseBody.use { it.write("abc".toByteArray()) }
        }
        server.start()
        try {
            val base = "http://127.0.0.1:${server.address.port}"
            val t = track.copy(urls = listOf("$base/bad", "$base/good"))
            val client = OkHttpClient().mediaClient(listOf(t), false)
            repeat(2) {
                val req = Request.Builder().url(t.urls.first()).header("Range", "bytes=8-10").build()
                client.newCall(req).execute().use { assertEquals("abc", it.body!!.string()) }
            }
            assertEquals(1, hits.get())
        } finally { server.stop(0) }
    }
}
