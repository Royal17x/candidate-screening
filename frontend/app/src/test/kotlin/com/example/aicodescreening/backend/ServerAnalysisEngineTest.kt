package com.example.aicodescreening.backend

import com.example.aicodescreening.model.AnalysisSettings
import com.example.aicodescreening.model.AnalysisStatus
import com.example.aicodescreening.model.Roles
import com.example.aicodescreening.repositoryanalysis.github.GitHubRestClient
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ServerAnalysisEngineTest {
    private val settings = AnalysisSettings(role = Roles.BACKEND)

    @Test
    fun usesSessionAndLoadsReportAndPaginatedTree() = runBlocking {
        withBackend { engine, requests ->
            val analysis = engine.analyze("example", "demo", settings) {}
            val result = checkNotNull(analysis.result)

            assertEquals(AnalysisStatus.COMPLETED, analysis.status)
            assertEquals("abc123", analysis.repository.commitSha)
            assertEquals(listOf("src", "src/Main.kt", "README.md"), result.entries.map { it.path })
            assertEquals("Пример проекта", result.readmeExcerpt)
            assertEquals(listOf("Kotlin"), result.technologies)
            assertEquals(7, result.hotspots.single().code.single().number)
            val target = checkNotNull(result.hotspots.single().targetFragment)
            assertEquals("src/State #2.kt", target.path)
            assertEquals(listOf(11, 12), target.code.map { it.number })
            assertEquals("https://github.com/example/demo/blob/abc123/src/State%20%232.kt#L11-L12",
                analysis.repository.fileUrl(target.path, target.startLine, target.endLine))
            assertEquals(result.hotspots.single().id, result.questions.single().hotspotId)
            assertFalse(result.skillsAvailable)
            assertFalse(result.isPartial)

            assertEquals(listOf("POST", "POST", "GET", "GET", "GET", "GET", "GET"), requests.map { it.method })
            assertEquals("/v1/sessions", requests.first().path)
            assertTrue(requests.subList(1, 6).all { it.authorization == "Bearer test-session" })
            assertEquals(null, requests.last().authorization)
            val submission = requests[1]
            assertEquals("/v1/analyses", submission.path)
            val idempotencyKey = checkNotNull(submission.idempotencyKey)
            assertEquals(UUID.fromString(idempotencyKey).toString(), idempotencyKey)
            val body = Json.parseToJsonElement(submission.body).jsonObject
            assertEquals("https://github.com/example/demo", body.getValue("repositoryUrl").jsonPrimitive.content)
            assertEquals("BACKEND", body.getValue("roleProfile").jsonPrimitive.content)
            assertEquals("PUBLIC", body.getValue("accessMode").jsonPrimitive.content)
            assertFalse(body.getValue("options").jsonObject.getValue("analyzeReadme").jsonPrimitive.boolean)
            assertFalse(body.getValue("aiConsent").jsonObject.getValue("granted").jsonPrimitive.boolean)
            assertEquals("limit=500&cursor=next%2Fpage%2B", requests[5].query)
            assertEquals("/example/demo/abc123/README.md", requests.last().path)
        }
    }

    @Test
    fun preservesTreeWhenServerPublishesPartialResultWithoutReport() = runBlocking {
        withBackend(BackendAnalysisState.PARTIAL) { engine, _ ->
            val analysis = engine.analyze("example", "demo", settings) {}
            val result = checkNotNull(analysis.result)

            assertTrue(result.isPartial)
            assertEquals(listOf("Пока доступно дерево."), result.warnings)
            assertEquals(listOf("src", "src/Main.kt", "README.md"), result.entries.map { it.path })
            assertEquals("Пример проекта", result.readmeExcerpt)
            assertTrue(result.questions.isEmpty())
        }
    }

    @Test
    fun sendsCancellationToServerWhenAnalysisJobIsCancelled() = runBlocking {
        withBackend(BackendAnalysisState.RUNNING) { engine, requests ->
            val analysisJob = launch {
                engine.analyze("example", "demo", settings) { cancel() }
            }
            analysisJob.join()

            assertTrue(analysisJob.isCancelled)
            assertEquals("/v1/analyses/$id/cancel", requests.last().path)
            assertEquals("POST", requests.last().method)
            assertEquals("Bearer test-session", requests.last().authorization)
        }
    }

    private suspend fun withBackend(
        state: BackendAnalysisState = BackendAnalysisState.COMPLETED,
        check: suspend (ServerAnalysisEngine, List<RecordedRequest>) -> Unit
    ) {
        val requests = CopyOnWriteArrayList<RecordedRequest>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val request = RecordedRequest(
                method = exchange.requestMethod,
                path = exchange.requestURI.path,
                query = exchange.requestURI.rawQuery,
                authorization = exchange.requestHeaders.getFirst("Authorization"),
                idempotencyKey = exchange.requestHeaders.getFirst("Idempotency-Key"),
                body = exchange.requestBody.bufferedReader(Charsets.UTF_8).use { it.readText() }
            )
            requests.add(request)
            val (status, json) = responseTo(request, state)
            val payload = json.toByteArray(Charsets.UTF_8)
            exchange.responseHeaders.set("Content-Type", "application/json")
            exchange.sendResponseHeaders(status, payload.size.toLong())
            exchange.responseBody.use { it.write(payload) }
        }
        server.start()
        try {
            val baseUrl = "http://127.0.0.1:${server.address.port}"
            val api = BackendApi(baseUrl)
            val github = GitHubRestClient(Dispatchers.IO, rawBaseUrl = baseUrl)
            check(ServerAnalysisEngine(api, github), requests)
        } finally {
            server.stop(0)
        }
    }

    private fun responseTo(request: RecordedRequest, state: BackendAnalysisState): Pair<Int, String> = when (request.path) {
        "/v1/sessions" -> 201 to """{"sessionToken":"test-session","expiresAt":"2099-12-01T10:00:00Z"}"""
        "/v1/analyses" -> 202 to """{"analysisId":"$id","createdAt":"2026-12-01T10:00:00Z"}"""
        "/v1/analyses/$id" -> 200 to when (state) {
            BackendAnalysisState.PARTIAL ->
                """{"status":"PARTIAL","stage":"STRUCTURE","progressPercent":25,"warnings":["Пока доступно дерево."]}"""
            BackendAnalysisState.RUNNING ->
                """{"status":"RUNNING","stage":"FETCHING","progressPercent":0,"warnings":[]}"""
            else ->
                """{"status":"COMPLETED","stage":"PUBLISHING","progressPercent":100,"warnings":[]}"""
        }
        "/v1/analyses/$id/cancel" -> 200 to """{"status":"CANCELLED","stage":null,"progressPercent":0,"warnings":[]}"""
        "/v1/analyses/$id/report" -> if (state == BackendAnalysisState.PARTIAL) {
            409 to """{"code":"REPORT_NOT_AVAILABLE","message":"Отчёт ещё недоступен."}"""
        } else {
            200 to """
                {
                  "commitSha":"abc123","branch":"main","rubricVersion":"1","summary":"Один файл.",
                  "fileCount":1,"inspectedFileCount":1,"technologies":[{"name":"Kotlin"}],
                  "keyPlaces":[
                    {"id":"place","title":"Связь компонентов","topic":"STRUCTURE","ruleId":"STRUCTURE-01",
                      "relevanceScore":80,"complexity":"LOW","evidence":$evidence,
                      "targetEvidence":{"path":"src/State #2.kt","fromLine":11,"toLine":12,"lines":["class State {","}"]}},
                    {"id":"ui","title":"Состояние интерфейса","topic":"STATE","ruleId":"STATE-01",
                      "relevanceScore":80,"complexity":"LOW","evidence":$evidence}
                  ],
                  "questions":[
                    {"id":"question","text":"Как связаны компоненты?","topic":"STRUCTURE","keyPlaceId":"place","evidence":$evidence},
                    {"id":"ui-question","text":"Как обновляется экран?","topic":"STATE","keyPlaceId":"ui","evidence":$evidence}
                  ],
                  "aiSignals":[],"components":{"aiEnrichment":"DISABLED"},"warnings":[]
                }
            """.trimIndent()
        }
        "/v1/analyses/$id/tree" -> 200 to if (request.query == "limit=500") {
            """{"commitSha":"abc123","entries":[{"path":"src","kind":"tree","sizeBytes":null}],"nextCursor":"next/page+","truncated":false}"""
        } else {
            """{"commitSha":"abc123","entries":[{"path":"src/Main.kt","kind":"blob","sizeBytes":24},{"path":"README.md","kind":"blob","sizeBytes":26}],"nextCursor":null,"truncated":false}"""
        }
        "/example/demo/abc123/README.md" -> 200 to "Пример проекта"
        else -> 404 to """{"code":"NOT_FOUND","message":"Маршрут не найден."}"""
    }

    private data class RecordedRequest(
        val method: String,
        val path: String,
        val query: String?,
        val authorization: String?,
        val idempotencyKey: String?,
        val body: String
    )

    private companion object {
        const val id = "17b8dd9f-6ccc-4e16-9b9f-79ade2f95526"
        const val evidence = """{"path":"src/Main.kt","fromLine":7,"toLine":7,"lines":["val state = 0"]}"""
    }
}
