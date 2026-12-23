package com.iptvsuite.tv

import android.content.Context
import com.iptvsuite.core.HistoryItem
import org.json.JSONArray
import org.json.JSONObject

/** "Continue watching" / "Recently watched" — stored on each TV, so every viewer has their own. */
object LocalHistory {
    private const val KEY = "items"
    private const val MAX_VOD = 10     // movies / episodes (one entry per series)
    private const val MAX_LIVE = 10    // recently watched channels

    private fun p(ctx: Context) = ctx.applicationContext.getSharedPreferences("history", Context.MODE_PRIVATE)

    fun load(ctx: Context): List<HistoryItem> {
        val raw = p(ctx).getString(KEY, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                HistoryItem(
                    url = o.optString("url"), name = o.optString("name"), imageUrl = o.optString("image"),
                    live = o.optBoolean("live"), positionMs = o.optLong("pos"), durationMs = o.optLong("dur"),
                    updatedAt = o.optLong("ts"), mediaId = o.optInt("mid"),
                ).takeIf { it.url.isNotBlank() }
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    @Synchronized
    fun upsert(ctx: Context, h: HistoryItem) {
        val others = load(ctx).filter { it.url != h.url && !(h.mediaId > 0 && it.mediaId == h.mediaId) }
        val merged = listOf(h.copy(updatedAt = System.currentTimeMillis())) + others
        val list = merged.filter { !it.live }.take(MAX_VOD) + merged.filter { it.live }.take(MAX_LIVE)
        val arr = JSONArray()
        list.sortedByDescending { it.updatedAt }.forEach {
            arr.put(
                JSONObject().put("url", it.url).put("name", it.name).put("image", it.imageUrl).put("live", it.live)
                    .put("pos", it.positionMs).put("dur", it.durationMs).put("ts", it.updatedAt).put("mid", it.mediaId)
            )
        }
        p(ctx).edit().putString(KEY, arr.toString()).apply()
    }
}
