package com.iptvsuite.tv

import com.iptvsuite.core.Channel
import com.iptvsuite.core.Repo

/**
 * Each TV is an independent client of the shared database. It only reads, and only checks a tiny
 * "revision" number (once every 30 s) to notice that the admin app changed something.
 */
object TvLink {
    @Volatile var lastRev = -1L

    /** Channels the player can zap through with LEFT/RIGHT or CH+/CH−. */
    @Volatile var zapList: List<Channel> = emptyList()

    /** Null when the server cannot be reached (we simply try again next time). */
    suspend fun revision(): Long? = try {
        Repo.revision()
    } catch (e: Exception) {
        null
    }
}
