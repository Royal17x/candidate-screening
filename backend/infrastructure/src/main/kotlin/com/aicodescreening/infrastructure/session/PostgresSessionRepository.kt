package com.aicodescreening.infrastructure.session

import com.aicodescreening.application.session.SessionRepository
import com.aicodescreening.domain.session.Session
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.transactions.transaction

internal class PostgresSessionRepository(
    private val database: Database
) : SessionRepository {
    override suspend fun create(session: Session) {
        withContext(Dispatchers.IO) {
            transaction(db = database) {
                SessionsTable.insert {
                    it[SessionsTable.id] = session.id
                    it[SessionsTable.tokenHash] = session.tokenHash
                    it[SessionsTable.createdAt] =
                        session.createdAt.atOffset(ZoneOffset.UTC)
                    it[SessionsTable.lastActivityAt] =
                        session.lastActivityAt.atOffset(ZoneOffset.UTC)
                    it[SessionsTable.expiresAt] =
                        session.expiresAt.atOffset(ZoneOffset.UTC)
                }
            }
        }
    }
}