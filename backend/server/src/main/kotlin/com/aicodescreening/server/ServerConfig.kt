package com.aicodescreening.server

data class ServerConfig(
    val host: String,
    val port: Int
) {
    init {
        require(host.isNotBlank()) {
            "SERVER_HOST не должен быть пустым"
        }
        require(port in 1..65535) {
            "SERVER_PORT должен быть в диапазоне от 1 до 65535"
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

    return ServerConfig(
        host = host,
        port = port
    )
}