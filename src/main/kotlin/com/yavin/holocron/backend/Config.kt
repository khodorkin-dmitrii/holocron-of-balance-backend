package com.yavin.holocron.backend

class Config(
    val port: Int,
    val databaseUrl: String,
    val databaseUser: String,
    val databasePassword: String,
) {
    companion object {
        fun fromEnvironment(env: Map<String, String> = System.getenv()): Config {
            val port = env["PORT"]?.let {
                requireNotNull(it.toIntOrNull()?.takeIf { number -> number in 1..65535 }) {
                    "PORT must be between 1 and 65535."
                }
            } ?: 8080
            fun required(name: String): String = requireNotNull(env[name]?.takeIf { it.isNotBlank() }) {
                "$name is required."
            }
            return Config(port, required("DB_URL"), required("DB_USER"), required("DB_PASSWORD"))
        }
    }
}
