package com.example.aicodescreening.repositoryanalysis.github

import com.sun.net.httpserver.HttpServer
import java.io.ByteArrayOutputStream
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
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
        val tree = """
            {"tree":[
              {"path":"src/Main.kt","type":"blob","mode":"100644","size":${kotlinSource.length}},
              {"path":"src/app.py","type":"blob","mode":"100644","size":${pythonSource.length}},
              {"path":"web/package.json","type":"blob","mode":"100644","size":${webManifest.length}}
            ]}
        """.trimIndent()
        withGitHub(tree) { client, requests ->
            val snapshot = client.snapshot("owner", "repo", "abc123", SnapshotLimits()) {}

            assertEquals(
                mapOf("src/Main.kt" to kotlinSource, "src/app.py" to pythonSource, "web/package.json" to webManifest),
                snapshot.texts
            )
            assertFalse(snapshot.truncated)
            assertEquals(listOf(Request(treeUrl, "Bearer test-token"), Request(zipUrl, null)), requests)
        }
    }

    @Test
    fun usesPinnedSourceFilesInsteadOfDownloadingLargeAssets() = runBlocking {
        withGitHub { client, requests ->
            val snapshot = client.snapshot("owner", "repo", "abc123", SnapshotLimits()) {}

            assertEquals(mapOf("src/Main #.kt" to kotlinSource), snapshot.texts)
            assertEquals(90_000_000L, snapshot.entries.single { it.path == "assets/video.mp4" }.size)
            assertFalse(snapshot.truncated)
            assertEquals(
                listOf(
                    Request(treeUrl, "Bearer test-token"),
                    Request("/owner/repo/abc123/src/Main%20%23.kt", null)
                ),
                requests
            )
        }
    }

    @Test
    fun switchesToFileDownloadWhenZipExceedsBudget() = runBlocking {
        withGitHub(sampleTree(assetBytes = 0)) { client, requests ->
            val limits = SnapshotLimits(maxDownloadBytes = 20)
            val snapshot = client.snapshot("owner", "repo", "abc123", limits) {}

            assertEquals(mapOf("src/Main #.kt" to kotlinSource), snapshot.texts)
            assertEquals(
                listOf(
                    treeUrl,
                    zipUrl,
                    "/owner/repo/abc123/src/Main%20%23.kt"
                ),
                requests.map { it.url }
            )
        }
    }

    @Test
    fun usesTreeWhenZipOmitsAnAnalyzableFile() = runBlocking {
        withGitHub(sampleTree(assetBytes = 0)) { client, requests ->
            val snapshot = client.snapshot("owner", "repo", "abc123", SnapshotLimits()) {}

            assertEquals(mapOf("src/Main #.kt" to kotlinSource), snapshot.texts)
            assertFalse(snapshot.truncated)
            assertEquals(listOf(treeUrl, zipUrl, "/owner/repo/abc123/src/Main%20%23.kt"), requests.map { it.url })
        }
    }

    @Test
    fun marksSnapshotPartialWhenSourceExceedsTextBudget() = runBlocking {
        withGitHub { client, requests ->
            val limits = SnapshotLimits(maxTextBytes = 5)
            val snapshot = client.snapshot("owner", "repo", "abc123", limits) {}

            assertTrue(snapshot.truncated)
            assertTrue(snapshot.texts.isEmpty())
            assertEquals(listOf(treeUrl), requests.map { it.url })
        }
    }

    @Test
    fun bothSnapshotMethodsReadAll904KotlinFilesAndSupportingManifests() = runBlocking {
        val sources = (1..903).associate { "src/Source$it.kt" to kotlinSource }.toMutableMap()
        val generatedPath = "src/Generated.kt"
        sources[generatedPath] = "// Generated Kotlin code\n".repeat(26_000)
        val manifests = (1..110).associate { "project$it/package.json" to webManifest }
        val files = sources + manifests
        val treeBody = files.entries.joinToString(prefix = """{"tree":[""", postfix = "]}") { (path, text) ->
            """{"path":"$path","type":"blob","mode":"100644","size":${text.length}}"""
        }

        val fromArchive = ZipInputStream(zipWith(files).inputStream()).use { archive ->
            RepositoryArchive.read(archive, SnapshotLimits())
        }
        val fromTree = RepositoryTree.parse(treeBody).read(SnapshotLimits(), {}) { path, _ ->
            files.getValue(path).toByteArray()
        }

        assertTrue(sources.getValue(generatedPath).length > 200_000)
        for (snapshot in listOf(fromArchive, fromTree)) {
            assertEquals(904, snapshot.texts.keys.count { it.endsWith(".kt") })
            assertEquals(files, snapshot.texts)
            assertFalse(snapshot.truncated)
        }
    }

    private suspend fun withGitHub(
        tree: String = sampleTree(assetBytes = 90_000_000),
        check: suspend (GitHubRestClient, List<Request>) -> Unit
    ) {
        val requests = CopyOnWriteArrayList<Request>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            requests += Request(exchange.requestURI.toString(), exchange.requestHeaders.getFirst("Authorization"))
            val body = when (exchange.requestURI.path) {
                zipUrl -> sampleZip()
                treeUrl.substringBefore('?') -> tree.toByteArray()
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
            check(GitHubRestClient(Dispatchers.IO, "test-token", baseUrl = url, rawBaseUrl = url, archiveBaseUrl = url), requests)
        } finally {
            server.stop(0)
        }
    }

    private fun sampleTree(assetBytes: Long): String = """
        {"tree":[
          {"path":"src","type":"tree","mode":"040000"},
          {"path":"src/Main #.kt","type":"blob","mode":"100644","size":${kotlinSource.length}},
          {"path":"src/Link.kt","type":"blob","mode":"120000","size":1},
          {"path":"assets/video.mp4","type":"blob","mode":"100644","size":$assetBytes}
        ]}
    """.trimIndent()

    private fun sampleZip(): ByteArray = zipWith(
        mapOf(
            "src/Main.kt" to kotlinSource,
            "src/app.py" to pythonSource,
            "web/package.json" to webManifest,
            "web/node_modules/dependency/index.js" to "export const version = 1"
        )
    )

    private fun zipWith(files: Map<String, String>): ByteArray {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { zip ->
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
    private val treeUrl = "/repos/owner/repo/git/trees/abc123?recursive=1"
    private val zipUrl = "/owner/repo/zip/abc123"
}
