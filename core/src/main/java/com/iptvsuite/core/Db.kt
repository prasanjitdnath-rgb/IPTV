package com.iptvsuite.core

import java.sql.Connection
import java.sql.DriverManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Short-lived JDBC connections (free MySQL hosts allow very few simultaneous connections,
 * so we open, use and close one per operation).
 */
object Db {
    private fun open(): Connection {
        require(BuildConfig.DB_HOST.isNotBlank()) {
            "Database not configured. Create db.properties (see db.properties.example) and rebuild."
        }
        Class.forName("com.mysql.jdbc.Driver")
        val url = "jdbc:mysql://${BuildConfig.DB_HOST}:${BuildConfig.DB_PORT}/${BuildConfig.DB_NAME}" +
            "?useUnicode=true&characterEncoding=UTF-8&useSSL=false" +
            "&connectTimeout=12000&socketTimeout=30000"
        return DriverManager.getConnection(url, BuildConfig.DB_USER, BuildConfig.DB_PASS)
    }

    suspend fun <T> run(block: (Connection) -> T): T = withContext(Dispatchers.IO) {
        val c = open()
        try {
            block(c)
        } finally {
            runCatching { c.close() }
        }
    }
}
