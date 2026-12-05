package com.aicodescreening.infrastructure.analysis

import com.aicodescreening.application.analysis.CreateAnalysisResult
import com.aicodescreening.application.analysis.NewAnalysis
import com.aicodescreening.application.analysis.RepositoryRevision
import com.aicodescreening.application.analysis.RepositoryTree
import com.aicodescreening.application.analysis.RepositoryTreeEntry
import com.aicodescreening.domain.session.Session
import com.aicodescreening.infrastructure.database.DatabaseConfig
import com.aicodescreening.infrastructure.database.DatabaseConnection
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import org.testcontainers.postgresql.PostgreSQLContainer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.time.Duration.Companion.seconds

class PostgresAnalysisJobRepositoryTest {
    @Test
    fun onlyOneWorkerCanClaimTheSameJob() = runTest(timeout = 120.seconds) {
        PostgreSQLContainer("postgres:17.11-bookworm").use { postgres ->
            postgres.start()

            val config = DatabaseConfig(
                jdbcUrl = postgres.jdbcUrl,
                user = postgres.username,
                password = postgres.password
            )

            DatabaseConnection(config).use { database ->
                database.migrate()

                val now = Instant.now()
                val ownerId = UUID.randomUUID()

                database.sessionRepository().create(
                    Session(
                        id = ownerId,
                        tokenHash = "a".repeat(64),
                        createdAt = now,
                        lastActivityAt = now,
                        expiresAt = now.plusSeconds(3600)
                    )
                )

                val analyses = database.analysisRepository()
                val created = assertIs<CreateAnalysisResult.Accepted>(
                    analyses.create(
                        NewAnalysis(
                            ownerSessionId = ownerId,
                            idempotencyKey = UUID.randomUUID(),
                            repositoryUrl = "https://github.com/octocat/Hello-World",
                            accessMode = "PUBLIC",
                            settingsJson = "{}"
                        )
                    )
                )

                val jobs = database.analysisJobRepository()
                val start = CompletableDeferred<Unit>()
                val workers = List(2) {
                    async {
                        start.await()
                        jobs.claimNext()
                    }
                }

                start.complete(Unit)
                val claimed = workers.awaitAll().filterNotNull()

                assertEquals(1, claimed.size)
                assertEquals(created.analysis.id, claimed.single().analysisId)
                assertEquals(
                    "RUNNING",
                    analyses.findByOwnerAndId(ownerId, created.analysis.id)?.status
                )
                val winner = claimed.single()
                val stale = winner.copy(leaseToken = UUID.randomUUID())
                assertEquals(false, jobs.fail(stale, "TEST_FAILURE"))
                assertEquals(true, jobs.renew(winner))

                val revision = RepositoryRevision("main", "a".repeat(40), "b".repeat(40))
                val entry = RepositoryTreeEntry("README.md", "blob", "100644", "c".repeat(40), 12)
                assertEquals(true, jobs.saveRevision(winner, revision))
                assertEquals(true, jobs.publishTree(winner, RepositoryTree(listOf(entry), false)))

                val first = assertNotNull(analyses.findTree(ownerId, created.analysis.id, null, 1))
                val second = assertNotNull(analyses.findTree(ownerId, created.analysis.id, null, 1))
                assertEquals(revision.commitSha, first.commitSha)
                assertNotNull(first.entries.single().fileId)
                assertEquals(first.entries.single().fileId, second.entries.single().fileId)
            }
        }
    }
}
