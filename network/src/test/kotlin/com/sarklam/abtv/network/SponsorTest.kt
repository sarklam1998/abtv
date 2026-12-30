package com.sarklam.abtv.network

import org.junit.Assert.*
import org.junit.Test

class SponsorTest {
    @Test fun prefixOnly() {
        assertEquals("https://bsb.prts.cc/api/skipSegments/d70d", Endpoint.segments("BV1cv1ZzeER8"))
    }

    @Test fun filterBucketAndRejectBadSegments() {
        val data = """[{"videoID":"other","segments":[{"actionType":"skip","cid":1,"category":"sponsor","segment":[1,4]}]},
            {"videoID":"BV","segments":[
            {"actionType":"skip","cid":"1","category":"sponsor","segment":[1.235,4.5],"UUID":"A"},
            {"actionType":"skip","cid":1,"category":"sponsor","segment":[1,4],"UUID":"A"},
            {"actionType":"skip","cid":2,"category":"sponsor","segment":[1,4]},
            {"actionType":"skip","cid":1,"category":"intro","segment":[1,4]},
            {"actionType":"mute","cid":1,"category":"sponsor","segment":[1,4]},
            {"actionType":"skip","cid":1,"category":"sponsor","segment":[6,5]},
            {"actionType":"skip","cid":1,"category":"sponsor","segment":[-1,5]},
            {"actionType":"skip","cid":1,"category":"sponsor","segment":[null,5]}]}]"""
        val s = parseSegments(data, "BV", 1, setOf("sponsor")).single()
        assertEquals(SkipSegment("A","sponsor",1235,4500), s)
        assertTrue(s.active(1235,5000))
        assertFalse(s.active(4500,5000))
        assertFalse(s.active(2000,2500))
        assertTrue(parseSegments(data, "BV", 1, emptySet()).isEmpty())
    }
}
