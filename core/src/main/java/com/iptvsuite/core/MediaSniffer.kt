package com.iptvsuite.core

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * Last resort for pages whose video is created by JavaScript: opens the page in a hidden browser, taps its
 * play button, and watches which video stream the page requests. Then that stream is played natively.
 * Protected (DRM) streams cannot be played this way.
 */
object MediaSniffer {
    class Hit(val url: String, val headers: Map<String, String>)

    private const val CLICK_PLAY_JS = """
(function(){try{
  document.querySelectorAll('video').forEach(function(v){try{v.muted=true;var p=v.play();if(p&&p.catch)p.catch(function(){});}catch(e){}});
  var sels=['.vjs-big-play-button','.jw-icon-display','.jw-display-icon-container','.plyr__control--overlaid','.play-button','.btn-play','.big-play-button','[aria-label*="Play" i]','[title*="Play" i]','[class*="play-btn" i]','[class*="PlayButton" i]','video'];
  sels.forEach(function(s){try{var e=document.querySelector(s);if(e&&e.click)e.click();}catch(x){}});
}catch(e){}})();
"""

    @SuppressLint("SetJavaScriptEnabled")
    suspend fun sniff(context: Context, pageUrl: String, timeoutMs: Long = 25_000): Hit? =
        withContext(Dispatchers.Main) {
            val main = Handler(Looper.getMainLooper())
            var web: WebView? = null
            val result = withTimeoutOrNull(timeoutMs) {
                suspendCancellableCoroutine<Hit?> { cont ->
                    val done = AtomicBoolean(false)
                    val candidates = ArrayList<Pair<String, Map<String, String>>>()
                    fun finish(h: Hit?) {
                        if (done.compareAndSet(false, true) && cont.isActive) cont.resume(h)
                    }
                    fun headersFor(requestHeaders: Map<String, String>?): Map<String, String> {
                        val origin = try { URL(pageUrl).let { "${it.protocol}://${it.authority}" } } catch (e: Exception) { "" }
                        val h = LinkedHashMap<String, String>()
                        h["Referer"] = requestHeaders?.get("Referer") ?: pageUrl
                        if (origin.isNotBlank()) h["Origin"] = origin
                        h["User-Agent"] = LinkResolver.UA
                        CookieManager.getInstance().getCookie(pageUrl)?.takeIf { it.isNotBlank() }?.let { h["Cookie"] = it }
                        return h
                    }

                    val w = WebView(context.applicationContext)
                    web = w
                    w.settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        mediaPlaybackRequiresUserGesture = false
                        userAgentString = LinkResolver.UA
                        mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                        setSupportMultipleWindows(false)
                    }
                    w.webChromeClient = WebChromeClient()
                    w.webViewClient = object : WebViewClient() {
                        override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                            val url = request?.url?.toString() ?: return null
                            if (VideoLinks.looksLikeContentMedia(url)) {
                                val headers = headersFor(request.requestHeaders)
                                main.post {
                                    if (done.get()) return@post
                                    val path = url.substringBefore('?').lowercase()
                                    if (path.endsWith(".m3u8") || path.endsWith(".mpd")) {
                                        finish(Hit(url, headers))      // adaptive streams are the real thing: use at once
                                    } else {
                                        candidates.add(url to headers)
                                        // a plain file may be an ad: give an adaptive stream a moment to show up
                                        main.postDelayed({ candidates.firstOrNull()?.let { finish(Hit(it.first, it.second)) } }, 2500)
                                    }
                                }
                            }
                            return null
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            var n = 0
                            val tick = object : Runnable {
                                override fun run() {
                                    if (done.get() || n++ >= 12) return
                                    view?.evaluateJavascript(CLICK_PLAY_JS, null)
                                    main.postDelayed(this, 1500)
                                }
                            }
                            main.post(tick)
                        }
                    }
                    cont.invokeOnCancellation { done.set(true) }
                    w.loadUrl(pageUrl)
                }
            }
            web?.let { w ->
                w.stopLoading()
                w.loadUrl("about:blank")
                w.destroy()
            }
            result
        }
}

/** Shows a site's official embedded player (Facebook, Vimeo, Dailymotion …) full screen. */
class EmbedWebPlayer(context: Context) {
    @SuppressLint("SetJavaScriptEnabled")
    val view: WebView = WebView(context).apply {
        setBackgroundColor(android.graphics.Color.BLACK)
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.mediaPlaybackRequiresUserGesture = false
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
        webChromeClient = WebChromeClient()
        webViewClient = WebViewClient()
    }

    fun load(url: String) = view.loadUrl(url)

    private fun js(code: String) {
        view.evaluateJavascript("try { $code } catch (e) {}", null)
    }

    fun toggle() = js("var v=document.querySelector('video'); if (v) { if (v.paused) v.play(); else v.pause(); }")
    fun seekBy(sec: Int) = js("var v=document.querySelector('video'); if (v) v.currentTime = Math.max(0, v.currentTime + ($sec));")

    fun destroy() {
        view.stopLoading()
        view.loadUrl("about:blank")
        view.destroy()
    }
}
