package com.iptvsuite.core

import java.sql.Connection
import java.sql.SQLException

/** All database access for both apps. The mobile app writes content, the TV app reads it. */
object Repo {
    @Volatile private var ready = false

    private const val DEFAULT_SOURCE_NAME = "iptv-org (all channels)"
    private const val DEFAULT_SOURCE_URL = "https://iptv-org.github.io/iptv/index.m3u"

    private val ddl = listOf(
        """CREATE TABLE IF NOT EXISTS iptv_sources (
             id INT AUTO_INCREMENT PRIMARY KEY,
             name VARCHAR(120) NOT NULL,
             url VARCHAR(1000) NOT NULL,
             created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
           ) ENGINE=InnoDB DEFAULT CHARSET=utf8""",
        """CREATE TABLE IF NOT EXISTS favorites (
             id INT AUTO_INCREMENT PRIMARY KEY,
             name VARCHAR(255) NOT NULL,
             logo_url VARCHAR(1000) NOT NULL DEFAULT '',
             stream_url VARCHAR(1000) NOT NULL,
             group_title VARCHAR(255) NOT NULL DEFAULT '',
             list_name VARCHAR(80) NOT NULL DEFAULT 'Favourites'
           ) ENGINE=InnoDB DEFAULT CHARSET=utf8""",
        """CREATE TABLE IF NOT EXISTS media_items (
             id INT AUTO_INCREMENT PRIMARY KEY,
             name VARCHAR(255) NOT NULL,
             image_url VARCHAR(1000) NOT NULL DEFAULT '',
             video_url VARCHAR(1000) NOT NULL,
             description VARCHAR(1000) NOT NULL DEFAULT '',
             rating VARCHAR(10) NOT NULL DEFAULT '',
             release_year VARCHAR(8) NOT NULL DEFAULT '',
             backdrop_url VARCHAR(1000) NOT NULL DEFAULT '',
             kind VARCHAR(10) NOT NULL DEFAULT 'movie',
             trailer_url VARCHAR(500) NOT NULL DEFAULT '',
             runtime VARCHAR(20) NOT NULL DEFAULT '',
             certificate VARCHAR(20) NOT NULL DEFAULT '',
             genres VARCHAR(150) NOT NULL DEFAULT '',
             imdb_id VARCHAR(20) NOT NULL DEFAULT '',
             cast_names VARCHAR(255) NOT NULL DEFAULT ''
           ) ENGINE=InnoDB DEFAULT CHARSET=utf8""",
        """CREATE TABLE IF NOT EXISTS app_settings (
             k VARCHAR(64) NOT NULL PRIMARY KEY,
             v VARCHAR(1000) NOT NULL
           ) ENGINE=InnoDB DEFAULT CHARSET=utf8""",
        """CREATE TABLE IF NOT EXISTS episodes (
             id INT AUTO_INCREMENT PRIMARY KEY,
             media_id INT NOT NULL,
             season INT NOT NULL DEFAULT 1,
             ep_number INT NOT NULL DEFAULT 1,
             title VARCHAR(255) NOT NULL DEFAULT '',
             video_url VARCHAR(1000) NOT NULL,
             INDEX idx_media (media_id)
           ) ENGINE=InnoDB DEFAULT CHARSET=utf8""",
    )

    // Upgrades for databases created by version 1 (ignored when the column already exists).
    private val alters = listOf(
        "ALTER TABLE favorites ADD COLUMN list_name VARCHAR(80) NOT NULL DEFAULT 'Favourites'",
        "ALTER TABLE media_items ADD COLUMN description VARCHAR(1000) NOT NULL DEFAULT ''",
        "ALTER TABLE media_items ADD COLUMN rating VARCHAR(10) NOT NULL DEFAULT ''",
        "ALTER TABLE media_items ADD COLUMN release_year VARCHAR(8) NOT NULL DEFAULT ''",
        "ALTER TABLE media_items ADD COLUMN backdrop_url VARCHAR(1000) NOT NULL DEFAULT ''",
        "ALTER TABLE media_items ADD COLUMN kind VARCHAR(10) NOT NULL DEFAULT 'movie'",
        "ALTER TABLE media_items ADD COLUMN trailer_url VARCHAR(500) NOT NULL DEFAULT ''",
        "ALTER TABLE media_items ADD COLUMN runtime VARCHAR(20) NOT NULL DEFAULT ''",
        "ALTER TABLE media_items ADD COLUMN certificate VARCHAR(20) NOT NULL DEFAULT ''",
        "ALTER TABLE media_items ADD COLUMN genres VARCHAR(150) NOT NULL DEFAULT ''",
        "ALTER TABLE media_items ADD COLUMN imdb_id VARCHAR(20) NOT NULL DEFAULT ''",
        "ALTER TABLE media_items ADD COLUMN cast_names VARCHAR(255) NOT NULL DEFAULT ''",
    )

