package com.sarklam.abtv

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Locale

val json = Json { ignoreUnknownKeys = true }
fun JsonObject.str(k: String) = (get(k) as? JsonPrimitive)?.contentOrNull.orEmpty()
fun JsonObject.num(k: String) = str(k).toLongOrNull() ?: 0L
fun JsonObject.obj(k: String) = get(k) as? JsonObject ?: JsonObject(emptyMap())
fun JsonObject.array(k: String) = get(k) as? JsonArray ?: JsonArray(emptyList())
fun String.secure() = when {
    startsWith("//") -> "https:$this"
    startsWith("http://") -> "https:" + substring(5)
    startsWith("https://") -> this
    else -> ""
}
fun clock(seconds: Long): String {
    val s = seconds.coerceAtLeast(0)
    return (if (s >= 3600) "%d:".format(s / 3600) else "") +
        String.format(Locale.ROOT, "%02d:%02d", s / 60 % 60, s % 60)
}
fun count(n: Long) = when {
    n >= 100000000 -> String.format(Locale.ROOT, "%.1f亿", n / 1e8)
    n >= 10000 -> String.format(Locale.ROOT, "%.1f万", n / 1e4)
    else -> n.toString()
}
private val tags = Regex("</?em[^>]*>", RegexOption.IGNORE_CASE)
private fun String.clean() = replace(tags, "").replace("&quot;", "\"").replace("&#39;", "'")
    .replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&").trim()

@Serializable
data class Video(val id: String, val title: String, val image: String, val creator: String,
                 val views: Long, val length: String)
@Serializable
data class Watched(val video: Video, val cid: Long, val part: Int, val ms: Long, val total: Long) {
    val resume get() = if (ms > 0 && (total <= 0 || ms + 3000 < total)) ms else 0L
}
data class Part(val cid: Long, val title: String, val seconds: Long)
data class Detail(val video: Video, val desc: String, val likes: Long, val coins: Long,
                  val comments: Long, val parts: List<Part>)
data class Account(val mid: Long, val name: String, val avatar: String)
data class Folder(val id: Long, val name: String)
data class Page(val videos: List<Video>, val more: Boolean = false)

fun JsonObject.video(): Video {
    val duration = str("duration")
    val id = str("bvid").ifEmpty { obj("history").str("bvid") }
    return Video(id, str("title").clean(), str("pic").ifEmpty { str("cover") }.secure(),
        obj("owner").str("name").ifBlank { str("author") }.ifBlank { str("author_name") }
            .ifBlank { obj("upper").str("name") },
        obj("stat").num("view").takeIf { it != 0L } ?: num("play").takeIf { it != 0L }
            ?: obj("cnt_info").num("play"),
        if (':' in duration) duration else clock(num("duration")))
}
fun JsonArray.videos() = filterIsInstance<JsonObject>().map { it.video() }
    .filter { it.id.startsWith("BV") && it.title.isNotBlank() }.distinctBy { it.id }

fun JsonArray.ranked(metric: String) = JsonArray(filterIsInstance<JsonObject>()
    .sortedByDescending { it.obj("stat").num(metric) }).videos()

fun JsonObject.detail(): Detail {
    val pages = array("pages").map {
        val p = it.jsonObject
        Part(p.num("cid"), p.str("part"), p.num("duration"))
    }.ifEmpty { listOf(Part(num("cid"), str("title"), num("duration"))) }
    val stats = obj("stat")
    return Detail(video(), str("desc"), stats.num("like"), stats.num("coin"),
        stats.num("danmaku"), pages)
}

val qualities = linkedMapOf(16 to "360P", 32 to "480P", 64 to "720P", 74 to "720P 60",
    80 to "1080P", 112 to "1080P+", 116 to "1080P 60", 120 to "4K", 125 to "HDR",
    126 to "杜比视界", 127 to "8K")
val speeds = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)
fun qualityName(id: Int) = qualities[id] ?: "画质 $id"
data class Track(val id: Int, val urls: List<String>, val codec: String, val bandwidth: Long,
                 val init: String, val index: String, val width: Long, val height: Long)
data class Streams(val lengthMs: Long, val videos: List<Track>, val audio: Track?) {
    fun pick(target: Int): Track {
        val choices = videos.sortedBy { it.id }
        return choices.lastOrNull { it.id <= target } ?: choices.first()
    }
}

private fun JsonObject.track(): Track? {
    val base = str("baseUrl").ifBlank { str("base_url") }
    val backup = array("backupUrl").ifEmpty { array("backup_url") }
    val urls = (listOf(base) + backup.mapNotNull { (it as? JsonPrimitive)?.contentOrNull })
        .map { it.secure() }.filter { it.isNotBlank() }.distinct().sortedBy { "mcdn." in it }
    if (urls.isEmpty()) return null
    val seg = obj("SegmentBase").ifEmpty { obj("segment_base") }
    return Track(num("id").toInt(), urls, str("codecs"), num("bandwidth"),
        seg.str("Initialization").ifEmpty { seg.str("initialization") },
        seg.str("indexRange").ifEmpty { seg.str("index_range") }, num("width"), num("height"))
}

fun JsonObject.streams(supported: (String) -> Boolean): Streams {
    val dash = obj("dash")
    val videos = dash.array("video").mapNotNull { it.jsonObject.track() }
        .filter { supported(it.codec) }.sortedBy { !it.codec.startsWith("avc") }
        .distinctBy { it.id }.sortedByDescending { it.id }
    if (videos.isEmpty()) throw ApiError("暂无可解码的 DASH 视频，请检查账号权限或更换视频")
    val audio = dash.array("audio").mapNotNull { it.jsonObject.track() }.maxByOrNull { it.bandwidth }
    return Streams(num("timelength").takeIf { it > 0 } ?: dash.num("duration") * 1000, videos, audio)
}

class ApiError(message: String, val code: Long = 0) : Exception(message)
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

data class Bullet(val ms: Long, val row: Int, val color: Int, val text: String)
private val bulletTag = Regex("""<d\s+p="([^"]+)"[^>]*>([^<]+)</d>""")
fun parseBullets(xml: String): List<Bullet> {
    val rows = LongArray(7)
    return bulletTag.findAll(xml).mapNotNull { m ->
        val fields = m.groupValues[1].split(',')
        val seconds = fields.first().toDoubleOrNull() ?: return@mapNotNull null
        val value = m.groupValues[2].clean().take(48)
        if (value.isBlank() || seconds < 0 || !seconds.isFinite()) return@mapNotNull null
        Bullet((seconds * 1000).toLong(), 0, fields.getOrNull(3)?.toIntOrNull() ?: 0xffffff, value)
    }.sortedBy { it.ms }.mapNotNull { b ->
        val row = rows.indices.minBy { rows[it] }
        if (rows[row] > b.ms) return@mapNotNull null
        rows[row] = b.ms + 1500L + b.text.length * 80L
        b.copy(row = row)
    }.toList()
}
