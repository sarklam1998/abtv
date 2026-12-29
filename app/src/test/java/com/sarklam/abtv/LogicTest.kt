package com.sarklam.abtv

import kotlinx.serialization.json.jsonObject
import org.junit.Assert.*
import org.junit.Test

class LogicTest {
    @Test fun signingVector() {
        val s = "0123456789abcdef".repeat(2)
        val mix = Wbi.mix(s, s)
        assertEquals("ef225870f2afa3d3bb5119a3dce7c69d", mix)
        assertEquals("a=%E4%B8%AD%20%E6%96%87&b=ab&wts=1700000000&w_rid=ad746fc8183dab5a6cc41e72e65036c8",
            Wbi.query(mapOf("b" to "a'!*()b", "a" to "中 文"), mix, 1700000000))
    }
    @Test fun durationAndViews() {
        assertEquals("00:00", clock(-1))
        assertEquals("59:59", clock(3599))
        assertEquals("1:00:01", clock(3601))
        assertEquals("1.2万", count(12000))
        assertEquals("2.0亿", count(200000000))
    }
    @Test fun searchShape() {
        val v = json.parseToJsonElement("""{"bvid":"BVabc","title":"<em class=\"keyword\">云</em>&amp;海",
            "pic":"//img.test/c","duration":"12:34","play":3487,"author":"探索"}""").jsonObject.video()
        assertEquals(Video("BVabc", "云&海", "https://img.test/c", "探索", 3487, "12:34"), v)
    }
    @Test fun detailAndProgress() {
        val d = json.parseToJsonElement("""{"bvid":"BVabc","duration":80,"owner":{"name":"up"},
            "pages":[{"cid":9000000000,"part":"开篇","duration":46},{"cid":2,"duration":34}]}""").jsonObject.detail()
        assertEquals(9000000000L, d.parts[0].cid)
        assertEquals("01:20", d.video.length)
        val w = Watched(d.video, 2, 1, 5000, 34000)
        assertEquals(5000L, w.resume)
        assertEquals(0L, w.copy(ms = 33980).resume)
    }
    @Test fun dashSelection() {
        val d = json.parseToJsonElement("""{"dash":{"duration":100,"audio":[{"baseUrl":"https://a"}],
            "video":[{"id":80,"codecs":"av01","baseUrl":"https://v"},
            {"id":64,"codecs":"hev1","baseUrl":"https://h"},
            {"id":64,"codecs":"avc1","base_url":"http://v","backup_url":["https://b"],
             "segment_base":{"initialization":"0-9","index_range":"10-25"}}]}}""").jsonObject
        val streams = d.streams { it != "av01" }
        assertEquals(100000L, streams.lengthMs)
        assertEquals(listOf("https://v","https://b"), streams.pick(80).urls)
        assertEquals("10-25", streams.pick(16).index)
        assertNotNull(streams.audio)
    }
    @Test fun timedBullets() {
        val bullets = parseBullets("""<i><d p="3.5,1,25,255">A&amp;B</d><d p="bad">X</d><d p="1">早</d></i>""")
        assertEquals(2, bullets.size)
        assertEquals(3500L, bullets.last().ms)
        assertEquals("A&B", bullets.last().text)
        assertEquals(255, bullets.last().color)
    }
}
