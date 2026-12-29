@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.sarklam.abtv

import android.content.Context
import androidx.media3.common.MimeTypes
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import com.sarklam.abtv.network.Track

// Keep platform audio codecs. For video, try the next hardware decoder on init failure.
private val decoders = MediaCodecSelector { mime, secure, tunneling ->
    val available = MediaCodecSelector.DEFAULT.getDecoderInfos(mime, secure, tunneling)
    if (MimeTypes.isVideo(mime)) available.filter { it.hardwareAccelerated } else available
}

fun supportsVideo(track: Track): Boolean {
    val mime = MimeTypes.getMediaMimeType(track.codec) ?: return false
    return runCatching {
        MimeTypes.isVideo(mime) && decoders.getDecoderInfos(mime, false, false).any {
            track.width <= 0 || track.height <= 0 ||
                it.isVideoSizeAndRateSupportedV21(track.width.toInt(), track.height.toInt(), track.fps)
        }
    }.getOrDefault(false)
}

fun hardwareRenderers(context: Context) = DefaultRenderersFactory(context)
    .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF)
    .setMediaCodecSelector(decoders)
    .setEnableDecoderFallback(true)
