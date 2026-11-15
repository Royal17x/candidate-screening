package com.aicodescreening.application.session

import com.aicodescreening.domain.session.Session
import java.time.Clock
import java.time.Duration
import java.util.UUID

class CreateSession(
    private val repository: SessionRepository,
    private val tokens: SessionTokens,
    private val clock: Clock = Clock.systemUTC(),
    private val newId: () -> UUID = { UUID.randomUUID() }
) {
    private val lifetime = Duration.ofDays(30)

    suspend fun execute(): CreatedSession {
        val token = tokens.generate()
        val now = clock.instant()

        val session = Session(
            id = newId(),
            tokenHash = tokens.hash(token),
            createdAt = now,
            lastActivityAt = now,
            expiresAt = now.plus(lifetime)
        )

        repository.create(session)

        return CreatedSession(
            sessionId = session.id,
            token = token,
            expiresAt = session.expiresAt
        )
    }
}