    // The connection is utf8 (3-byte); strip 4-byte characters (emoji) so inserts never fail.
    private fun String.clean(max: Int): String =
        this.trim().filterNot { Character.isSurrogate(it) }.take(max)

    private fun tryAlter(c: Connection, sql: String) {
        try {
            c.createStatement().use { it.executeUpdate(sql) }
        } catch (e: SQLException) {
            if (e.errorCode != 1060) throw e   // 1060 = duplicate column
        }
    }

    private suspend fun ensureReady() {
        if (ready) return
        Db.run { c ->
            c.createStatement().use { st -> ddl.forEach { st.executeUpdate(it) } }
            alters.forEach { tryAlter(c, it) }
            val sources = c.createStatement().use { st ->
                st.executeQuery("SELECT COUNT(*) FROM iptv_sources").use { rs -> rs.next(); rs.getInt(1) }
            }
            if (sources == 0) {
                c.prepareStatement("INSERT INTO iptv_sources(name, url) VALUES(?, ?)").use { ps ->
                    ps.setString(1, DEFAULT_SOURCE_NAME)
                    ps.setString(2, DEFAULT_SOURCE_URL)
                    ps.executeUpdate()
                }
            }
            c.prepareStatement("INSERT IGNORE INTO app_settings(k, v) VALUES(?, ?)").use { ps ->
                TvSettings().toMap().forEach { (k, v) ->
                    ps.setString(1, k); ps.setString(2, v); ps.addBatch()
                }
                ps.executeBatch()
            }
        }
        ready = true
    }

    /** Bumps the revision number the TV polls, so it reloads right away. */
    private fun touch(c: Connection) {
        c.prepareStatement("INSERT INTO app_settings(k, v) VALUES('rev', ?) ON DUPLICATE KEY UPDATE v = VALUES(v)").use { ps ->
            ps.setString(1, System.currentTimeMillis().toString()); ps.executeUpdate()
        }
    }

    private suspend fun mutate(block: (Connection) -> Unit) {
        ensureReady()
        Db.run { c -> block(c); touch(c) }
    }

    // ───────── reads ─────────

    private fun readSettings(c: Connection): TvSettings {
        val map = HashMap<String, String>()
        c.createStatement().use { st ->
            st.executeQuery("SELECT k, v FROM app_settings").use { rs ->
                while (rs.next()) map[rs.getString(1)] = rs.getString(2) ?: ""
            }
        }
        return TvSettings.fromMap(map)
    }

    private fun readVideos(c: Connection): List<VideoItem> =
        c.createStatement().use { st ->
            st.executeQuery(
                "SELECT id, name, image_url, video_url, description, rating, release_year, backdrop_url, kind, trailer_url, runtime, certificate, genres, imdb_id, cast_names FROM media_items ORDER BY id DESC"
            ).use { rs ->
                val out = ArrayList<VideoItem>()
                while (rs.next()) {
                    out.add(
                        VideoItem(
                            rs.getInt(1), rs.getString(2) ?: "", rs.getString(3) ?: "", rs.getString(4) ?: "",
                            rs.getString(5) ?: "", rs.getString(6) ?: "", rs.getString(7) ?: "", rs.getString(8) ?: "",
                            rs.getString(9) ?: KIND_MOVIE,
                            trailerUrl = rs.getString(10) ?: "", runtime = rs.getString(11) ?: "",
                            certificate = rs.getString(12) ?: "", genres = rs.getString(13) ?: "",
                            imdbId = rs.getString(14) ?: "", cast = rs.getString(15) ?: "",
                        )
                    )
                }
                out
            }
        }

