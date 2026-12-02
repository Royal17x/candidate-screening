package com.aicodescreening.infrastructure.analysis

import com.aicodescreening.application.analysis.AnalysisJobRepository
import com.aicodescreening.application.analysis.ClaimedAnalysisJob
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.core.lessEq
import org.jetbrains.exposed.v1.core.vendors.ForUpdateOption
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.jetbrains.exposed.v1.jdbc.update

internal class PostgresAnalysisJobRepository(
    private val database: Database
) : AnalysisJobRepository {
    override suspend fun claimNext(): ClaimedAnalysisJob? = withContext(Dispatchers.IO) {
        transaction(db = database) {
            val now = OffsetDateTime.now(ZoneOffset.UTC)

            val job = AnalysisJobsTable.selectAll()
                .where {
                    (AnalysisJobsTable.status eq "QUEUED") and
                            (AnalysisJobsTable.nextAttemptAt lessEq now) and
                            AnalysisJobsTable.cancelRequestedAt.isNull()
                }
                .orderBy(
                    AnalysisJobsTable.nextAttemptAt to SortOrder.ASC,
                    AnalysisJobsTable.analysisId to SortOrder.ASC
                )
                .limit(1)
                .forUpdate(
                    ForUpdateOption.PostgreSQL.ForUpdate(
                        ForUpdateOption.PostgreSQL.MODE.SKIP_LOCKED
                    )
                )
                .singleOrNull() ?: return@transaction null

            val analysisId = job[AnalysisJobsTable.analysisId]
            val token = UUID.randomUUID()

            AnalysisJobsTable.update({ AnalysisJobsTable.analysisId eq analysisId }) {
                it[status] = "RUNNING"
                it[attempts] = job[AnalysisJobsTable.attempts] + 1
                it[leaseToken] = token
                it[leaseUntil] = now.plusSeconds(60)
            }

            AnalysesTable.update({ AnalysesTable.id eq analysisId }) {
                it[status] = "RUNNING"
            }

            ClaimedAnalysisJob(analysisId, token)
        }
    }
}