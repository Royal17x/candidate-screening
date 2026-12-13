package com.example.aicodescreening.repositoryanalysis

import com.example.aicodescreening.model.Entry
import com.example.aicodescreening.model.SourceLanguage

/** Определяет языки по исходникам, а библиотеки по манифестам проекта. */
internal object TechDetector {
    private val manifestNames = setOf(
        "build.gradle", "build.gradle.kts", "settings.gradle.kts", "settings.gradle",
        "libs.versions.toml", "pom.xml", "gradle.properties", "package.json", "tsconfig.json",
        "pyproject.toml", "requirements.txt", "go.mod", "cargo.toml", "pubspec.yaml", "package.swift",
        "cmakelists.txt", "composer.json", "gemfile"
    )

    fun isManifest(path: String): Boolean {
        val name = path.substringAfterLast('/').lowercase()
        return name in manifestNames || name.endsWith(".csproj")
    }

    private val markers: List<Pair<String, Regex>> = listOf(
        "Kotlin Multiplatform" to Regex("(?i)kotlin\\(\"multiplatform\"\\)|kotlin[.-]multiplatform|kotlinMultiplatform"),
        "kotlinx.rpc" to Regex("""(?i)\bkotlinx[.-]rpc\b|\brpc-krpc\b"""),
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
        "ktlint" to Regex("(?i)ktlint"),
        "React" to Regex("(?i)\"react\"\\s*:"),
        "React Native" to Regex("(?i)\"react-native\"\\s*:"),
        "Next.js" to Regex("(?i)\"next\"\\s*:"),
        "Vue" to Regex("(?i)\"vue\"\\s*:"),
        "Angular" to Regex("(?i)\"@angular/core\"\\s*:"),
        "Express" to Regex("(?i)\"express\"\\s*:"),
        "FastAPI" to Regex("(?i)\\bfastapi\\b"),
        "Django" to Regex("(?i)\\bdjango\\b"),
        "Flask" to Regex("(?i)\\bflask\\b"),
        "Flutter" to Regex("(?i)\\bsdk:\\s*flutter\\b"),
        "ASP.NET Core" to Regex("(?i)Microsoft\\.NET\\.Sdk\\.Web|Microsoft\\.AspNetCore"),
        "Electron" to Regex("(?i)\"electron\"\\s*:"),
        "Avalonia" to Regex("(?i)\\bAvalonia\\b"),
        "JavaFX" to Regex("(?i)\\borg\\.openjfx\\b|\\bjavafx-"),
        "Qt" to Regex("(?i)\\bQt[56]::|find_package\\(Qt[56]")
    )

    fun detect(entries: List<Entry>, manifests: Map<String, String>, languages: List<SourceLanguage>): List<String> {
        val result = languages.mapTo(linkedSetOf()) { it.title }
        val joined = manifests.values.joinToString("\n")
        for ((name, pattern) in markers) {
            if (pattern.containsMatchIn(joined)) result += name
        }
        val paths = entries.map { it.path.lowercase() }
        if (SourceLanguage.KOTLIN in languages && paths.any { "/commonmain/" in "/$it" }) {
            result += "Kotlin Multiplatform"
        }
        if (paths.any { it.endsWith(".csproj") }) result += ".NET"
        if (paths.any { it.endsWith("/androidmanifest.xml") }) result += "Android"
        if (paths.any { it.startsWith(".github/workflows/") }) result += "GitHub Actions"
        if (paths.any { it.endsWith("dockerfile") || it.contains("docker-compose") }) result += "Docker"
        return result.toList()
    }
}
