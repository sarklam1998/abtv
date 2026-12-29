package com.sarklam.abtv.network

import okhttp3.*
import okhttp3.HttpUrl.Companion.toHttpUrl
import okio.ForwardingSource
import okio.buffer
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

// Never transplant relay or Akamai signatures. Keep the server's complete backup URLs first.
internal fun Track.nodes(): List<HttpUrl> {
    val originals = urls.map { it.toHttpUrl() }
    val u = originals.first()
    if (!u.host.endsWith(".bilivideo.com") || "mcdn" in u.host || u.queryParameter("os") == "mcdn" ||
        "/upgcxcode/" !in u.encodedPath || "/v1/resource/" in u.encodedPath) return originals
    val mirrors = if ("ov." in u.host) listOf("cosov", "aliov") else listOf("ali", "hw")
    return (originals + mirrors.map { u.newBuilder().host("upos-sz-mirror$it.bilivideo.com").build() }).distinct()
}

internal fun validRange(range: String?, status: Int, content: String?): Boolean {
    if (range == null) return status == 200 || status == 206
    val from = range.substringAfter('=').substringBefore('-').toLongOrNull() ?: return false
    val end = range.substringAfter('-').toLongOrNull()
    val parts = content?.let { Regex("""bytes (\d+)-(\d+)/(\d+|\*)""").matchEntire(it)?.groupValues } ?: return false
    val last = parts[2].toLongOrNull() ?: return false
    return status == 206 && parts[1].toLongOrNull() == from && last >= from &&
        (end == null || last == end || last + 1 == parts[3].toLongOrNull())
}

private class Route(val urls: List<HttpUrl>, backup: Boolean) {
    val preferred = AtomicInteger(if (backup && urls.size > 1) 1 else 0)
    fun failed(index: Int) { preferred.compareAndSet(index, (index + 1) % urls.size) }
}

// Media3 retries a failed body read with a new Range request. Remember which node failed.
fun OkHttpClient.mediaClient(tracks: List<Track>, backup: Boolean, ipv4: Boolean = false,
    official: Boolean = true, selected: (Boolean, String) -> Unit = { _, _ -> }): OkHttpClient {
    val routes = tracks.associate { it.urls.first().toHttpUrl() to Route(if (official) it.nodes() else it.urls.map { url -> url.toHttpUrl() }, backup) }
    val builder = newBuilder()
    if (ipv4) builder.dns(object : Dns {
        override fun lookup(hostname: String) = Dns.SYSTEM.lookup(hostname).filterIsInstance<java.net.Inet4Address>()
    })
    return builder.cookieJar(CookieJar.NO_COOKIES).cache(null)
        .connectTimeout(4, TimeUnit.SECONDS).readTimeout(5, TimeUnit.SECONDS)
        .protocols(listOf(Protocol.HTTP_1_1)).retryOnConnectionFailure(false)
        .addInterceptor { chain ->
            val request = chain.request()
            val route = routes[request.url] ?: throw IOException("Unknown media track")
            val start = route.preferred.get()
            for (offset in route.urls.indices) {
                if (chain.call().isCanceled()) throw IOException("Cancelled")
                val i = (start + offset) % route.urls.size
                try {
                    val response = chain.proceed(request.newBuilder().url(route.urls[i])
                        .header("User-Agent", UA).header("Referer", REFERER)
                        .header("Accept-Encoding", "identity").build())
                    try {
                        if (!validRange(request.header("Range"), response.code, response.header("Content-Range")) ||
                            response.peekBody(1).contentLength() == 0L) throw IOException("Invalid media response")
                        val body = response.body!!
                        val guarded = object : ResponseBody() {
                            private val input = object : ForwardingSource(body.source()) {
                                override fun read(sink: okio.Buffer, byteCount: Long): Long = try {
                                    super.read(sink, byteCount)
                                } catch (e: IOException) {
                                    if (!chain.call().isCanceled()) route.failed(i)
                                    throw e
                                }
                            }.buffer()
                            override fun source() = input
                            override fun contentType() = body.contentType()
                            override fun contentLength() = body.contentLength()
                        }
                        route.preferred.set(i)
                        selected(request.url == tracks.first().urls.first().toHttpUrl(), response.request.url.host)
                        return@addInterceptor response.newBuilder().body(guarded).build()
                    } catch (e: IOException) {
                        response.close()
                        throw e
                    }
                } catch (e: IOException) {
                    route.failed(i)
                    if (offset == route.urls.lastIndex) throw e
                }
            }
            throw IOException("No media nodes")
        }.build()
}
