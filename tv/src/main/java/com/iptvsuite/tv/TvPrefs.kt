package com.iptvsuite.tv

import android.content.Context
import com.iptvsuite.core.TvSettings

/** The few admin settings the player and details screens need, cached on the TV. */
object TvPrefs {
    private fun p(ctx: Context) = ctx.applicationContext.getSharedPreferences("tvprefs", Context.MODE_PRIVATE)

    fun save(ctx: Context, s: TvSettings) {
        p(ctx).edit()
            .putString("accent", s.accentColor)
            .putString("audio", s.audioLang)
            .putString("sub", s.subtitleLang)
            .apply()
    }

    fun accent(ctx: Context): String = p(ctx).getString("accent", "") ?: ""
    fun audioLang(ctx: Context): String = p(ctx).getString("audio", "") ?: ""
    fun subLang(ctx: Context): String = p(ctx).getString("sub", "") ?: ""
}
