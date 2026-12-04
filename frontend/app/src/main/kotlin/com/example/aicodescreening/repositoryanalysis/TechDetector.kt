package com.example.aicodescreening.repositoryanalysis

import com.example.aicodescreening.model.Entry

/** Определяет стек Kotlin-проекта по скриптам сборки и каталогу версий. */
internal object TechDetector {
    /** Файлы, по которым определяется стек. */
    val manifestNames = setOf(
        "build.gradle", "build.gradle.kts", "settings.gradle.kts", "settings.gradle",
        "libs.versions.toml", "pom.xml", "gradle.properties"
    )

    private val markers: List<Pair<String, Regex>> = listOf(
        "Kotlin Multiplatform" to Regex("(?i)kotlin\\(\"multiplatform\"\\)|kotlin-multiplatform|kotlinMultiplatform"),
        "Android" to Regex("(?i)com\\.android\\.(application|library)|android-application|android\\s*\\{"),
        "Jetpack Compose" to Regex("(?i)androidx\\.compose|compose-bom|plugin\\.compose|compose\\s*=\\s*true"),
        "Coroutines" to Regex("(?i)kotlinx-coroutines|kotlinx\\.coroutines"),
        "kotlinx.serialization" to Regex("(?i)kotlinx-serialization|plugin\\.serialization|serialization-json"),
        "Ktor" to Regex("(?i)io\\.ktor|ktor-"),
        "Spring Boot" to Regex("(?i)spring-boot|org\\.springframework\\.boot"),
        "Exposed" to Regex("(?i)org\\.jetbrains\\.exposed|exposed-"),
        "Room" to Regex("(?i)androidx\\.room|room-runtime"),
        "SQLDelight" to Regex("(?i)sqldelight"),
        "DataStore" to Regex("(?i)androidx\\.datastore|datastore-"),
        "Hilt" to Regex("(?i)dagger\\.hilt|hilt-android"),
        "Koin" to Regex("(?i)io\\.insert-koin|koin-"),
        "Retrofit" to Regex("(?i)com\\.squareup\\.retrofit2|retrofit"),
        "OkHttp" to Regex("(?i)okhttp"),
        "Navigation Compose" to Regex("(?i)navigation-compose"),
        "Coil" to Regex("(?i)io\\.coil-kt|coil-compose"),
        "PostgreSQL" to Regex("(?i)postgresql"),
        "JUnit" to Regex("(?i)junit"),
        "MockK" to Regex("(?i)io\\.mockk|mockk"),
        "Turbine" to Regex("(?i)app\\.cash\\.turbine|turbine"),
        "detekt" to Regex("(?i)detekt"),
        "ktlint" to Regex("(?i)ktlint")
    )

    fun detect(entries: List<Entry>, manifests: Map<String, String>): List<String> {
        val result = linkedSetOf("Kotlin")
        val joined = manifests.values.joinToString("\n")
        for ((name, pattern) in markers) {
            if (pattern.containsMatchIn(joined)) result += name
        }
        val paths = entries.map { it.path.lowercase() }
        if (paths.any { it.startsWith(".github/workflows/") }) result += "GitHub Actions"
        if (paths.any { it.endsWith("dockerfile") || it.contains("docker-compose") }) result += "Docker"
        return result.take(10)
    }
}