    private fun readFavorites(c: Connection): List<Channel> =
        c.createStatement().use { st ->
            st.executeQuery("SELECT name, logo_url, stream_url, group_title, list_name FROM favorites ORDER BY id").use { rs ->
                val out = ArrayList<Channel>()
                while (rs.next()) {
                    out.add(
                        Channel(
                            rs.getString(1) ?: "", rs.getString(2) ?: "", rs.getString(3) ?: "", rs.getString(4) ?: "",
                            (rs.getString(5) ?: DEFAULT_LIST).ifBlank { DEFAULT_LIST },
                        )
                    )
                }
                out
            }
        }

    private fun readSources(c: Connection): List<IptvSource> =
        c.createStatement().use { st ->
            st.executeQuery("SELECT id, name, url FROM iptv_sources ORDER BY id").use { rs ->
                val out = ArrayList<IptvSource>()
                while (rs.next()) out.add(IptvSource(rs.getInt(1), rs.getString(2) ?: "", rs.getString(3) ?: ""))
                out
            }
        }

    private fun readEpisodes(c: Connection): List<Episode> =
        c.createStatement().use { st ->
            st.executeQuery("SELECT id, media_id, season, ep_number, title, video_url FROM episodes ORDER BY media_id, season, ep_number, id").use { rs ->
                val out = ArrayList<Episode>()
                while (rs.next()) {
                    out.add(Episode(rs.getInt(1), rs.getInt(2), rs.getInt(3), rs.getInt(4), rs.getString(5) ?: "", rs.getString(6) ?: ""))
                }
                out
            }
        }

    suspend fun loadHome(): HomeData {
        ensureReady()
        return Db.run { c -> HomeData(readSettings(c), readVideos(c), readFavorites(c), readEpisodes(c)) }
    }

    suspend fun loadAll(): AdminData {
        ensureReady()
        return Db.run { c -> AdminData(readSources(c), readVideos(c), readFavorites(c), readSettings(c), readEpisodes(c)) }
    }

    // ───────── IPTV sources ─────────

    suspend fun addSource(name: String, url: String) = mutate { c ->
        c.prepareStatement("INSERT INTO iptv_sources(name, url) VALUES(?, ?)").use { ps ->
            ps.setString(1, name.clean(120)); ps.setString(2, url.clean(1000)); ps.executeUpdate()
        }
    }

    suspend fun deleteSource(id: Int) = mutate { c ->
        c.prepareStatement("DELETE FROM iptv_sources WHERE id = ?").use { ps -> ps.setInt(1, id); ps.executeUpdate() }
    }

    // ───────── favourite channels (in custom lists) ─────────

    suspend fun addFavorite(ch: Channel) = mutate { c ->
        val exists = c.prepareStatement("SELECT 1 FROM favorites WHERE stream_url = ? LIMIT 1").use { ps ->
            ps.setString(1, ch.streamUrl.clean(1000))
            ps.executeQuery().use { it.next() }
        }
        if (!exists) {
            c.prepareStatement("INSERT INTO favorites(name, logo_url, stream_url, group_title, list_name) VALUES(?, ?, ?, ?, ?)").use { ps ->
                ps.setString(1, ch.name.clean(255))
                ps.setString(2, ch.logoUrl.clean(1000))
                ps.setString(3, ch.streamUrl.clean(1000))
                ps.setString(4, ch.group.clean(255))
                ps.setString(5, ch.listName.clean(80).ifBlank { DEFAULT_LIST })
                ps.executeUpdate()
            }
        }
    }

    suspend fun removeFavorite(streamUrl: String) = mutate { c ->
        c.prepareStatement("DELETE FROM favorites WHERE stream_url = ?").use { ps ->
            ps.setString(1, streamUrl.clean(1000)); ps.executeUpdate()
        }
    }

    // ───────── movies / videos ─────────

