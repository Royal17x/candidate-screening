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
import com.aicodescreening.contracts.error.ApiError
import io.ktor.http.HttpStatusCode
import io.ktor.server.plugins.ratelimit.RateLimit
import io.ktor.server.plugins.ratelimit.RateLimitName
import io.ktor.server.plugins.ratelimit.rateLimit
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.response.respond
import java.util.UUID
import kotlin.time.Duration.Companion.hours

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
            module(createSession, config.sessionRequestsPerHour)
        }.start(wait = true)
    }
}

fun Application.module(
    createSession: CreateSession,
    sessionRequestsPerHour: Int = DEFAULT_SESSION_REQUESTS_PER_HOUR
) {
    log.info("Настройка маршрутов приложения")

    install(ContentNegotiation) {
        json()
    }

    val sessionLimit = RateLimitName("session-creation")

    install(RateLimit) {
        register(sessionLimit) {
            rateLimiter(limit = sessionRequestsPerHour, refillPeriod = 1.hours)
            requestKey { call -> call.request.local.remoteAddress }
        }
    }

    install(StatusPages) {
        status(HttpStatusCode.TooManyRequests) { call, status ->
            call.respond(
                status,
                ApiError(
                    code = "RATE_LIMIT_EXCEEDED",
                    message = "Слишком много запросов. Попробуйте позже.",
                    retryable = true,
                    requestId = UUID.randomUUID().toString(),
                    fieldErrors = emptyList()
                )
            )
        }
    }

    routing {
        get("/health") {
            call.respondText("OK")
        }

        rateLimit(sessionLimit) {
            sessionRoutes(createSession)
        }
    }
}