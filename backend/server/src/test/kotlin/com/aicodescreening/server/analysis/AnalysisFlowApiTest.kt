package com.aicodescreening.server.analysis

import com.aicodescreening.application.analysis.AnalysisReport
import com.aicodescreening.application.analysis.AnalysisWorker
import com.aicodescreening.application.analysis.RepositoryReportBuilder
import com.aicodescreening.application.analysis.RepositoryRevision
import com.aicodescreening.application.analysis.RepositorySource
import com.aicodescreening.application.analysis.RepositoryTree
import com.aicodescreening.application.analysis.RepositoryTreeEntry
import com.aicodescreening.application.session.AuthenticateSession
import com.aicodescreening.application.session.CreateSession
import com.aicodescreening.contracts.analysis.AiConsent
import com.aicodescreening.contracts.analysis.AnalysisOptions
import com.aicodescreening.contracts.analysis.AnalysisStatus
import com.aicodescreening.contracts.analysis.AnalysisStatusResponse
import com.aicodescreening.contracts.analysis.CandidateLevel
import com.aicodescreening.contracts.analysis.CreateAnalysisRequest
import com.aicodescreening.contracts.analysis.CreateAnalysisResponse
import com.aicodescreening.contracts.analysis.RepositoryAccessMode
import com.aicodescreening.contracts.session.SessionResponse
import com.aicodescreening.infrastructure.database.DatabaseConfig
import com.aicodescreening.infrastructure.database.DatabaseConnection
import com.aicodescreening.infrastructure.session.SecureSessionTokens
import com.aicodescreening.server.module
import com.aicodescreening.server.session.configureSessionAuthentication
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.testApplication
import java.util.UUID
import kotlinx.serialization.json.Json
import org.testcontainers.postgresql.PostgreSQLContainer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AnalysisFlowApiTest {
    @Test
    fun guestCreatesAnalysisAndReceivesReport() {
        val normalizedUrl = "https://github.com/octocat/hello-world"
        val revision = RepositoryRevision("main", "a".repeat(40), "b".repeat(40))
        val htmlSha = "c".repeat(40)
        val html = "<!doctype html>\n<html>\n<body>Example</body>\n</html>".encodeToByteArray()
        val github = object : RepositorySource {
            override suspend fun resolveRevision(repositoryUrl: String): RepositoryRevision {
                assertEquals(normalizedUrl, repositoryUrl)
                return revision
            }

            override suspend fun fetchTree(repositoryUrl: String, treeSha: String): RepositoryTree {
                assertEquals(normalizedUrl, repositoryUrl)
                assertEquals(revision.treeSha, treeSha)
                return RepositoryTree(
                    listOf(RepositoryTreeEntry("index.html", "blob", "100644", htmlSha, html.size.toLong())),
                    truncated = false
                )
            }

            override suspend fun fetchBlob(repositoryUrl: String, objectSha: String): ByteArray {
                assertEquals(normalizedUrl, repositoryUrl)
                assertEquals(htmlSha, objectSha)
                return html
            }
        }

        PostgreSQLContainer("postgres:17.11-bookworm").use { postgres ->
            postgres.start()
            DatabaseConnection(DatabaseConfig(postgres.jdbcUrl, postgres.username, postgres.password)).use { database ->
                database.migrate()
                val tokens = SecureSessionTokens()
                val worker = AnalysisWorker(database.analysisJobRepository(), { _, _ -> github }, RepositoryReportBuilder(github))
                testApplication {
                    application {
                        configureSessionAuthentication(AuthenticateSession(database.activeSessionRepository(), tokens))
                        module(
                            createSession = CreateSession(database.sessionRepository(), tokens),
                            analysisRepository = database.analysisRepository()
                        )
                    }

                    val sessionResponse = client.post("/v1/sessions")
                    assertEquals(HttpStatusCode.Created, sessionResponse.status)
                    val token = Json.decodeFromString<SessionResponse>(sessionResponse.bodyAsText()).sessionToken
                    val request = CreateAnalysisRequest(
                        repositoryUrl = "https://github.com/octocat/Hello-World",
                        roleText = "Frontend Developer",
                        roleProfile = "FRONTEND",
                        level = CandidateLevel.MIDDLE,
                        accessMode = RepositoryAccessMode.PUBLIC,
                        options = AnalysisOptions(false, true, true, true, false),
                        aiConsent = AiConsent(granted = false, noticeVersion = "1")
                    )
                    val createdResponse = client.post("/v1/analyses") {
                        bearerAuth(token)
                        header("Idempotency-Key", UUID.randomUUID().toString())
                        contentType(ContentType.Application.Json)
                        setBody(Json.encodeToString(request))
                    }
                    assertEquals(HttpStatusCode.Accepted, createdResponse.status, createdResponse.bodyAsText())
                    val created = Json.decodeFromString<CreateAnalysisResponse>(createdResponse.bodyAsText())
                    assertEquals(AnalysisStatus.QUEUED, created.status)
                    assertTrue(worker.processNext())

                    val statusResponse = client.get(created.statusUrl) { bearerAuth(token) }
                    assertEquals(HttpStatusCode.OK, statusResponse.status)
                    val status = Json.decodeFromString<AnalysisStatusResponse>(statusResponse.bodyAsText())
                    assertEquals(AnalysisStatus.COMPLETED, status.status)
                    assertEquals(100, status.progressPercent)

                    val reportResponse = client.get("${created.statusUrl}/report") { bearerAuth(token) }
                    assertEquals(HttpStatusCode.OK, reportResponse.status)
                    val report = Json.decodeFromString<AnalysisReport>(reportResponse.bodyAsText())
                    assertEquals(revision.commitSha, report.commitSha)
                    assertEquals(1, report.inspectedFileCount)
                    assertEquals(listOf("HTML"), report.technologies.map { it.name })
                    assertTrue(report.questions.any { it.evidence.path == "index.html" })
                }
            }
        }
    }
}
