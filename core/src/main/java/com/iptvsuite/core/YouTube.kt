package com.iptvsuite.core

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Helpers for YouTube links. Playback uses YouTube's official embedded player (IFrame API). */
object YouTube {
    /** Pages are loaded under this https origin so YouTube sees a valid embedding referrer. */
    const val BASE_URL = "https://smarttv-player.app"

    private val idRegex = Regex("^[A-Za-z0-9_-]{11}$")

    /** Returns the 11-character video id for watch / youtu.be / shorts / embed / live links, else null. */
    fun extractId(url: String): String? {
        val u = try { URI(url.trim()) } catch (e: Exception) { return null }
        val host = (u.host ?: return null).lowercase().removePrefix("www.").removePrefix("m.").removePrefix("music.")
        val segs = (u.path ?: "").split('/').filter { it.isNotEmpty() }
        val id: String? = when (host) {
            "youtu.be" -> segs.firstOrNull()
            "youtube.com", "youtube-nocookie.com" -> when (segs.firstOrNull()) {
                "watch" -> (u.rawQuery ?: "").split('&').map { it.split('=', limit = 2) }
                    .firstOrNull { it[0] == "v" }?.getOrNull(1)
                "embed", "shorts", "live", "v" -> segs.getOrNull(1)
                else -> null
            }
            else -> null
        }
        return id?.takeIf { idRegex.matches(it) }
    }

    fun isYouTube(url: String): Boolean = extractId(url) != null

    fun thumbnail(id: String): String = "https://img.youtube.com/vi/$id/hqdefault.jpg"

    /** Video title via YouTube's public oEmbed endpoint (no API key). Null if unavailable. */
    suspend fun fetchTitle(url: String): String? = withContext(Dispatchers.IO) {
        val api = "https://www.youtube.com/oembed?format=json&url=" + URLEncoder.encode(url.trim(), "UTF-8")
        val conn = URL(api).openConnection() as HttpURLConnection
        conn.connectTimeout = 8_000
        conn.readTimeout = 8_000
        try {
            if (conn.responseCode !in 200..299) return@withContext null
            JSONObject(conn.inputStream.bufferedReader().use { it.readText() }).optString("title").ifBlank { null }
        } catch (e: Exception) {
            null
        } finally {
            conn.disconnect()
        }
    }

    fun errorMessage(code: Int): String = when (code) {
        2 -> "This YouTube link isn't valid."
        5 -> "YouTube couldn't play this video here."
        100 -> "This video was removed or is private."
        101, 150 -> "The owner doesn't allow this video to play outside YouTube."
        153 -> "YouTube blocked the embedded player for this video."
        else -> "This YouTube video can't be played (error $code)."
    }

    fun html(videoId: String, startSec: Int, controls: Boolean): String = """
<!DOCTYPE html><html><head>
<meta name="viewport" content="width=device-width, initial-scale=1">
<style>html,body{margin:0;height:100%;background:#000;overflow:hidden}iframe,#p{position:absolute;top:0;left:0;width:100%;height:100%;border:0}</style>
</head><body><div id="p"></div>
<script src="https://www.youtube.com/iframe_api"></script>
<script>
var player;
function onYouTubeIframeAPIReady() {
  player = new YT.Player('p', {
    width: '100%', height: '100%', videoId: '__ID__',
    playerVars: { autoplay: 1, controls: __C__, rel: 0, playsinline: 1, modestbranding: 1, iv_load_policy: 3, fs: 0, start: __S__, origin: '__BASE__' },
    events: {
      onReady: function (e) { e.target.playVideo(); },
      onStateChange: function (e) { Native.onState(e.data); },
      onError: function (e) { Native.onError(e.data); }
    }
  });
}
setInterval(function () {
  if (player && player.getCurrentTime) { try { Native.onTime(player.getCurrentTime(), player.getDuration()); } catch (e) {} }
}, 1000);
</script></body></html>
""".trimIndent()
        .replace("__ID__", videoId)
        .replace("__C__", if (controls) "1" else "0")
        .replace("__S__", startSec.coerceAtLeast(0).toString())
        .replace("__BASE__", BASE_URL)
}

/** A WebView wrapper around the YouTube IFrame player with simple play / pause / seek control. */
class YouTubeWebPlayer(context: Context, private val showControls: Boolean, private val listener: Listener) {

    interface Listener {
        /** IFrame states: -1 unstarted, 0 ended, 1 playing, 2 paused, 3 buffering, 5 cued. */
        fun onState(state: Int)
        fun onTime(positionSec: Float, durationSec: Float)
        fun onError(code: Int)
    }

    @SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
    val view: WebView = WebView(context).apply {
        setBackgroundColor(Color.BLACK)
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.mediaPlaybackRequiresUserGesture = false
        webChromeClient = WebChromeClient()
        webViewClient = WebViewClient()
        addJavascriptInterface(Bridge(), "Native")
        // Many TVs cannot decode YouTube's default VP9/AV1 video inside a WebView (sound but black picture).
        // This hides those codecs from the page, so YouTube serves H.264, which every TV can decode.
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            WebViewCompat.addDocumentStartJavaScript(this, H264_ONLY_SCRIPT, setOf("*"))
        }
    }

    inner class Bridge {
        @JavascriptInterface fun onState(s: Int) { view.post { listener.onState(s) } }
        @JavascriptInterface fun onTime(p: Double, d: Double) { view.post { listener.onTime(p.toFloat(), d.toFloat()) } }
        @JavascriptInterface fun onError(c: Int) { view.post { listener.onError(c) } }
    }

    private companion object {
        const val H264_ONLY_SCRIPT = (
            "(function(){try{" +
                "var bad=/vp0?9|av0?1/i;" +
                "if(window.MediaSource&&MediaSource.isTypeSupported){var o=MediaSource.isTypeSupported.bind(MediaSource);" +
                "MediaSource.isTypeSupported=function(t){return bad.test(t)?false:o(t);};}" +
                "var c=HTMLMediaElement.prototype.canPlayType;" +
                "HTMLMediaElement.prototype.canPlayType=function(t){return bad.test(t)?'':c.call(this,t);};" +
                "}catch(e){}})();"
            )
    }

    fun load(videoId: String, startSec: Int = 0) {
        view.loadDataWithBaseURL(YouTube.BASE_URL, YouTube.html(videoId, startSec, showControls), "text/html", "utf-8", null)
    }

    private fun js(code: String) {
        view.evaluateJavascript("try { $code } catch (e) {}", null)
    }

    fun play() = js("player.playVideo()")
    fun pause() = js("player.pauseVideo()")
    fun seekTo(sec: Float) = js("player.seekTo($sec, true)")
    fun seekBy(deltaSec: Float) = js("player.seekTo(player.getCurrentTime() + ($deltaSec), true)")

    fun destroy() {
        view.stopLoading()
        view.loadUrl("about:blank")
        view.destroy()
    }
}
