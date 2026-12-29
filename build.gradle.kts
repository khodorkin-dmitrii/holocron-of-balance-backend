plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    application
}

kotlin { jvmToolchain(21) }
application { mainClass.set("com.yavin.holocron.backend.MainKt") }

dependencies {
    implementation(libs.ktor.core)
    implementation(libs.ktor.cio)
    implementation(libs.ktor.negotiation)
    implementation(libs.ktor.json)
    implementation(libs.ktor.status)
    implementation(libs.coroutines)
    implementation(libs.serialization)
    implementation(libs.postgres)
    implementation(libs.hikari)
    implementation(libs.flyway.core)
    implementation(libs.flyway.postgres)
    runtimeOnly(libs.logback)
    testImplementation(libs.ktor.test)
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.testcontainers.postgres)
    testRuntimeOnly(libs.junit.launcher)
}

tasks.test { useJUnitPlatform { excludeTags("postgres") } }
val integrationTest by tasks.registering(Test::class) {
    description = "Runs real PostgreSQL tests using Docker (required, never silently skipped)."
    group = "verification"
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
    useJUnitPlatform { includeTags("postgres") }
    shouldRunAfter(tasks.test)
}
tasks.check { dependsOn(integrationTest) }
