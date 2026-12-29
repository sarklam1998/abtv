package com.sarklam.abtv

import android.media.MediaCodecList
import androidx.media3.common.MimeTypes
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

private const val API = "https://api.bilibili.com/x/"
private const val LOGIN = "https://passport.bilibili.com/x/passport-login/web/qrcode/"
const val UA = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
const val REFERER = "https://www.bilibili.com/"

fun Throwable.display() = when (this) {
    is ApiError -> message.orEmpty()
    is IOException -> "网络连接失败，请检查网络后重试"
    else -> "暂时无法读取数据，请稍后重试"
}
suspend fun <T> attempt(block: suspend () -> T): Result<T> = try {
    Result.success(block())
} catch (e: CancellationException) { throw e }
catch (e: Exception) { Result.failure(e) }

class Api(val session: Session) {
    val publicClient = OkHttpClient.Builder().connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS).addInterceptor { chain ->
            chain.proceed(chain.request().newBuilder().header("User-Agent", UA)
                .header("Referer", REFERER).build())
        }.build()
    private val client = publicClient.newBuilder().cookieJar(session).callTimeout(18, TimeUnit.SECONDS).build()
    private val visitorLock = Mutex()
    private val signingLock = Mutex()
    private var mix = ""
    private var expires = 0L

    private suspend fun raw(url: String): JsonObject = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(url).build()
        for (retry in 0..2) {
            ensureActive()
            try {
                client.newCall(req).execute().use {
                    if (!it.isSuccessful) throw IOException("HTTP ${it.code}")
                    return@withContext json.parseToJsonElement(it.body!!.string()).jsonObject
                }
            } catch (e: Exception) {
                if (retry == 2 || (e !is IOException && e !is SerializationException)) throw e
                delay(350L * (retry + 1))
            }
        }
        throw IOException()
    }
    private suspend fun visitor() = visitorLock.withLock {
        if (!session.has("buvid3")) attempt {
            session.visitor(raw(API + "frontend/finger/spi").obj("data"))
        }
        Unit
    }
    private suspend fun signing(force: Boolean) = signingLock.withLock {
        if (force || System.currentTimeMillis() >= expires) {
            val w = raw(API + "web-interface/nav").obj("data").obj("wbi_img")
            fun name(k: String) = w.str(k).substringAfterLast('/').substringBefore('.')
            mix = Wbi.mix(name("img_url"), name("sub_url"))
            expires = System.currentTimeMillis() + 3600000
        }
        mix
    }
    private suspend fun get(path: String, vararg args: Pair<String, Any>, signed: Boolean = false): JsonElement {
        visitor()
        val p = args.associate { it.first to it.second.toString() }
        val base = if (path.startsWith(LOGIN)) path else API + path
        for (i in 0..1) {
            val query = if (signed) Wbi.query(p, signing(i > 0), System.currentTimeMillis() / 1000)
                else p.entries.joinToString("&") { it.key + "=" + Wbi.encode(it.value) }
            val r = raw(if (query.isEmpty()) base else "$base?$query")
            val code = r.num("code")
            if (code == 0L) return r["data"] ?: JsonNull
            if (signed && i == 0 && code in listOf(-403L, -352L)) continue
            throw ApiError(when (code) {
                -101L -> "登录已失效，请重新扫码"
                -352L, -412L -> "请求受限，请稍后重试或扫码登录"
                else -> r.str("message").ifBlank { "接口暂时不可用" } + "（$code）"
            }, code)
        }
        throw ApiError("请求失败")
    }
    suspend fun popular(page: Int): Page {
        val d = get("web-interface/popular", "pn" to page, "ps" to 20).jsonObject
        return Page(d.array("list").videos(), d.str("no_more") != "true")
    }
    suspend fun rank(kind: Int): Page {
        val data = when (kind) {
            3 -> get("web-interface/popular/precious", "page_size" to 50, "page" to 1)
            4 -> get("web-interface/ranking/v2", "rid" to 0, "type" to "all", signed = true)
            else -> get("web-interface/popular", "pn" to 1, "ps" to 50)
        }.jsonObject.array("list")
        val metric = listOf("view", "like", "coin").getOrNull(kind)
        return Page(if (metric == null) data.videos() else data.ranked(metric))
    }
    suspend fun search(term: String, page: Int): Page {
        val d = get("web-interface/wbi/search/type", "keyword" to term, "search_type" to "video",
            "page" to page, signed = true).jsonObject
        return Page(d.array("result").videos(), page < d.num("numPages"))
    }
    suspend fun detail(id: String) = get("web-interface/view", "bvid" to id).jsonObject.detail()
    suspend fun related(id: String) = get("web-interface/archive/related", "bvid" to id).jsonArray.videos()

    private val decoders by lazy {
        MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.filterNot { it.isEncoder }
            .flatMap { it.supportedTypes.toList() }.toSet()
    }
    suspend fun play(id: String, cid: Long, qn: Int) = withContext(Dispatchers.IO) {
        get("player/wbi/playurl", "bvid" to id, "cid" to cid, "qn" to qn, "fnval" to 4048,
            "fnver" to 0, "fourk" to 1, signed = true).jsonObject.streams {
            MimeTypes.getMediaMimeType(it) in decoders
        }
    }
    suspend fun bullets(cid: Long) = withContext(Dispatchers.IO) {
        val req = Request.Builder().url("https://comment.bilibili.com/$cid.xml").build()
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
        val r = raw(API + "web-interface/nav")
        if (r.num("code") == -101L) return null
        val d = r.obj("data")
        if (d.num("mid") <= 0) throw ApiError("无法获取账号信息")
        return Account(d.num("mid"), d.str("uname"), d.str("face").secure())
    }
    suspend fun qr(): Pair<String,String> {
        val d = get(LOGIN + "generate").jsonObject
        return d.str("url") to d.str("qrcode_key")
    }
    suspend fun poll(key: String) = get(LOGIN + "poll", "qrcode_key" to key).jsonObject.num("code")
    suspend fun folders(mid: Long) = get("v3/fav/folder/created/list-all", "up_mid" to mid)
        .jsonObject.array("list").map { Folder(it.jsonObject.num("id"), it.jsonObject.str("title")) }
    suspend fun favorites(folder: Long, page: Int): Page {
        val r = get("v3/fav/resource/list", "media_id" to folder, "pn" to page, "ps" to 20).jsonObject
        return Page(r.array("medias").videos(), r.str("has_more") == "true")
    }
    suspend fun recent() = Page(get("web-interface/history/cursor", "type" to "archive", "ps" to 30)
        .jsonObject.array("list").videos())
}
