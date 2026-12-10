package com.aicodescreening.application.account

import com.aicodescreening.application.analysis.GigaChatGateway
import java.util.UUID

data class PersonalGigaChatStatus(val scope: String? = null, val usedTokens: Long = 0)

interface AccountGigaChat {
    suspend fun status(accountId: UUID): PersonalGigaChatStatus
    suspend fun connect(accountId: UUID, key: String, scope: String): PersonalGigaChatStatus
    suspend fun disconnect(accountId: UUID)
    suspend fun gatewayForSession(sessionId: UUID): GigaChatGateway?
}
