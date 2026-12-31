package com.yavin.holocron.backend

import kotlinx.serialization.Serializable

@Serializable
data class Favorite(val type: String, val id: Long) {
    init {
        require(type == "film" || type == "person") { "Type must be film or person (lowercase)." }
        require(id > 0) { "ID must be a positive signed 64-bit integer." }
    }

    companion object {
        fun fromPath(type: String?, id: String?): Favorite {
            require(type == "film" || type == "person") { "Type must be film or person (lowercase)." }
            require(id != null && id.isNotEmpty() && id.all { it in '0'..'9' }) {
                "ID must be a positive signed 64-bit integer."
            }
            val number = requireNotNull(id.toLongOrNull()?.takeIf { it > 0 }) {
                "ID must be a positive signed 64-bit integer."
            }
            return Favorite(type, number)
        }
    }
}

interface FavoritesStore {
    suspend fun list(): List<Favorite>
    suspend fun put(favorite: Favorite)
    suspend fun delete(favorite: Favorite)
    suspend fun isHealthy(): Boolean
}

// No connection diagnostics cross the storage/HTTP boundary.
class StorageUnavailableException : RuntimeException()
