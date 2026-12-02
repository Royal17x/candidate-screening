package com.aicodescreening.server
import com.aicodescreening.application.analysis.AnalysisRepository
import com.aicodescreening.server.analysis.analysisRoutes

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
import com.aicodescreening.application.session.AuthenticateSession
import com.aicodescreening.contracts.error.ApiError
import com.aicodescreening.infrastructure.session.SecureSessionTokens
import com.aicodescreening.server.session.configureSessionAuthentication
import io.ktor.http.HttpStatusCode
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.response.respond
import java.util.UUID

fun main() {
    val config = loadServerConfig()
    val databaseConfig = loadDatabaseConfig()

    DatabaseConnection(databaseConfig).use { database ->
        database.migrate()

        val authenticateSession = AuthenticateSession(
            database.activeSessionRepository(),
            SecureSessionTokens()
        )

        embeddedServer(
            factory = Netty,
            host = config.host,
            port = config.port
        ) {
            configureSessionAuthentication(authenticateSession)
            module(analysisRepository = database.analysisRepository())
        }.start(wait = true)
    }
}

fun Application.module(analysisRepository: AnalysisRepository? = null) {
    log.info("Настройка маршрутов приложения")
    install(StatusPages) {
        status(HttpStatusCode.Unauthorized) { call, status ->
            call.respond(
                status,
                ApiError(
                    code = "INVALID_SESSION",
                    message = "Сессия недействительна или истекла.",
                    retryable = false,
                    requestId = UUID.randomUUID().toString(),
                    fieldErrors = emptyList()
                )
            )
        }
    }
    install(ContentNegotiation) {
        json()
    }
    routing {
        get("/health" ) {
            call.respondText("OK")
        }
        if (analysisRepository != null) {
            analysisRoutes(analysisRepository)
        }
    }
}
