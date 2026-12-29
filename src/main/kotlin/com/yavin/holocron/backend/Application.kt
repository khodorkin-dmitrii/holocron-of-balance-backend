package com.yavin.holocron.backend

import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.call
import io.ktor.server.application.install
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.response.respond
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.put
import io.ktor.server.routing.routing
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import java.sql.SQLException

@Serializable
data class ApiError(val error: String)

@Serializable
data class Health(val status: String)

fun Application.favoritesModule(store: FavoritesStore) {
    install(ContentNegotiation) { json() }
    install(StatusPages) {
        exception<SQLException> { call, _ ->
            call.respond(HttpStatusCode.ServiceUnavailable, ApiError("Database is temporarily unavailable."))
        }
        exception<Throwable> { call, cause ->
            if (cause is CancellationException) throw cause
            call.respond(HttpStatusCode.InternalServerError, ApiError("Internal server error."))
        }
    }
    routing {
        get("/health") {
            if (store.isHealthy()) call.respond(Health("ready"))
            else call.respond(HttpStatusCode.ServiceUnavailable, Health("unavailable"))
        }
        get("/v1/me/favorites") { call.respond(store.list()) }
        put("/v1/me/favorites/{type}/{id}") {
            val favorite = try {
                Favorite.fromPath(call.parameters["type"], call.parameters["id"])
            } catch (error: IllegalArgumentException) {
                return@put call.respond(HttpStatusCode.BadRequest, ApiError(error.message!!))
            }
            store.put(favorite)
            call.respond(HttpStatusCode.NoContent)
        }
        delete("/v1/me/favorites/{type}/{id}") {
            val favorite = try {
                Favorite.fromPath(call.parameters["type"], call.parameters["id"])
            } catch (error: IllegalArgumentException) {
                return@delete call.respond(HttpStatusCode.BadRequest, ApiError(error.message!!))
            }
            store.delete(favorite)
            call.respond(HttpStatusCode.NoContent)
        }
    }
}
