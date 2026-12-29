package com.yavin.holocron.backend

import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.put
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.testApplication
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.testcontainers.containers.PostgreSQLContainer
import java.sql.SQLException

@Tag("postgres")
class PostgresIntegrationTest {
    @Test
    fun `real migrations constraints concurrent PUT restart and database outage`() {
        PostgreSQLContainer<Nothing>("postgres:17.7-alpine").use { postgres ->
            postgres.start() // Docker is required: a missing runtime must fail this task.
            val config = Config(8080, postgres.jdbcUrl, postgres.username, postgres.password)
            openDatabase(config).use { database ->
                migrate(database)
                migrate(database)
                testApplication {
                    application { favoritesModule(JdbcFavoritesStore(database)) }
                    assertEquals(HttpStatusCode.OK, client.get("/health").status)
                    assertEquals("[]", client.get("/v1/me/favorites").bodyAsText())
                    coroutineScope {
                        (1..20).map { async { client.put("/v1/me/favorites/film/999").status } }
                            .awaitAll().forEach { assertEquals(HttpStatusCode.NoContent, it) }
                    }
                    assertEquals(HttpStatusCode.NoContent, client.put("/v1/me/favorites/person/${Long.MAX_VALUE}").status)
                    assertEquals(listOf(Favorite("film", 999), Favorite("person", Long.MAX_VALUE)),
                        Json.decodeFromString<List<Favorite>>(client.get("/v1/me/favorites").bodyAsText()))
                }
                database.connection.use { connection ->
                    connection.createStatement().use { statement ->
                        statement.executeQuery("SELECT count(*) FROM profiles").use {
                            assertTrue(it.next()); assertEquals(1, it.getInt(1))
                        }
                        for (sql in listOf(
                            "INSERT INTO favorites VALUES ('$DEMO_PROFILE_ID', 'film', 0)",
                            "INSERT INTO favorites VALUES ('$DEMO_PROFILE_ID', 'planet', 1)",
                            "INSERT INTO favorites VALUES ('00000000-0000-0000-0000-000000000002', 'film', 1)",
                            "INSERT INTO favorites VALUES ('$DEMO_PROFILE_ID', 'film', 999)",
                        )) assertThrows(SQLException::class.java) { statement.executeUpdate(sql) }
                    }
                }
            }
            // Recreate application/pool against the same DB, then rerun migrations.
            openDatabase(config).use { database ->
                migrate(database)
                testApplication {
                    application { favoritesModule(JdbcFavoritesStore(database)) }
                    val persisted = Json.decodeFromString<List<Favorite>>(client.get("/v1/me/favorites").bodyAsText())
                    assertEquals(listOf(Favorite("film", 999), Favorite("person", Long.MAX_VALUE)), persisted)
                    for (favorite in persisted) repeat(2) {
                        assertEquals(HttpStatusCode.NoContent,
                            client.delete("/v1/me/favorites/${favorite.type}/${favorite.id}").status)
                    }
                    assertEquals("[]", client.get("/v1/me/favorites").bodyAsText())
                    postgres.dockerClient.stopContainerCmd(postgres.containerId).exec()
                    assertEquals(HttpStatusCode.ServiceUnavailable, client.get("/health").status)
                    val failedRead = client.get("/v1/me/favorites")
                    assertEquals(HttpStatusCode.ServiceUnavailable, failedRead.status)
                    assertEquals(ApiError("Database is temporarily unavailable."),
                        Json.decodeFromString<ApiError>(failedRead.bodyAsText()))
                }
            }
        }
    }
}
