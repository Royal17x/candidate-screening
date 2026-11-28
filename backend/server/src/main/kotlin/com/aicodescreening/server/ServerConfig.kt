package com.aicodescreening.server

internal const val DEFAULT_SESSION_REQUESTS_PER_HOUR = 60
data class ServerConfig(
    val host: String,
    val port: Int,
    val sessionRequestsPerHour: Int = DEFAULT_SESSION_REQUESTS_PER_HOUR
) {
    init {
        require(host.isNotBlank()) {
            "SERVER_HOST не должен быть пустым"
        }
        require(port in 1..65535) {
            "SERVER_PORT должен быть в диапазоне от 1 до 65535"
        }
        require(sessionRequestsPerHour > 0) {
            "SESSION_REQUESTS_PER_HOUR должен быть больше нуля"
        }
    }
}

fun loadServerConfig(
    environment: Map<String, String> = System.getenv()
): ServerConfig {
    val host = (environment["SERVER_HOST"] ?: "127.0.0.1").trim()
    val portText = environment["SERVER_PORT"] ?: "8080"

    val port = portText.toIntOrNull()
        ?: throw IllegalArgumentException(
            "SERVER_PORT должен быть целым числом"
        )

    val sessionRequestsPerHour = environment["SESSION_REQUESTS_PER_HOUR"]
        ?.let { value ->
            value.toIntOrNull()
                ?: throw IllegalArgumentException(
                    "SESSION_REQUESTS_PER_HOUR должен быть целым числом"
                )
        }
        ?: DEFAULT_SESSION_REQUESTS_PER_HOUR

    return ServerConfig(
        host = host,
        port = port,
        sessionRequestsPerHour = sessionRequestsPerHour
    )
}