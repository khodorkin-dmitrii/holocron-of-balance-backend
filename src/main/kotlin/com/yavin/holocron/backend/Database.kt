package com.yavin.holocron.backend

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.flywaydb.core.Flyway
import java.sql.SQLException
import java.util.UUID
import javax.sql.DataSource

val DEMO_PROFILE_ID: UUID = UUID.fromString("00000000-0000-0000-0000-000000000001")

fun openDatabase(config: Config): HikariDataSource = HikariDataSource(HikariConfig().apply {
    jdbcUrl = config.databaseUrl
    username = config.databaseUser
    password = config.databasePassword
    maximumPoolSize = 5
    minimumIdle = 0
    connectionTimeout = 3000
    validationTimeout = 1000
    addDataSourceProperty("connectTimeout", "3")
    addDataSourceProperty("socketTimeout", "5")
    addDataSourceProperty("options", "-c statement_timeout=5000 -c lock_timeout=3000")
})

fun migrate(dataSource: DataSource) {
    Flyway.configure().dataSource(dataSource).locations("classpath:db/migration")
        .cleanDisabled(true).load().migrate()
}

class JdbcFavoritesStore(
    private val dataSource: DataSource,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) : FavoritesStore {
    override suspend fun list(): List<Favorite> = withContext(dispatcher) {
        dataSource.connection.use { connection ->
            connection.prepareStatement(
                "SELECT entity_type, entity_id FROM favorites WHERE profile_id = ? ORDER BY entity_type COLLATE \"C\", entity_id"
            ).use { statement ->
                statement.setObject(1, DEMO_PROFILE_ID)
                statement.executeQuery().use { rows ->
                    buildList { while (rows.next()) add(Favorite(rows.getString(1), rows.getLong(2))) }
                }
            }
        }
    }

    override suspend fun put(favorite: Favorite): Unit = mutate(
        "INSERT INTO favorites (profile_id, entity_type, entity_id) VALUES (?, ?, ?) ON CONFLICT DO NOTHING",
        favorite,
    )

    override suspend fun delete(favorite: Favorite): Unit = mutate(
        "DELETE FROM favorites WHERE profile_id = ? AND entity_type = ? AND entity_id = ?",
        favorite,
    )

    private suspend fun mutate(sql: String, favorite: Favorite): Unit = withContext(dispatcher) {
        dataSource.connection.use { connection ->
            connection.prepareStatement(sql).use { statement ->
                statement.setObject(1, DEMO_PROFILE_ID)
                statement.setString(2, favorite.type)
                statement.setLong(3, favorite.id)
                statement.executeUpdate()
            }
        }
    }

    override suspend fun isHealthy(): Boolean = withContext(dispatcher) {
        try {
            dataSource.connection.use { connection ->
                connection.prepareStatement("SELECT 1").use { statement ->
                    statement.executeQuery().use { it.next() && it.getInt(1) == 1 }
                }
            }
        } catch (_: SQLException) {
            false
        }
    }
}
