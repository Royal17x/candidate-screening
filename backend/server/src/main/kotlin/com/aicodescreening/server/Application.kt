package com.aicodescreening.server

import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import io.ktor.server.application.Application
import io.ktor.server.application.log

fun main() {
    embeddedServer(
        factory = Netty,
        host = "127.0.0.1",
        port = 8080
    ) {
        module()
    }.start(wait = true)
}

fun Application.module() {
    log.info("Настройка маршрутов приложения")
    routing {
        get("/health" ) {
            call.respondText("OK")
        }
    }
}