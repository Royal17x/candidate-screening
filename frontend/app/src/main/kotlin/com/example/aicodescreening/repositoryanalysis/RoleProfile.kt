package com.example.aicodescreening.repositoryanalysis

import com.example.aicodescreening.model.Roles

/**
 * Профиль направления: какие файлы и темы важнее для выбранной должности.
 */
internal data class RoleProfile(
    val key: String,
    val title: String,
    val pathHints: List<String>,
    val topicWeights: Map<String, Double>
) {
    fun includesPath(path: String): Boolean {
        val directories = path.substringBeforeLast('/', "").lowercase().split('/')
        return when (key) {
            "backend" -> directories.none { it in uiDirectories }
            "frontend" -> directories.none { it in serverDirectories }
            else -> true
        }
    }

    companion object {
        private val uiDirectories = setOf("frontend", "ui", "presentation", "screens", "mobile", "desktop")
        private val serverDirectories = setOf("backend", "server", "migrations", "database")

        private val android = RoleProfile(
            key = "android",
            title = "Мобильная разработка",
            pathHints = listOf("ui", "screen", "viewmodel", "data", "domain", "di", "feature", "presentation"),
            topicWeights = mapOf(
                "coroutines" to 1.0, "flow" to 1.0, "compose" to 1.0, "architecture" to 0.9,
                "mobile_ui" to 1.0, "network" to 0.8, "database" to 0.8, "errors" to 0.8, "testing" to 0.7
            )
        )

        private val backend = RoleProfile(
            key = "backend",
            title = "Backend",
            pathHints = listOf("service", "controller", "repository", "domain", "api", "routes", "server", "db", "application"),
            topicWeights = mapOf(
                "coroutines" to 1.0, "database" to 1.0, "network" to 0.9, "errors" to 0.9,
                "rpc" to 1.0, "architecture" to 0.9, "security" to 0.9, "testing" to 0.8, "flow" to 0.5
            )
        )

        private val multiplatform = RoleProfile(
            key = "kmp",
            title = "Kotlin Multiplatform",
            pathHints = listOf("commonmain", "shared", "androidmain", "iosmain", "expect", "actual", "domain", "data"),
            topicWeights = mapOf(
                "coroutines" to 1.0, "architecture" to 1.0, "network" to 0.9, "flow" to 0.9,
                "database" to 0.7, "errors" to 0.8, "compose" to 0.7, "testing" to 0.7, "security" to 0.5
            )
        )

        private val frontend = RoleProfile(
            key = "frontend",
            title = "Frontend",
            pathHints = listOf("component", "pages", "views", "hooks", "store", "frontend", "web"),
            topicWeights = mapOf(
                "web_ui" to 1.0, "network" to 0.9, "architecture" to 0.8, "testing" to 0.9, "errors" to 0.8
            )
        )

        private val fullStack = RoleProfile(
            key = "full_stack",
            title = "Full-stack",
            pathHints = listOf("client", "server", "frontend", "backend", "api", "schema", "routes", "components"),
            topicWeights = mapOf(
                "web_ui" to 1.0, "rpc" to 0.9, "network" to 1.0, "database" to 0.9, "testing" to 0.9,
                "architecture" to 0.9, "errors" to 0.9, "security" to 0.9, "coroutines" to 0.8, "flow" to 0.8
            )
        )

        private val desktop = RoleProfile(
            key = "desktop",
            title = "Десктопная разработка",
            pathHints = listOf("window", "dialog", "ui", "viewmodel", "desktop", "storage"),
            topicWeights = mapOf(
                "desktop_ui" to 1.0, "architecture" to 0.9, "errors" to 0.9, "testing" to 0.8, "database" to 0.8
            )
        )

        fun from(role: String): RoleProfile {
            val text = role.lowercase()
            return when {
                role == Roles.FRONTEND -> frontend
                role == Roles.FULL_STACK -> fullStack
                role == Roles.DESKTOP -> desktop
                text.contains("multiplatform") || text.contains("kmp") -> multiplatform
                text.contains("backend") || text.contains("бэк") || text.contains("сервер") -> backend
                else -> android
            }
        }
    }
}
