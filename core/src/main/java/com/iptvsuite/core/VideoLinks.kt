package com.iptvsuite.core

import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder

/** What a pasted video link turned out to be and how to play it. */
sealed class Playable {
    /** A real media file / stream. [headers] (Referer, cookies …) must be sent when playing it. */
    data class Direct(val url: String, val headers: Map<String, String> = emptyMap()) : Playable()

    data class YouTubeVideo(val id: String) : Playable()

    /** A site's official embedded player (Facebook, Vimeo, Dailymotion …), shown in a WebView. */
    data class Embed(val url: String, val label: String) : Playable()

    /** A web page whose video could not be found in its HTML: load it in a hidden browser and watch the network. */
    data class NeedsSniff(val pageUrl: String) : Playable()
}

/** The 11-character YouTube id for watch / youtu.be / shorts / embed / live links, else null. */
fun extractYouTubeId(url: String): String? {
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
    return id?.takeIf { Regex("^[A-Za-z0-9_-]{11}$").matches(it) }
}

/** Pure text analysis (no network): finds video links inside a page's HTML. */
object VideoLinks {
    private val extRegex = Regex("\\.(m3u8|mpd|mp4|m4v|mkv|webm|mov|ts|mp3|aac|m4a|flv|avi)$", RegexOption.IGNORE_CASE)
    private val metaA = Regex(
        "<meta[^>]+(?:property|name)\\s*=\\s*[\"'](og:video(?::secure_url|:url)?|twitter:player:stream)[\"'][^>]*?content\\s*=\\s*[\"']([^\"']+)[\"']",
        RegexOption.IGNORE_CASE,
    )
    private val metaB = Regex(
        "<meta[^>]+content\\s*=\\s*[\"']([^\"']+)[\"'][^>]*?(?:property|name)\\s*=\\s*[\"'](og:video(?::secure_url|:url)?|twitter:player:stream)[\"']",
        RegexOption.IGNORE_CASE,
    )
    private val tagSrc = Regex("<(?:video|source)\\b[^>]*?\\b(?:src|data-src)\\s*=\\s*[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
    private val jsonKey = Regex(
        "\"(?:contentUrl|file|src|source|hls|hlsUrl|hls_url|playbackUrl|videoUrl|video_url|mp4|m3u8|stream|streamUrl)\"\\s*:\\s*\"([^\"]+)\"",
        RegexOption.IGNORE_CASE,
    )
    private val absMedia = Regex(
        "https?://[^\\s\"'<>\\\\)]+?\\.(?:m3u8|mpd|mp4|m4v|mkv|webm|mov)(?:\\?[^\\s\"'<>\\\\)]*)?",
        RegexOption.IGNORE_CASE,
    )
    private val iframeSrc = Regex("<iframe\\b[^>]*?\\bsrc\\s*=\\s*[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
    private val adLike = Regex(
        "(/ads?/|[/_.?&=-]ads?[/_.?&=-]|doubleclick|adserver|adsystem|preroll|pre-roll|banner|tracking|/thumbs?/|sprite|teaser|googlesyndication)",
        RegexOption.IGNORE_CASE,
    )
    private val adFrame = Regex("(doubleclick|googlesyndication|googletagmanager|adservice|/ads?/|facebook\\.com/plugins/(like|share|page)|about:blank)", RegexOption.IGNORE_CASE)

    /** A real video/stream request (not an ad, not a tiny .ts segment) — used by the in-browser sniffer. */
    fun looksLikeContentMedia(url: String): Boolean {
        val path = url.substringBefore('#').substringBefore('?').lowercase()
        if (!hasMediaExtension(url) || path.endsWith(".ts") || path.endsWith(".aac") || path.endsWith(".mp3") || path.endsWith(".m4a")) return false
        return !adLike.containsMatchIn(url)
    }

    fun hasMediaExtension(url: String): Boolean {
        val path = url.substringBefore('#').substringBefore('?')
        return extRegex.containsMatchIn(path)
    }

    private fun clean(html: String): String = html
        .replace("\\/", "/").replace("\\u0026", "&").replace("\\u002F", "/").replace("\\u002f", "/").replace("&amp;", "&")

    private fun absolute(base: String, raw: String): String? {
        val r = raw.trim()
        if (r.isEmpty() || r.startsWith("blob:") || r.startsWith("data:") || r.startsWith("javascript:") || r.startsWith("#")) return null
        return try { URL(URL(base), r).toString() } catch (e: Exception) { null }
    }

    /** Embedded players that have an official embed URL we can show in a WebView. */
    fun embedFor(url: String): Playable.Embed? {
        val u = try { URI(url.trim()) } catch (e: Exception) { return null }
        val host = (u.host ?: return null).lowercase().removePrefix("www.").removePrefix("m.").removePrefix("web.").removePrefix("mbasic.")
        val path = u.path ?: ""
        fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
        return when {
            host == "facebook.com" && path.startsWith("/plugins/video.php") -> Playable.Embed(url.trim(), "Facebook")
            host == "facebook.com" || host == "fb.watch" || host == "fb.com" ->
                Playable.Embed("https://www.facebook.com/plugins/video.php?href=${enc(url.trim())}&show_text=false&autoplay=true", "Facebook")
            host == "player.vimeo.com" && path.startsWith("/video/") -> Playable.Embed(url.trim(), "Vimeo")
            host == "vimeo.com" -> Regex("/(\\d{6,})").find(path)?.groupValues?.get(1)
                ?.let { Playable.Embed("https://player.vimeo.com/video/$it?autoplay=1", "Vimeo") }
            host == "dailymotion.com" || host == "dai.ly" -> {
                val id = if (host == "dai.ly") path.trim('/') else Regex("/video/([A-Za-z0-9]+)").find(path)?.groupValues?.get(1)
                id?.takeIf { it.isNotBlank() }?.let { Playable.Embed("https://www.dailymotion.com/embed/video/$it?autoplay=1", "Dailymotion") }
            }
            else -> null
        }
    }

    class Found(val media: List<String>, val frames: List<String>)

    /** Media URLs (best guess first) and embedded player pages found in [rawHtml]. */
    fun extract(rawHtml: String, base: String): Found {
        val html = clean(rawHtml)
        val media = LinkedHashMap<String, Boolean>()   // url -> came from an explicit video tag / og:video
        val frames = LinkedHashSet<String>()

        fun add(raw: String, explicit: Boolean) {
            val abs = absolute(base, raw) ?: return
            if (hasMediaExtension(abs) || explicit) {
                media[abs] = (media[abs] ?: false) || explicit
            }
        }
        for (m in metaA.findAll(html)) {
            val abs = absolute(base, m.groupValues[2]) ?: continue
            if (hasMediaExtension(abs)) add(abs, true) else frames.add(abs)
        }
        for (m in metaB.findAll(html)) {
            val abs = absolute(base, m.groupValues[1]) ?: continue
            if (hasMediaExtension(abs)) add(abs, true) else frames.add(abs)
        }
        for (m in tagSrc.findAll(html)) add(m.groupValues[1], true)
        for (m in jsonKey.findAll(html)) add(m.groupValues[1], false)
        for (m in absMedia.findAll(html)) add(m.value, false)
        for (m in iframeSrc.findAll(html)) {
            val abs = absolute(base, m.groupValues[1]) ?: continue
            if (!adFrame.containsMatchIn(abs)) frames.add(abs)
        }
        val ranked = media.entries.map { it.key to score(it.key, it.value) }
            .filter { it.second > 0 }.sortedByDescending { it.second }.map { it.first }
        return Found(ranked, frames.take(6))
    }

    private fun score(url: String, explicit: Boolean): Int {
        if (adLike.containsMatchIn(url)) return -1
        val path = url.substringBefore('#').substringBefore('?').lowercase()
        var s = when {
            path.endsWith(".m3u8") -> 30
            path.endsWith(".mpd") -> 25
            path.endsWith(".mp4") -> 20
            path.endsWith(".webm") -> 12
            path.endsWith(".mkv") || path.endsWith(".m4v") || path.endsWith(".mov") -> 10
            path.endsWith(".ts") -> 1
            else -> 6
        }
        if (explicit) s += 3
        return s
    }
}

/** Works out how to play a pasted link: file, YouTube, embedded player, or "find the video on this page". Blocking. */
object LinkResolver {
    const val UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36"

    private class Reply(val finalUrl: String, val contentType: String, val body: String)

    private fun request(url: String, readBody: Boolean, referer: String? = null): Reply {
        var target = url
        for (hop in 0..5) {
            val conn = URL(target).openConnection() as HttpURLConnection
            conn.connectTimeout = 10_000
            conn.readTimeout = 15_000
            conn.instanceFollowRedirects = false
            conn.setRequestProperty("User-Agent", UA)
            conn.setRequestProperty("Accept", "text/html,application/xhtml+xml,*/*;q=0.8")
            conn.setRequestProperty("Accept-Language", "en-US,en;q=0.9")
            if (referer != null) conn.setRequestProperty("Referer", referer)
            if (!readBody) conn.setRequestProperty("Range", "bytes=0-0")
            try {
                val code = conn.responseCode
                if (code in 300..399) {
                    val loc = conn.getHeaderField("Location") ?: throw IllegalStateException("Redirect without a location")
                    target = URL(URL(target), loc).toString()
                    continue
                }
                if (code >= 400) throw IllegalStateException("HTTP $code")
                val ct = (conn.contentType ?: "").lowercase()
                val textual = ct.contains("html") || ct.contains("xml") || ct.contains("json") || ct.contains("javascript") || ct.isEmpty()
                val body = if (readBody && textual) {
                    conn.inputStream.use { input ->
                        val out = java.io.ByteArrayOutputStream()
                        val buf = ByteArray(16 * 1024)
                        while (out.size() < 2_000_000) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                        }
                        out.toString("UTF-8")
                    }
                } else ""
                return Reply(target, ct, body)
            } finally {
                conn.disconnect()
            }
        }
        throw IllegalStateException("Too many redirects")
    }

    private fun origin(url: String): String = try {
        val u = URL(url)
        "${u.protocol}://${u.authority}"
    } catch (e: Exception) { "" }

    private fun headersFor(page: String): Map<String, String> =
        mapOf("Referer" to page, "Origin" to origin(page), "User-Agent" to UA).filterValues { it.isNotBlank() }

    private fun isMediaType(ct: String) =
        ct.startsWith("video/") || ct.startsWith("audio/") || ct.contains("mpegurl") || ct.contains("dash+xml") ||
            ct.contains("octet-stream") || ct.contains("mp2t")

    fun resolve(input: String): Playable {
        val url = input.trim()
        extractYouTubeId(url)?.let { return Playable.YouTubeVideo(it) }
        VideoLinks.embedFor(url)?.let { return it }
        if (VideoLinks.hasMediaExtension(url)) return Playable.Direct(url)

        val probe = try { request(url, readBody = false) } catch (e: Exception) { return Playable.Direct(url) }
        if (isMediaType(probe.contentType)) return Playable.Direct(url)
        return resolvePage(probe.finalUrl, 0, null)
    }

    private fun resolvePage(pageUrl: String, depth: Int, referer: String?): Playable {
        val html = request(pageUrl, true, referer).body
        val found = VideoLinks.extract(html, pageUrl)
        found.media.firstOrNull()?.let { return Playable.Direct(it, headersFor(pageUrl)) }
        if (depth < 2) {
            for (frame in found.frames) {
                extractYouTubeId(frame)?.let { return Playable.YouTubeVideo(it) }
                VideoLinks.embedFor(frame)?.let { return it }
                val r = try { resolvePage(frame, depth + 1, pageUrl) } catch (e: Exception) { null }
                if (r != null && r !is Playable.NeedsSniff) return r
            }
        }
        return Playable.NeedsSniff(pageUrl)
    }
}
