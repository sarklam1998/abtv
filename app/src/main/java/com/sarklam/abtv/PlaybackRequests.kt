package com.sarklam.abtv

import android.os.SystemClock
import com.sarklam.abtv.network.*
import kotlinx.coroutines.*

data class PlayResult(val streams: Streams, val requestMs: Long, val parseMs: Long, val preloaded: Boolean = false)

class PlaybackRequests(private val api: Api, private val scope: CoroutineScope) {
    private data class Request(val id: String, val cid: Long, val quality: Int, val codec: String, val low: Boolean)
    private data class Pending(val key: Request, val time: Long, val task: Deferred<Result<PlayResult>>)
    private var pending: Pending? = null

    private suspend fun fetch(key: Request): PlayResult {
        var request = 0L
        var parse = 0L
        val tracks = api.play(key.id, key.cid, key.quality, key.codec, key.low) { a, b ->
            request = a; parse = b
        }
        return PlayResult(tracks, request, parse)
    }

    // Only prefetch signed metadata for the current part. Never fetch media or write URLs to disk.
    fun preload(id: String, cid: Long, options: Options) {
        val key = Request(id, cid, options.startQuality(), options.codec, options.audioLow)
        clear()
        pending = Pending(key, SystemClock.elapsedRealtime(), scope.async { attempt { fetch(key) } })
    }

    fun clear() { pending?.task?.cancel(); pending = null }

    suspend fun load(id: String, cid: Long, quality: Int, options: Options): PlayResult {
        val key = Request(id, cid, quality, options.codec, options.audioLow)
        val item = pending
        pending = null
        if (item != null && item.key == key && SystemClock.elapsedRealtime() - item.time < 60_000) {
            item.task.await().getOrNull()?.let { return it.copy(preloaded = true) }
        } else item?.task?.cancel()
        return fetch(key)
    }
}
