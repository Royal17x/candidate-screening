package com.example.aicodescreening.repositoryanalysis.github

import com.sun.net.httpserver.HttpServer
import java.io.ByteArrayOutputStream
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubRestClientTest {
    @Test
    fun smallZipIncludesPythonAndWebSourceAndTheirManifests() = runBlocking {
        withGitHub { client, requests ->
            val snapshot = client.snapshot("owner", "repo", "abc123", SnapshotLimits()) {}

            assertEquals(
                mapOf("src/Main.kt" to kotlinSource, "src/app.py" to pythonSource, "web/package.json" to webManifest),
                snapshot.texts
            )
            assertFalse(snapshot.truncated)
            assertEquals(listOf("/repos/owner/repo/zipball/abc123"), requests.map { it.url })
        }
    }

    @Test
    fun usesPinnedSourceFilesInsteadOfDownloadingLargeAssets() = runBlocking {
        withGitHub { client, requests ->
            val snapshot = client.snapshot("owner", "repo", "abc123", SnapshotLimits(), preferFileDownload = true) {}

            assertEquals(mapOf("src/Main #.kt" to kotlinSource), snapshot.texts)
            assertEquals(90_000_000L, snapshot.entries.single { it.path == "assets/video.mp4" }.size)
            assertFalse(snapshot.truncated)
            assertEquals(
                listOf(
                    Request("/repos/owner/repo/git/trees/abc123?recursive=1", "Bearer test-token"),
                    Request("/owner/repo/abc123/src/Main%20%23.kt", null)
                ),
                requests
            )
        }
    }

    @Test
    fun switchesToFileDownloadWhenZipExceedsBudget() = runBlocking {
        withGitHub { client, requests ->
            val limits = SnapshotLimits(maxDownloadBytes = 20)
            val snapshot = client.snapshot("owner", "repo", "abc123", limits) {}

            assertEquals(mapOf("src/Main #.kt" to kotlinSource), snapshot.texts)
            assertEquals(
                listOf(
                    "/repos/owner/repo/zipball/abc123",
                    "/repos/owner/repo/git/trees/abc123?recursive=1",
                    "/owner/repo/abc123/src/Main%20%23.kt"
                ),
                requests.map { it.url }
            )
        }
    }

    @Test
    fun marksSnapshotPartialWhenSourceExceedsTextBudget() = runBlocking {
        withGitHub { client, requests ->
            val limits = SnapshotLimits(maxTextBytes = 5)
            val snapshot = client.snapshot("owner", "repo", "abc123", limits, preferFileDownload = true) {}

            assertTrue(snapshot.truncated)
            assertTrue(snapshot.texts.isEmpty())
            assertEquals(listOf("/repos/owner/repo/git/trees/abc123?recursive=1"), requests.map { it.url })
        }
    }

    private suspend fun withGitHub(check: suspend (GitHubRestClient, List<Request>) -> Unit) {
        val requests = CopyOnWriteArrayList<Request>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            requests += Request(exchange.requestURI.toString(), exchange.requestHeaders.getFirst("Authorization"))
            val body = when (exchange.requestURI.path) {
                "/repos/owner/repo/zipball/abc123" -> sampleZip()
                "/repos/owner/repo/git/trees/abc123" -> """
                    {"truncated":false,"tree":[
                      {"path":"src","type":"tree","mode":"040000"},
                      {"path":"src/Main #.kt","type":"blob","mode":"100644","size":${kotlinSource.length}},
                      {"path":"src/Link.kt","type":"blob","mode":"120000","size":10},
                      {"path":"assets/video.mp4","type":"blob","mode":"100644","size":90000000}
                    ]}
                """.trimIndent().toByteArray()
                "/owner/repo/abc123/src/Main #.kt" -> kotlinSource.toByteArray()
                else -> null
            }
            if (body == null) {
                exchange.sendResponseHeaders(404, -1)
                exchange.close()
            } else {
                exchange.sendResponseHeaders(200, body.size.toLong())
                exchange.responseBody.use { it.write(body) }
            }
        }
        server.start()
        try {
            val url = "http://127.0.0.1:${server.address.port}"
            check(GitHubRestClient(Dispatchers.IO, "test-token", baseUrl = url, rawBaseUrl = url), requests)
        } finally {
            server.stop(0)
        }
    }

    private fun sampleZip(): ByteArray {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { zip ->
            val files = mapOf(
                "src/Main.kt" to kotlinSource,
                "src/app.py" to pythonSource,
                "web/package.json" to webManifest,
                "web/node_modules/dependency/index.js" to "export const version = 1"
            )
            for ((path, text) in files) {
                zip.putNextEntry(ZipEntry("owner-repo-abc123/$path"))
                zip.write(text.toByteArray())
                zip.closeEntry()
            }
        }
        return bytes.toByteArray()
    }

    private data class Request(val url: String, val authorization: String?)

    private val kotlinSource = "fun main() = Unit"
    private val pythonSource = "print('hello')"
    private val webManifest = """{"dependencies":{"react":"19.0.0"}}"""
}
