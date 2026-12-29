@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.sarklam.abtv

import com.sarklam.abtv.network.*

import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.dash.manifest.DashManifestParser
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import okhttp3.OkHttpClient
import okhttp3.HttpUrl.Companion.toHttpUrl
import java.io.IOException

// A playurl response describes two indexed ISO BMFF files. Keep the signed query string intact.
private fun String.xml() = replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
    .replace("\"", "&quot;").replace("'", "&apos;")

fun manifest(video: Track, audio: Track?, durationMs: Long) = buildString {
    append("""<MPD xmlns="urn:mpeg:dash:schema:mpd:2011" type="static" minBufferTime="PT1.5S" mediaPresentationDuration="PT${durationMs / 1000.0}S"><Period start="PT0S">""")
    for (t in listOfNotNull(video, audio)) {
        val kind = if (t === video) "video" else "audio"
        val size = if (t === video) """width="${t.width}" height="${t.height}"""" else ""
        append("""<AdaptationSet contentType="$kind" mimeType="$kind/mp4"><Representation id="${t.id}" codecs="${t.codec.xml()}" bandwidth="${t.bandwidth}" $size>""")
        append("<BaseURL>${t.urls.first().xml()}</BaseURL>")
        append("""<SegmentBase indexRange="${t.index.xml()}"><Initialization range="${t.init.xml()}"/></SegmentBase>""")
        append("</Representation></AdaptationSet>")
    }
    append("</Period></MPD>")
}

fun Streams.source(client: OkHttpClient, qn: Int): MediaSource {
    val video = pick(qn)
    val tracks = listOfNotNull(video, audio)
    val urls = tracks.associate { it.urls.first().toHttpUrl() to it.urls }
    val cdn = client.newBuilder().addInterceptor { chain ->
        val request = chain.request()
        val choices = urls[request.url] ?: listOf(request.url.toString())
        for ((i, url) in choices.withIndex()) {
            if (chain.call().isCanceled()) throw IOException("cancelled")
            try {
                val response = chain.proceed(request.newBuilder().url(url).build())
                if (response.isSuccessful || i == choices.lastIndex) return@addInterceptor response
                response.close()
            } catch (e: IOException) {
                if (i == choices.lastIndex) throw e
            }
        }
        throw IOException()
    }.build()
    val factory = OkHttpDataSource.Factory(cdn)
    val range = Regex("\\d+-\\d+")
    if (lengthMs > 0 && tracks.all { it.init.matches(range) && it.index.matches(range) }) {
        val data = manifest(video, audio, lengthMs).byteInputStream()
        val mpd = DashManifestParser().parse(Uri.parse(video.urls.first()), data)
        return DashMediaSource.Factory(factory).createMediaSource(mpd)
    }
    val files = tracks.map { ProgressiveMediaSource.Factory(factory).createMediaSource(MediaItem.fromUri(it.urls.first())) }
    return MergingMediaSource(*files.toTypedArray())
}
