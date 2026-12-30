package com.sarklam.abtv.network

private const val API = "https://api.bilibili.com/x/"
private const val LOGIN = "https://passport.bilibili.com/x/passport-login/web/qrcode/"
internal const val UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/143.0.0.0 Safari/537.36"
internal const val REFERER = "https://www.bilibili.com/"

internal enum class Endpoint(val url: String, val signed: Boolean = false) {
    Visitor(API + "frontend/finger/spi"),
    Nav(API + "web-interface/nav"),
    Popular(API + "web-interface/popular"),
    Precious(API + "web-interface/popular/precious"),
    Ranking(API + "web-interface/ranking/v2", true),
    Search(API + "web-interface/wbi/search/type", true),
    View(API + "web-interface/view"),
    Related(API + "web-interface/archive/related"),
    Play(API + "player/wbi/playurl", true),
    Generate(LOGIN + "generate"),
    Poll(LOGIN + "poll"),
    Folders(API + "v3/fav/folder/created/list-all"),
    Favorites(API + "v3/fav/resource/list"),
    History(API + "web-interface/history/cursor");

    companion object {
        fun segments(bvid: String): String {
            val digest = java.security.MessageDigest.getInstance("SHA-256").digest(bvid.toByteArray())
            val bucket = "%02x%02x".format(digest[0], digest[1])
            return "https://bsb.prts.cc/api/skipSegments/$bucket"
        }
        fun comments(cid: Long) = "https://comment.bilibili.com/$cid.xml"
    }
}

// PiliBTRTV playback_api.dart, UGC web request. Regenerate before signing a retry.
internal fun playbackFields(): Map<String, String> {
    fun token(size: IntRange) = java.util.Base64.getEncoder()
        .encodeToString(kotlin.random.Random.nextBytes(size.random())).dropLast(2)
    return mapOf(
        "gaia_source" to "pre-load", "isGaiaAvoided" to "true",
        "dm_img_list" to "[]", "dm_img_str" to token(16..64),
        "dm_cover_img_str" to token(32..128),
        "dm_img_inter" to """{"ds":[],"wh":[0,0,0],"of":[0,0,0]}"""
    )
}
