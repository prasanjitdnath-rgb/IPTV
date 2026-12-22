package com.iptvsuite.core

import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object M3uParser {
    private val attrRegex = Regex("([A-Za-z0-9_-]+)=\"([^\"]*)\"")

    /** Downloads and parses an M3U playlist (follows up to 5 redirects, including http -> https). */
    suspend fun fetch(url: String): List<Channel> = withContext(Dispatchers.IO) {
        val conn = open(url)
        try {
            conn.inputStream.bufferedReader().use { parse(it.lineSequence()) }
        } finally {
            conn.disconnect()
        }
    }

    private fun open(url: String): HttpURLConnection {
        var target = url.trim()
        repeat(6) {
            val conn = (URL(target).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 60_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 12) SmartTV/1.0")
            }
            val code = conn.responseCode
            if (code in 300..399) {
                val loc = conn.getHeaderField("Location")
                conn.disconnect()
                if (loc == null) throw IllegalStateException("Redirect without Location header")
                target = URL(URL(target), loc).toString()
                return@repeat
            }
            if (code !in 200..299) {
                conn.disconnect()
                throw IllegalStateException("Server returned HTTP $code")
            }
            return conn
        }
        throw IllegalStateException("Too many redirects")
    }

    fun parse(lines: Sequence<String>): List<Channel> {
        val out = ArrayList<Channel>()
        var name: String? = null
        var logo = ""
        var group = ""
        for (raw in lines) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            if (line.startsWith("#EXTINF", ignoreCase = true)) {
                val attrs = attrRegex.findAll(line).associate { it.groupValues[1].lowercase() to it.groupValues[2] }
                logo = attrs["tvg-logo"].orEmpty()
                group = attrs["group-title"].orEmpty()
                val comma = line.lastIndexOf(',')
                val title = if (comma >= 0) line.substring(comma + 1).trim() else ""
                name = title.ifEmpty { attrs["tvg-name"].orEmpty() }.ifEmpty { "Channel" }
            } else if (line.startsWith("#")) {
                continue
            } else if (name != null) {
                out.add(Channel(name, logo, line, group))
                name = null; logo = ""; group = ""
            }
        }
        return out
    }
}
