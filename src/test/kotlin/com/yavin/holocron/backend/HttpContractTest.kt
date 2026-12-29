package com.yavin.holocron.backend

import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.put
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.sql.SQLException

class HttpContractTest {
    private class MemoryStore : FavoritesStore {
        val favorites = mutableSetOf<Favorite>()
        var healthy = true
        private fun checkDatabase() { if (!healthy) throw SQLException("private connection/password") }
        override suspend fun list(): List<Favorite> {
            checkDatabase()
            return favorites.sortedWith(compareBy({ it.type }, { it.id }))
        }
        override suspend fun put(favorite: Favorite) { checkDatabase(); favorites.add(favorite) }
        override suspend fun delete(favorite: Favorite) { checkDatabase(); favorites.remove(favorite) }
        override suspend fun isHealthy() = healthy
    }

    @Test
    fun `empty repeated mutations both types numeric ordering and Long range`() = testApplication {
        application { favoritesModule(MemoryStore()) }
        assertEquals(HttpStatusCode.OK, client.get("/health").status)
        val empty = client.get("/v1/me/favorites")
        assertEquals(HttpStatusCode.OK, empty.status)
        assertEquals("[]", empty.bodyAsText())
        assertTrue(empty.headers["Content-Type"]!!.startsWith("application/json"))
        val keys = listOf("person/1", "film/10", "film/2", "film/999", "person/${Long.MAX_VALUE}")
        for (key in keys) repeat(2) {
            val result = client.put("/v1/me/favorites/$key")
            assertEquals(HttpStatusCode.NoContent, result.status)
            assertEquals("", result.bodyAsText())
        }
        val actual = Json.decodeFromString<List<Favorite>>(client.get("/v1/me/favorites").bodyAsText())
        assertEquals(listOf(Favorite("film", 2), Favorite("film", 10), Favorite("film", 999),
            Favorite("person", 1), Favorite("person", Long.MAX_VALUE)), actual)
        for (key in keys) repeat(2) {
            assertEquals(HttpStatusCode.NoContent, client.delete("/v1/me/favorites/$key").status)
        }
        assertEquals("[]", client.get("/v1/me/favorites").bodyAsText())
    }

    @Test
    fun `invalid keys produce clear JSON errors on both mutation routes`() = testApplication {
        application { favoritesModule(MemoryStore()) }
        for (key in listOf("planet/1", "Film/1", "films/1", "film/0", "person/-1", "film/nope",
            "film/1.5", "film/9223372036854775808", "film/999999999999999999999999")) {
            for (response in listOf(client.put("/v1/me/favorites/$key"), client.delete("/v1/me/favorites/$key"))) {
                assertEquals(HttpStatusCode.BadRequest, response.status, key)
                val error = Json.decodeFromString<ApiError>(response.bodyAsText())
                assertTrue(error.error.isNotBlank())
            }
        }
        assertEquals("[]", client.get("/v1/me/favorites").bodyAsText())
    }

    @Test
    fun `database outage is controlled and recovery restores readiness`() = testApplication {
        val store = MemoryStore()
        application { favoritesModule(store) }
        assertEquals(HttpStatusCode.OK, client.get("/health").status)
        store.healthy = false
        for (response in listOf(client.get("/health"), client.get("/v1/me/favorites"),
            client.put("/v1/me/favorites/film/1"), client.delete("/v1/me/favorites/person/1"))) {
            assertEquals(HttpStatusCode.ServiceUnavailable, response.status)
            assertFalse(response.bodyAsText().contains("private"))
        }
        store.healthy = true
        assertEquals(HttpStatusCode.OK, client.get("/health").status)
    }

    @Test
    fun `unexpected error does not expose internals`() = testApplication {
        val store = object : FavoritesStore {
            override suspend fun list(): List<Favorite> = error("private details")
            override suspend fun put(favorite: Favorite) = Unit
            override suspend fun delete(favorite: Favorite) = Unit
            override suspend fun isHealthy() = true
        }
        application { favoritesModule(store) }
        val response = client.get("/v1/me/favorites")
        assertEquals(HttpStatusCode.InternalServerError, response.status)
        assertEquals(ApiError("Internal server error."), Json.decodeFromString<ApiError>(response.bodyAsText()))
    }
}
