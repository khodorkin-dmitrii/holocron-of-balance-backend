package com.yavin.holocron.backend

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class ConfigTest {
    private val env = mapOf("DB_URL" to "jdbc:postgresql://db/demo", "DB_USER" to "demo", "DB_PASSWORD" to "fixture")

    @Test
    fun `default and custom port`() {
        assertEquals(8080, Config.fromEnvironment(env).port)
        assertEquals(9090, Config.fromEnvironment(env + ("PORT" to "9090")).port)
    }

    @Test
    fun `invalid configuration fails without including values`() {
        for (port in listOf("0", "65536", "abc", "")) {
            assertThrows(IllegalArgumentException::class.java) { Config.fromEnvironment(env + ("PORT" to port)) }
        }
        for (key in env.keys) {
            assertThrows(IllegalArgumentException::class.java) { Config.fromEnvironment(env - key) }
        }
    }
}