    /** id == 0 inserts a new item, otherwise updates the existing one. */
    suspend fun saveVideo(v: VideoItem) = mutate { c ->
        val cols = "name, image_url, video_url, description, rating, release_year, backdrop_url, kind, trailer_url, runtime, certificate, genres, imdb_id, cast_names"
        val sql = if (v.id == 0) {
            "INSERT INTO media_items($cols) VALUES(?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)"
        } else {
            "UPDATE media_items SET " + cols.split(", ").joinToString(", ") { "$it = ?" } + " WHERE id = ?"
        }
        c.prepareStatement(sql).use { ps ->
            ps.setString(1, v.name.clean(255)); ps.setString(2, v.imageUrl.clean(1000)); ps.setString(3, v.videoUrl.clean(1000))
            ps.setString(4, v.description.clean(1000)); ps.setString(5, v.rating.clean(10))
            ps.setString(6, v.year.clean(8)); ps.setString(7, v.backdropUrl.clean(1000))
            ps.setString(8, if (v.kind == KIND_SERIES) KIND_SERIES else KIND_MOVIE)
            ps.setString(9, v.trailerUrl.clean(500)); ps.setString(10, v.runtime.clean(20)); ps.setString(11, v.certificate.clean(20))
            ps.setString(12, v.genres.clean(150)); ps.setString(13, v.imdbId.clean(20)); ps.setString(14, v.cast.clean(255))
            if (v.id != 0) ps.setInt(15, v.id)
            ps.executeUpdate()
        }
    }

    suspend fun deleteVideo(id: Int) = mutate { c ->
        c.prepareStatement("DELETE FROM episodes WHERE media_id = ?").use { ps -> ps.setInt(1, id); ps.executeUpdate() }
        c.prepareStatement("DELETE FROM media_items WHERE id = ?").use { ps -> ps.setInt(1, id); ps.executeUpdate() }
    }

    // ───────── web-series episodes ─────────

    /** id == 0 inserts, otherwise updates. */
    suspend fun saveEpisode(e: Episode) = mutate { c ->
        val sql = if (e.id == 0) {
            "INSERT INTO episodes(season, ep_number, title, video_url, media_id) VALUES(?, ?, ?, ?, ?)"
        } else {
            "UPDATE episodes SET season = ?, ep_number = ?, title = ?, video_url = ? WHERE id = ?"
        }
        c.prepareStatement(sql).use { ps ->
            ps.setInt(1, e.season); ps.setInt(2, e.number)
            ps.setString(3, e.title.clean(255)); ps.setString(4, e.url.clean(1000))
            ps.setInt(5, if (e.id == 0) e.mediaId else e.id)
            ps.executeUpdate()
        }
    }

    suspend fun addEpisodes(list: List<Episode>) = mutate { c ->
        c.prepareStatement("INSERT INTO episodes(season, ep_number, title, video_url, media_id) VALUES(?, ?, ?, ?, ?)").use { ps ->
            list.forEach { e ->
                ps.setInt(1, e.season); ps.setInt(2, e.number)
                ps.setString(3, e.title.clean(255)); ps.setString(4, e.url.clean(1000)); ps.setInt(5, e.mediaId)
                ps.addBatch()
            }
            ps.executeBatch()
        }
    }

    suspend fun deleteEpisode(id: Int) = mutate { c ->
        c.prepareStatement("DELETE FROM episodes WHERE id = ?").use { ps -> ps.setInt(1, id); ps.executeUpdate() }
    }

    // ───────── TV settings ─────────

    suspend fun saveSettings(s: TvSettings) = mutate { c ->
        c.prepareStatement("INSERT INTO app_settings(k, v) VALUES(?, ?) ON DUPLICATE KEY UPDATE v = VALUES(v)").use { ps ->
            s.toMap().forEach { (k, v) ->
                ps.setString(1, k); ps.setString(2, v.clean(1000)); ps.addBatch()
            }
            ps.executeBatch()
        }
    }

    // ───────── change detection for the TV ─────────

    /** Revision number bumped by every admin change; TVs poll this tiny value. */
    suspend fun revision(): Long {
        ensureReady()
        return Db.run { c ->
            c.createStatement().use { st ->
                st.executeQuery("SELECT v FROM app_settings WHERE k = 'rev'").use { rs ->
                    if (rs.next()) rs.getString(1)?.toLongOrNull() ?: 0L else 0L
                }
            }
        }
    }
}
