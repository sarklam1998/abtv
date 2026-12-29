package com.sarklam.abtv.network

import java.net.URLEncoder
import java.security.MessageDigest

object Wbi {
    private val positions = intArrayOf(46,47,18,2,53,8,23,32,15,50,10,31,58,3,45,35,
        27,43,5,49,33,9,42,19,29,28,14,39,12,38,41,13)
    fun mix(img: String, sub: String): String {
        val src = img + sub
        require(src.length >= 64)
        return positions.map { src[it] }.joinToString("")
    }
    fun encode(s: String): String = URLEncoder.encode(s, "UTF-8")
        .replace("+", "%20").replace("%7E", "~")
    fun query(params: Map<String, String>, mix: String, now: Long): String {
        val q = (params + ("wts" to now.toString())).toSortedMap().entries.joinToString("&") {
            encode(it.key) + "=" + encode(it.value.filterNot { c -> c in "!'()*" })
        }
        val digest = MessageDigest.getInstance("MD5").digest((q + mix).toByteArray())
        return q + "&w_rid=" + digest.joinToString("") { "%02x".format(it) }
    }
}
