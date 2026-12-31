package com.yavin.holocron.backend

import com.mongodb.MongoWriteException
import com.mongodb.client.model.Filters.eq
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.put
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.testApplication
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import org.bson.BsonDocument
import org.bson.Document
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.testcontainers.containers.MongoDBContainer
import org.testcontainers.utility.DockerImageName

@Tag("mongodb")
class MongoIntegrationTest {
    @Test
    fun `real unique index Int64 concurrent PUT restart outage and recovery`() = runBlocking {
        MongoDBContainer(DockerImageName.parse("mongo:8.0.17")).use { mongo ->
            mongo.start()
            val config = Config(8080, mongo.replicaSetUrl, "holocron_test")
            val expected = listOf(Favorite("film", 999), Favorite("film", 2147483648L), Favorite("person", Long.MAX_VALUE))
            openMongoClient(config).use { mongoClient ->
                val database = mongoClient.getDatabase(config.mongoDatabase)
                val store = MongoFavoritesStore(database)
                store.initialize()
                store.initialize()
                assertEquals(1L, database.getCollection<Document>("profiles").countDocuments())
                val indexes = database.getCollection<Document>("favorites").listIndexes().toList()
                assertTrue(indexes.any { it.getString("name") == "favorite_identity" && it.getBoolean("unique") == true })
                testApplication {
                    application { favoritesModule(store) }
                    assertEquals(HttpStatusCode.OK, client.get("/health").status)
                    assertEquals("[]", client.get("/v1/me/favorites").bodyAsText())
                    coroutineScope {
                        (1..80).map { async { client.put("/v1/me/favorites/film/999").status } }
                            .awaitAll().forEach { assertEquals(HttpStatusCode.NoContent, it) }
                    }
                    for (key in listOf("film/2147483648", "person/${Long.MAX_VALUE}")) {
                        assertEquals(HttpStatusCode.NoContent, client.put("/v1/me/favorites/$key").status)
                    }
                    assertEquals(expected, Json.decodeFromString<List<Favorite>>(client.get("/v1/me/favorites").bodyAsText()))
                }
                val raw = database.getCollection<BsonDocument>("favorites").find().toList()
                assertEquals(3, raw.size)
                assertTrue(raw.all { it["entityId"]!!.isInt64 })
                assertTrue(raw.all { it["profileId"]!!.asString().value == DEMO_PROFILE_ID })
                val duplicate = Document("profileId", DEMO_PROFILE_ID).append("entityType", "film").append("entityId", 999L)
                assertThrows(MongoWriteException::class.java) {
                    runBlocking { database.getCollection<Document>("favorites").insertOne(duplicate) }
                }
            }
            openMongoClient(config).use { mongoClient ->
                val database = mongoClient.getDatabase(config.mongoDatabase)
                val store = MongoFavoritesStore(database)
                store.initialize()
                assertEquals(1L, database.getCollection<Document>("profiles").countDocuments(eq("_id", DEMO_PROFILE_ID)))
                testApplication {
                    application { favoritesModule(store) }
                    assertEquals(expected, Json.decodeFromString<List<Favorite>>(client.get("/v1/me/favorites").bodyAsText()))
                    // Keep Docker's randomly published endpoint stable while making the real DB unavailable.
                    // Full container recreation is covered separately by the Compose HTTP smoke.
                    mongo.dockerClient.pauseContainerCmd(mongo.containerId).exec()
                    try {
                        assertEquals(HttpStatusCode.ServiceUnavailable, client.get("/health").status)
                        for (response in listOf(client.get("/v1/me/favorites"), client.put("/v1/me/favorites/film/999"),
                            client.delete("/v1/me/favorites/film/998"))) {
                            assertEquals(HttpStatusCode.ServiceUnavailable, response.status)
                            assertEquals(ApiError("Database is temporarily unavailable."),
                                Json.decodeFromString<ApiError>(response.bodyAsText()))
                        }
                    } finally {
                        mongo.dockerClient.unpauseContainerCmd(mongo.containerId).exec()
                    }
                    withTimeout(45_000) {
                        while (client.get("/health").status != HttpStatusCode.OK) delay(250)
                    }
                    assertEquals(expected, Json.decodeFromString<List<Favorite>>(client.get("/v1/me/favorites").bodyAsText()))
                    for (favorite in expected) repeat(2) {
                        assertEquals(HttpStatusCode.NoContent,
                            client.delete("/v1/me/favorites/${favorite.type}/${favorite.id}").status)
                    }
                    assertEquals("[]", client.get("/v1/me/favorites").bodyAsText())
                }
            }
        }
    }
}
