package com.yavin.holocron.backend

import com.mongodb.ConnectionString
import com.mongodb.MongoClientSettings
import com.mongodb.MongoCredential
import com.mongodb.MongoException
import com.mongodb.MongoWriteException
import com.mongodb.client.model.Collation
import com.mongodb.client.model.Filters.and
import com.mongodb.client.model.Filters.eq
import com.mongodb.client.model.IndexOptions
import com.mongodb.client.model.Indexes.ascending
import com.mongodb.client.model.Sorts
import com.mongodb.client.model.UpdateOptions
import com.mongodb.client.model.Updates.setOnInsert
import com.mongodb.kotlin.client.coroutine.MongoClient
import com.mongodb.kotlin.client.coroutine.MongoDatabase
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.toList
import org.bson.Document
import java.util.concurrent.TimeUnit

const val DEMO_PROFILE_ID = "00000000-0000-0000-0000-000000000001"

fun openMongoClient(config: Config): MongoClient = MongoClient.create(
    MongoClientSettings.builder()
        .applyConnectionString(ConnectionString(config.mongoUri))
        .applyToClusterSettings { it.serverSelectionTimeout(3, TimeUnit.SECONDS) }
        .applyToSocketSettings {
            it.connectTimeout(2, TimeUnit.SECONDS).readTimeout(3, TimeUnit.SECONDS)
        }
        .apply {
            if (config.mongoUser != null) credential(
                MongoCredential.createCredential(config.mongoUser, "admin", config.mongoPassword!!.toCharArray())
            )
        }
        .build()
)

class MongoFavoritesStore(private val database: MongoDatabase) : FavoritesStore {
    private val favorites = database.getCollection<Document>("favorites")

    suspend fun initialize() {
        database.getCollection<Document>("profiles").updateOne(
            eq("_id", DEMO_PROFILE_ID), setOnInsert("demo", true), UpdateOptions().upsert(true),
        )
        favorites.createIndex(
            ascending("profileId", "entityType", "entityId"),
            IndexOptions().unique(true).name("favorite_identity").collation(Collation.builder().locale("simple").build()),
        )
    }

    override suspend fun list(): List<Favorite> = databaseOperation {
        favorites.find(eq("profileId", DEMO_PROFILE_ID))
            .collation(Collation.builder().locale("simple").build())
            .sort(Sorts.ascending("entityType", "entityId"))
            .map { Favorite(it.getString("entityType"), it.getLong("entityId")) }.toList()
    }

    override suspend fun put(favorite: Favorite): Unit = databaseOperation {
        val key = key(favorite)
        try {
            // Equality fields form the inserted document. Kotlin Long is encoded as BSON Int64.
            favorites.updateOne(key, setOnInsert("entityId", favorite.id), UpdateOptions().upsert(true))
        } catch (error: MongoWriteException) {
            // A racing upsert can lose to the unique index. Only acknowledge the exact existing key.
            if (error.error.code != 11000 || favorites.find(key).firstOrNull() == null) throw error
        }
    }

    override suspend fun delete(favorite: Favorite): Unit = databaseOperation {
        favorites.deleteOne(key(favorite))
    }

    override suspend fun isHealthy(): Boolean = try {
        database.runCommand(Document("ping", 1))
        true
    } catch (_: MongoException) {
        false
    }

    private fun key(favorite: Favorite) = and(
        eq("profileId", DEMO_PROFILE_ID), eq("entityType", favorite.type), eq("entityId", favorite.id),
    )

    private suspend fun <T> databaseOperation(block: suspend () -> T): T = try {
        block()
    } catch (_: MongoException) {
        throw StorageUnavailableException()
    }
}
