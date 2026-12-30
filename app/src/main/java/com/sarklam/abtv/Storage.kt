package com.sarklam.abtv

import com.sarklam.abtv.network.*

import android.content.Context
import androidx.compose.runtime.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import okhttp3.Cookie
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl

@Serializable
data class Options(val quality: Int = 80, val speed: Float = 1f, val bullets: Boolean = true,
                   val opacity: Int = 75, val columns: Int = 4, val autoNext: Boolean = true,
    val resume: Boolean = true, val exitEnd: Boolean = false, val loop: Boolean = false,
    val forward: Int = 10, val backward: Int = 10, val hideSeconds: Int = 4,
    val bottomBar: Boolean = false, val debug: Boolean = true, val fit: Int = 0,
    val codec: String = "avc", val audioLow: Boolean = false,
    val preload: Boolean = true, val quickStart: Boolean = false, val buffer: Int = 30,
    val ipv4: Boolean = false, val official: Boolean = true,
    val bulletSize: Int = 19, val bulletRows: Int = 7, val bulletSeconds: Int = 8,
    val mono: Boolean = false, val hideRepeats: Boolean = false,
    val startup: Int = 0, val scale: Int = 100, val compact: Boolean = false,
    val focusZoom: Boolean = true, val showViews: Boolean = true, val showAuthor: Boolean = true,
    val black: Boolean = false, val theme: String = "", val historyLimit: Int = 150, val saveSearch: Boolean = true,
    val saveHistory: Boolean = true, val showDetails: Boolean = true,
    val skipMode: Int = 0, val skipTypes: Set<String> = setOf("sponsor"),
    val cellularQuality: Int = 0, val blockColor: Boolean = false, val blockedWords: String = "",
    val updateHost: String = ""
) {
    fun startQuality(cellular: Boolean = false): Int {
        val target = if (cellular && cellularQuality > 0) cellularQuality else quality
        return if (quickStart) minOf(target, 32) else target
    }
    fun filterBullets(all: List<Bullet>): List<Bullet> {
        val words = blockedWords.split(',', '，', '\n').map { it.trim() }.filter { it.isNotEmpty() }
        val visible = all.filter { b -> (!blockColor || b.color == 0xffffff) && words.none { it in b.text } }
        return if (hideRepeats) visible.distinctBy { it.text } else visible
    }
    fun seekMs(dir: Int) = 1000L * if (dir > 0) forward else -backward
}

class Library(context: Context) {
    private val prefs = context.getSharedPreferences("library", Context.MODE_PRIVATE)
    private inline fun <reified T> read(k: String, fallback: T) =
        runCatching { json.decodeFromString<T>(prefs.getString(k, null)!!) }.getOrDefault(fallback)
    private inline fun <reified T> save(k: String, value: T) {
        prefs.edit().putString(k, json.encodeToString(value)).apply()
    }
    var options by mutableStateOf(read("options", Options()))
        private set
    var history by mutableStateOf(read("history", emptyList<Watched>()))
        private set
    var searches by mutableStateOf(read("searches", emptyList<String>()))
        private set
    fun update(o: Options) {
        options = o
        save("options", o)
        if (history.size > o.historyLimit) {
            history = history.take(o.historyLimit)
            save("history", history)
        }
    }
    fun search(text: String) {
        if (!options.saveSearch && text.isNotBlank()) return
        searches = if (text.isBlank()) emptyList() else (listOf(text) + searches).distinct().take(16)
        save("searches", searches)
    }
    fun record(item: Watched?) {
        if (!options.saveHistory && item != null) return
        history = if (item == null) emptyList() else
            (listOf(item) + history.filterNot { it.cid == item.cid }).take(options.historyLimit)
        save("history", history)
    }
}

// Only first-party API calls use this jar. Images and media have their own session-free client.
class Session(context: Context) : ApiSession {
    private val prefs = context.getSharedPreferences("session", Context.MODE_PRIVATE)
    private val origin = "https://api.bilibili.com/".toHttpUrl()
    private val cookies = prefs.getStringSet("entries", null).orEmpty()
        .mapNotNull { Cookie.parse(origin, it) }.toMutableList()
    @Synchronized override fun loadForRequest(url: HttpUrl): List<Cookie> =
        if (!url.isHttps || url.host !in setOf("api.bilibili.com", "passport.bilibili.com")) emptyList()
        else cookies.filter { it.expiresAt > System.currentTimeMillis() && it.matches(url) }

    @Synchronized override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (url.host !in setOf("api.bilibili.com", "passport.bilibili.com")) return
        for (c in cookies) {
            this.cookies.removeAll { it.name == c.name && it.domain == c.domain && it.path == c.path }
            if (c.expiresAt > System.currentTimeMillis() && c.value.isNotEmpty()) this.cookies.add(c)
        }
        prefs.edit().putStringSet("entries", this.cookies.filter { it.persistent && !it.hostOnly }
            .map { it.toString() }.toSet()).apply()
    }
    override fun visitor(spi: kotlinx.serialization.json.JsonObject) {
        saveFromResponse(origin, listOf("3", "4").mapNotNull { n ->
            spi.str("b_$n").takeIf { it.isNotBlank() }?.let {
                Cookie.Builder().name("buvid$n").value(it).domain("bilibili.com").secure()
                    .expiresAt(System.currentTimeMillis() + 86400000L * 30).build()
            }
        })
    }
    override fun has(key: String) = loadForRequest(origin).any { it.name == key }
    @Synchronized override fun clear() { cookies.clear(); prefs.edit().clear().apply() }
}
