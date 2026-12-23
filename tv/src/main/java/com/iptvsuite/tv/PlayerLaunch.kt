package com.iptvsuite.tv

import android.content.Context
import android.content.Intent
import com.iptvsuite.core.YouTube
import org.json.JSONArray
import org.json.JSONObject

/** One entry of a play queue (episodes of a series, played one after another). */
data class QueueItem(val title: String, val url: String)

fun playerIntent(
    ctx: Context,
    title: String,
    url: String,
    live: Boolean,
    image: String,
    startAt: Long = 0L,
    restart: Boolean = false,
    mediaId: Int = 0,
    queue: List<QueueItem> = emptyList(),
    queueIndex: Int = 0,
    trailer: Boolean = false,
): Intent = Intent(
    ctx,
    if (YouTube.isYouTube(url)) YouTubeActivity::class.java else PlayerActivity::class.java,
)
    .putExtra(PlayerActivity.EXTRA_TITLE, title)
    .putExtra(PlayerActivity.EXTRA_URL, url)
    .putExtra(PlayerActivity.EXTRA_LIVE, live)
    .putExtra(PlayerActivity.EXTRA_IMAGE, image)
    .putExtra(PlayerActivity.EXTRA_START_AT, startAt)
    .putExtra(PlayerActivity.EXTRA_RESTART, restart)
    .putExtra(PlayerActivity.EXTRA_MEDIA_ID, mediaId)
    .putExtra(PlayerActivity.EXTRA_QUEUE_INDEX, queueIndex)
    .putExtra(PlayerActivity.EXTRA_TRAILER, trailer)
    .putExtra(
        PlayerActivity.EXTRA_QUEUE,
        JSONArray().also { a -> queue.forEach { a.put(JSONObject().put("t", it.title).put("u", it.url)) } }.toString()
    )
    .putExtra(PlayerActivity.EXTRA_ACCENT, TvPrefs.accent(ctx))
