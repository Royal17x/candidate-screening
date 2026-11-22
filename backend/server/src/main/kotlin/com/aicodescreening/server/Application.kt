package com.aicodescreening.server

import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import io.ktor.server.application.Application
import io.ktor.server.application.log
import com.aicodescreening.infrastructure.database.DatabaseConnection
import com.aicodescreening.infrastructure.database.loadDatabaseConfig
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.install
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import com.aicodescreening.application.session.CreateSession
import com.aicodescreening.infrastructure.session.SecureSessionTokens
import com.aicodescreening.server.session.sessionRoutes

fun main() {
    val config = loadServerConfig()
    val databaseConfig = loadDatabaseConfig()

    DatabaseConnection(databaseConfig).use { database ->
        database.migrate()

        val createSession = CreateSession(
            repository = database.sessionRepository(),
            tokens = SecureSessionTokens()
        )

        embeddedServer(
            factory = Netty,
            host = config.host,
            port = config.port
        ) {
            module(createSession)
        }.start(wait = true)
    }
}

fun Application.module(createSession: CreateSession) {
    log.info("Настройка маршрутов приложения")

    install(ContentNegotiation) {
        json()
    }

    routing {
        get("/health") {
            call.respondText("OK")
        }

        sessionRoutes(createSession)
    }
}