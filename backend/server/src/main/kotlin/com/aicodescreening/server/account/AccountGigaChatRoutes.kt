package com.aicodescreening.server.account

import com.aicodescreening.application.account.AccountException
import com.aicodescreening.application.account.AccountGigaChat
import com.aicodescreening.application.account.AccountService
import com.aicodescreening.application.account.PersonalGigaChatStatus
import com.aicodescreening.application.analysis.AiAnalysisException
import com.aicodescreening.contracts.account.GigaChatKeyRequest
import com.aicodescreening.contracts.account.PersonalGigaChatResponse
import com.aicodescreening.server.session.SESSION_AUTH
import io.ktor.http.HttpStatusCode
import io.ktor.server.auth.authenticate
import io.ktor.server.plugins.ratelimit.rateLimit
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.put

internal fun Route.accountGigaChatRoutes(accounts: AccountService, gigaChat: AccountGigaChat?) {
    authenticate(SESSION_AUTH) {
        get("/v1/account/gigachat") {
            call.accountResponse {
                val owner = accounts.profile(sessionId()).id
                respond(gigaChat?.status(owner)?.response() ?: PersonalGigaChatResponse(false))
            }
        }
        rateLimit(accountRateLimit) {
            put("/v1/account/gigachat") {
                call.accountResponse {
                    val owner = accounts.profile(sessionId()).id
                    val provider = gigaChat ?: throw AccountException("AI_NOT_CONFIGURED", "Сервер пока не принимает личные ключи.")
                    val request = body<GigaChatKeyRequest>()
                    val connection = try {
                        provider.connect(owner, request.key, request.scope)
                    } catch (problem: AiAnalysisException) {
                        val detail = when (problem.code) {
                            "AI_AUTH_FAILED" -> "GigaChat отклонил ключ или тип доступа."
                            "AI_MODEL_UNAVAILABLE" -> "Модель GigaChat недоступна с этим ключом."
                            else -> "Не удалось проверить подключение к GigaChat. Попробуйте позже."
                        }
                        throw AccountException(problem.code, detail)
                    }
                    respond(connection.response())
                }
            }
        }
        delete("/v1/account/gigachat") {
            call.accountResponse {
                val owner = accounts.profile(sessionId()).id
                gigaChat?.disconnect(owner)
                respond(HttpStatusCode.NoContent)
            }
        }
    }
}

private fun PersonalGigaChatStatus.response() = PersonalGigaChatResponse(true, scope, usedTokens)
