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
                   val opacity: Int = 75, val columns: Int = 4, val autoNext: Boolean = true)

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
    fun update(o: Options) { options = o; save("options", o) }
    fun search(text: String) {
        searches = if (text.isBlank()) emptyList() else (listOf(text) + searches).distinct().take(16)
        save("searches", searches)
    }
    fun record(item: Watched?) {
        history = if (item == null) emptyList() else
            (listOf(item) + history.filterNot { it.cid == item.cid }).take(150)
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
