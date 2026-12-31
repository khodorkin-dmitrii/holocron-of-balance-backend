package com.yavin.holocron.backend

import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import kotlinx.coroutines.runBlocking
import kotlin.system.exitProcess

fun main() {
    try {
        val config = Config.fromEnvironment()
        openMongoClient(config).use { client ->
            val store = MongoFavoritesStore(client.getDatabase(config.mongoDatabase))
            // The profile and unique index must exist before HTTP is published.
            runBlocking { store.initialize() }
            embeddedServer(CIO, host = "0.0.0.0", port = config.port) {
                favoritesModule(store)
            }.start(wait = true)
        }
    } catch (_: Exception) {
        System.err.println("Startup failed. Check runtime configuration and database availability.")
        exitProcess(1)
    }
}
