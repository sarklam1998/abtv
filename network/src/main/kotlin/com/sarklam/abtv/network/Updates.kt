package com.sarklam.abtv.network

import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*
import okhttp3.*

private const val RELEASES = "https://github.com/sarklam1998/abtv/releases/"
private const val MAX_APK = 160L * 1024 * 1024

enum class UpdateRoute(val host: String) {
    Direct(""), Ddlc("gh.ddlc.top"), Vip("ghproxy.vip"), Net("ghproxy.net");

    val title get() = host.ifEmpty { "GitHub 直连" }
    internal fun url(relative: String) =
        (if (this == Direct) "" else "https://$host/") + RELEASES + relative

    companion object {
        fun saved(host: String) = entries.firstOrNull { it.host == host } ?: Direct
    }
}

@ConsistentCopyVisibility
data class ReleaseApk internal constructor(val version: String, val abi: String, val digest: String) {
    val name get() = "abtv-$version-$abi.apk"
    internal val directory get() = "download/v$version/"
}

data class AppRelease(val apk: ReleaseApk, val code: Long) {
    fun newerThan(version: String, installed: Long) = apk.version >= version && code > installed
}

internal fun parseChecksums(text: String, supported: List<String>): ReleaseApk {
    val line = Regex("""([a-fA-F0-9]{64})\s+\*?abtv-([0-9]\.[0-9]\.[0-9])-(arm64-v8a|armeabi-v7a)\.apk""")
    val packages = text.lineSequence().filter { it.isNotBlank() }.map {
        val (hash, version, abi) = requireNotNull(line.matchEntire(it.trim())).destructured
        ReleaseApk(version, abi, hash.lowercase())
    }.toList()
    require(packages.map { it.version }.distinct().size == 1 && packages.map { it.abi }.distinct().size == packages.size)
    return supported.firstNotNullOfOrNull { abi -> packages.find { it.abi == abi } }
        ?: throw IOException("Unsupported ABI")
}

class ReleaseUnavailable : IOException()

class UpdateClient(private val http: OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(6, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS)
    .followSslRedirects(false).cookieJar(CookieJar.NO_COOKIES).build()) {

    private fun call(route: UpdateRoute, relative: String, seconds: Long): Call {
        val request = Request.Builder().url(route.url(relative)).header("User-Agent", "ABTV-Android")
            .header("Cache-Control", "no-cache").build()
        return http.newCall(request).apply { timeout().timeout(seconds, TimeUnit.SECONDS) }
    }

    private fun metadata(route: UpdateRoute, path: String) = call(route, path, 15).execute().use {
        if (it.code == 404) throw ReleaseUnavailable()
        val body = it.body ?: throw IOException()
        if (it.code != 200 || body.source().request(16385)) throw IOException()
        body.string()
    }

    // Release assets work on mirrors that do not proxy api.github.com. Pin both later requests to the tag.
    suspend fun check(route: UpdateRoute, supported: List<String>) = withContext(Dispatchers.IO) {
        val apk = parseChecksums(metadata(route, "latest/download/SHA256SUMS"), supported)
        ensureActive()
        val code = metadata(route, apk.directory + "build.number").trim().toLong()
        require(code in 1..2_100_000_000L)
        AppRelease(apk, code)
    }

    suspend fun download(route: UpdateRoute, apk: ReleaseApk, output: File,
                         progress: (Long, Long) -> Unit) = withContext(Dispatchers.IO) {
        val digest = MessageDigest.getInstance("SHA-256")
        call(route, apk.directory + apk.name, 300).execute().use { response ->
            val body = response.body ?: throw IOException()
            val size = body.contentLength()
            if (response.code != 200 || size > MAX_APK || size == 0L) throw IOException()
            var count = 0L
            val bytes = ByteArray(64 * 1024)
            output.outputStream().buffered().use { file ->
                val stream = body.byteStream()
                while (true) {
                    ensureActive()
                    val read = stream.read(bytes)
                    if (read < 0) break
                    count += read
                    if (count > MAX_APK) throw IOException()
                    file.write(bytes, 0, read)
                    digest.update(bytes, 0, read)
                    progress(count, size)
                }
            }
            require(count > 0 && (size < 0 || count == size))
            require(digest.digest().joinToString("") { "%02x".format(it) } == apk.digest)
        }
    }
}
