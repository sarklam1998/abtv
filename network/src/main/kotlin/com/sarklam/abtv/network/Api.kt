package com.sarklam.abtv.network

import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.*
import okhttp3.*
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.zip.Inflater
import java.util.zip.InflaterInputStream

interface ApiSession : CookieJar {
    fun has(key: String): Boolean
    fun visitor(spi: JsonObject)
    fun clear()
}

fun Throwable.display() = when (this) {
    is ApiError -> message.orEmpty()
    is IOException -> "网络连接失败"
    else -> "暂时无法读取数据"
}
suspend fun <T> attempt(block: suspend () -> T): Result<T> = try {
    Result.success(block())
} catch (e: CancellationException) { throw e }
catch (e: Exception) { Result.failure(e) }

class Api(val session: ApiSession, private val playable: (Track) -> Boolean) {
    val publicClient = OkHttpClient.Builder().connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS).addInterceptor { chain ->
            chain.proceed(chain.request().newBuilder().header("User-Agent", UA)
                .header("Referer", REFERER).build())
        }.build()
    private val client = publicClient.newBuilder().cookieJar(session).callTimeout(9, TimeUnit.SECONDS).build()
    private val visitorLock = Mutex()
    private val signingLock = Mutex()
    private var mix = ""
    private var expires = 0L

    private suspend fun raw(url: String, bootstrap: Boolean = false): JsonObject = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(url).build()
        val retries = if (bootstrap) 0 else 1
        for (retry in 0..retries) {
            ensureActive()
            try {
                val call = client.newCall(req)
                if (bootstrap) call.timeout().timeout(5, TimeUnit.SECONDS)
                call.execute().use {
                    if (!it.isSuccessful) throw IOException("HTTP ${it.code}")
                    return@withContext json.parseToJsonElement(it.body!!.string()).jsonObject
                }
            } catch (e: Exception) {
                if (retry == retries || (e !is IOException && e !is SerializationException)) throw e
                delay(350L * (retry + 1))
            }
        }
        throw IOException()
    }
    private var retryVisitorAt = 0L
    private suspend fun visitor() = visitorLock.withLock {
        if (!session.has("buvid3") && System.currentTimeMillis() >= retryVisitorAt) attempt {
            retryVisitorAt = System.currentTimeMillis() + 60_000
            session.visitor(raw(Endpoint.Visitor.url, bootstrap = true).obj("data"))
        }
        Unit
    }
    private suspend fun signing(force: Boolean) = signingLock.withLock {
        if (force || System.currentTimeMillis() >= expires) {
            val w = raw(Endpoint.Nav.url).obj("data").obj("wbi_img")
            fun name(k: String) = w.str(k).substringAfterLast('/').substringBefore('.')
            mix = Wbi.mix(name("img_url"), name("sub_url"))
            expires = System.currentTimeMillis() + 7_200_000
        }
        mix
    }
    private suspend fun get(endpoint: Endpoint, vararg args: Pair<String, Any>): JsonElement {
        visitor()
        val p = args.associate { it.first to it.second.toString() }
        val base = endpoint.url
        val signed = endpoint.signed
        for (i in 0..1) {
            val params = if (endpoint == Endpoint.Play) p + playbackFields() else p
            val query = if (signed) Wbi.query(params, signing(i > 0), System.currentTimeMillis() / 1000)
                else p.entries.joinToString("&") { it.key + "=" + Wbi.encode(it.value) }
            val r = raw(if (query.isEmpty()) base else "$base?$query")
            val code = r.num("code")
            if (code == 0L) return r["data"] ?: JsonNull
            if (signed && i == 0 && code in listOf(-403L, -351L, -352L)) continue
            throw ApiError(when (code) {
                -101L -> "登录已失效"
                -351L, -352L, -412L -> "请求受限"
                else -> r.str("message").ifBlank { "接口暂时不可用" } + "（$code）"
            }, code)
        }
        throw ApiError("请求失败")
    }
    suspend fun popular(page: Int): Page {
        val d = get(Endpoint.Popular, "pn" to page, "ps" to 20).jsonObject
        return Page(d.array("list").videos(), d.str("no_more") != "true")
    }
    suspend fun rank(kind: Int): Page {
        val data = when (kind) {
            3 -> get(Endpoint.Precious, "page_size" to 50, "page" to 1)
            4 -> get(Endpoint.Ranking, "rid" to 0, "type" to "all")
            else -> get(Endpoint.Popular, "pn" to 1, "ps" to 50)
        }.jsonObject.array("list")
        val metric = listOf("view", "like", "coin").getOrNull(kind)
        return Page(if (metric == null) data.videos() else data.ranked(metric))
    }
    suspend fun search(term: String, page: Int): Page {
        val d = get(Endpoint.Search, "keyword" to term, "search_type" to "video",
            "page" to page, "pagesize" to 20, "order" to "totalrank").jsonObject
        return Page(d.array("result").videos(), page < d.num("numPages"))
    }
    suspend fun detail(id: String) = get(Endpoint.View, "bvid" to id, "_" to System.currentTimeMillis()).jsonObject.detail()
    suspend fun related(id: String) = get(Endpoint.Related, "bvid" to id).jsonArray.videos()

    suspend fun play(id: String, cid: Long, qn: Int, codec: String, audioLow: Boolean,
                     timed: (Long, Long) -> Unit) = withContext(Dispatchers.IO) {
        val start = System.nanoTime()
        val response = get(Endpoint.Play, "bvid" to id, "cid" to cid, "qn" to qn, "fnval" to 4048,
            "fnver" to 0, "fourk" to 1, "voice_balance" to 0, "web_location" to 1315873,
            *if (session.has("SESSDATA")) emptyArray() else arrayOf("try_look" to 1)
        ).jsonObject
        val received = System.nanoTime()
        val tracks = response.streams(codec, audioLow, playable)
        timed((received - start) / 1_000_000, (System.nanoTime() - received) / 1_000_000)
        tracks
    }
    // Third-party lookup is optional and never shares Bilibili login state.
    private val segmentClient = OkHttpClient.Builder().callTimeout(5, TimeUnit.SECONDS)
        .followRedirects(false).cookieJar(CookieJar.NO_COOKIES).build()

    suspend fun segments(bvid: String, cid: Long, categories: Set<String>) = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(Endpoint.segments(bvid)).header("Accept", "application/json").build()
        segmentClient.newCall(request).execute().use { response ->
            if (response.code != 200) return@use emptyList<SkipSegment>()
            val body = response.body ?: return@use emptyList<SkipSegment>()
            if (body.source().request(2_097_153)) return@use emptyList<SkipSegment>()
            parseSegments(body.string(), bvid, cid, categories)
        }
    }

    suspend fun bullets(cid: Long) = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(Endpoint.comments(cid)).build()
        val bytes = publicClient.newCall(req).execute().use {
            if (!it.isSuccessful) throw IOException()
            it.body!!.bytes()
        }
        val xml = if (bytes.take(32).contains('<'.code.toByte())) bytes.decodeToString()
            else InflaterInputStream(bytes.inputStream(), Inflater(true)).bufferedReader().use { it.readText() }
        parseBullets(xml)
    }
    suspend fun account(): Account? {
        if (!session.has("SESSDATA")) return null
        val r = raw(Endpoint.Nav.url)
        if (r.num("code") == -101L) return null
        val d = r.obj("data")
        if (d.num("mid") <= 0) throw ApiError("无法获取账号信息")
        return Account(d.num("mid"), d.str("uname"), d.str("face").secure())
    }
    suspend fun qr(): Pair<String,String> {
        val d = get(Endpoint.Generate).jsonObject
        return d.str("url") to d.str("qrcode_key")
    }
    suspend fun poll(key: String) = get(Endpoint.Poll, "qrcode_key" to key).jsonObject.num("code")
    suspend fun folders(mid: Long) = get(Endpoint.Folders, "up_mid" to mid)
        .jsonObject.array("list").map { Folder(it.jsonObject.num("id"), it.jsonObject.str("title")) }
    suspend fun favorites(folder: Long, page: Int): Page {
        val r = get(Endpoint.Favorites, "media_id" to folder, "pn" to page, "ps" to 20).jsonObject
        return Page(r.array("medias").videos(), r.str("has_more") == "true")
    }
    suspend fun recent() = Page(get(Endpoint.History, "type" to "archive", "ps" to 30)
        .jsonObject.array("list").videos())
}
