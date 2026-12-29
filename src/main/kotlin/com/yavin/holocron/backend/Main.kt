package com.yavin.holocron.backend

import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import kotlin.system.exitProcess

fun main() {
    try {
        val config = Config.fromEnvironment()
        openDatabase(config).use { database ->
            // Readiness is published only after all versioned migrations succeed.
            migrate(database)
            embeddedServer(CIO, host = "0.0.0.0", port = config.port) {
                favoritesModule(JdbcFavoritesStore(database))
            }.start(wait = true)
        }
    } catch (_: Exception) {
        System.err.println("Startup failed. Check runtime configuration and database availability.")
        exitProcess(1)
    }
}
