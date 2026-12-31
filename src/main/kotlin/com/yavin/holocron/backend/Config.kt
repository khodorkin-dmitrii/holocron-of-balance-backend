package com.yavin.holocron.backend

class Config(
    val port: Int,
    val mongoUri: String,
    val mongoDatabase: String,
    val mongoUser: String? = null,
    val mongoPassword: String? = null,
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
            val user = env["MONGO_USER"]?.takeIf { it.isNotBlank() }
            val password = env["MONGO_PASSWORD"]?.takeIf { it.isNotBlank() }
            require((user == null) == (password == null)) { "MONGO_USER and MONGO_PASSWORD must be supplied together." }
            return Config(port, required("MONGO_URI"), required("MONGO_DATABASE"), user, password)
        }
    }
}
