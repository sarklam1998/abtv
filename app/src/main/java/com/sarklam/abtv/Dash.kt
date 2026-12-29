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

fun Streams.source(client: OkHttpClient, qn: Int, recovery: Boolean, options: Options, node: (Boolean, String) -> Unit): MediaSource {
    val video = pick(qn)
    val tracks = listOfNotNull(video, audio)
    val cdn = client.mediaClient(tracks, recovery, options.ipv4, options.official, node)
    val factory = OkHttpDataSource.Factory(cdn)
    val range = Regex("\\d+-\\d+")
    if (!recovery && lengthMs > 0 && tracks.all { it.init.matches(range) && it.index.matches(range) }) {
        val data = manifest(video, audio, lengthMs).byteInputStream()
        val mpd = DashManifestParser().parse(Uri.parse(video.urls.first()), data)
        return DashMediaSource.Factory(factory).createMediaSource(mpd)
    }
    // A direct fragmented MP4 source can recover when a CDN serves unusable DASH indexes.
    val files = tracks.map { ProgressiveMediaSource.Factory(factory).createMediaSource(MediaItem.fromUri(it.urls.first())) }
    return MergingMediaSource(*files.toTypedArray())
}
