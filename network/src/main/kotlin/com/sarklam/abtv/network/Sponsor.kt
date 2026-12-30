package com.sarklam.abtv.network

import kotlinx.serialization.json.*
import kotlin.math.roundToLong

val skipCategories = linkedMapOf(
    "sponsor" to "广告 / 恰饭", "selfpromo" to "自我推广", "interaction" to "三连提醒",
    "intro" to "片头", "outro" to "片尾", "preview" to "预告 / 回顾",
    "padding" to "填充画面", "filler" to "无关闲聊", "music_offtopic" to "音乐外片段"
)

data class SkipSegment(val key: String, val category: String, val start: Long, val end: Long) {
    fun active(position: Long, duration: Long) = duration > 0 && end <= duration + 1000 &&
        position >= start && position < minOf(duration, end)
}

fun parseSegments(text: String, bvid: String, cid: Long, categories: Set<String>): List<SkipSegment> {
    val bucket = json.parseToJsonElement(text) as? JsonArray ?: return emptyList()
    val item = bucket.filterIsInstance<JsonObject>().firstOrNull { it.str("videoID") == bvid } ?: return emptyList()
    return item.array("segments").filterIsInstance<JsonObject>().mapNotNull { row ->
        val category = row.str("category")
        if (category !in categories || category !in skipCategories || row.str("actionType") != "skip" ||
            row.num("cid") != cid || cid <= 0) return@mapNotNull null
        val pair = row.array("segment")
        if (pair.size != 2) return@mapNotNull null
        fun time(i: Int) = (pair[i] as? JsonPrimitive)?.doubleOrNull?.takeIf { it in 0.0..604800.0 }
            ?.let { (it * 1000).roundToLong() }
        val start = time(0) ?: return@mapNotNull null
        val end = time(1) ?: return@mapNotNull null
        if (end <= start) return@mapNotNull null
        SkipSegment(row.str("UUID").ifBlank { "$category/$start/$end" }, category, start, end)
    }.distinctBy { it.key }.sortedBy { it.start }
}
