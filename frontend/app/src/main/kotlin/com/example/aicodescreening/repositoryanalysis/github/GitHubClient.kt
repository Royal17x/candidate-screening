package com.example.aicodescreening.repositoryanalysis.github

import com.example.aicodescreening.model.Entry
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import java.util.zip.ZipInputStream
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Причина, по которой GitHub не отдал данные. */
enum class GitHubFailure {
    /** Репозиторий не найден или приватный. */
    NOT_ACCESSIBLE,

    /** Исчерпан лимит запросов GitHub API (60 в час без токена). */
    RATE_LIMITED,

    /** В репозитории нет ни одного коммита. */
    EMPTY,

    /** Данные репозитория превышают допустимый размер загрузки. */
    TOO_LARGE,

    /** Нет сети или GitHub не ответил. */
    UNAVAILABLE
}

class GitHubException(val failure: GitHubFailure, message: String, cause: Throwable? = null) :
    IOException(message, cause)

data class RepositoryInfo(
    val owner: String,
    val name: String,
    val defaultBranch: String,
    val isPrivate: Boolean,
    val sizeKb: Long,
    val pushedAt: Instant?
)

/** Снимок репозитория на конкретном коммите: дерево файлов и тексты нужных для анализа файлов. */
data class RepositorySnapshot(
    val entries: List<Entry>,
    /** Путь → текст: исходники, манифесты проекта и корневой README. */
    val texts: Map<String, String>,
    /** true, если получена только часть дерева или нужных для анализа файлов. */
    val truncated: Boolean
)

/** Ограничения снимка для анализа на устройстве. */
data class SnapshotLimits(
    val maxTextBytes: Long = 20L * 1024 * 1024,
    val maxDownloadBytes: Long = 60L * 1024 * 1024,
    val maxFileBytes: Int = 1024 * 1024
)

/** Доступ к публичным репозиториям GitHub. Реализация подменяется в тестах. */
interface GitHubSource {
    suspend fun repository(owner: String, name: String): RepositoryInfo

    /** SHA последнего коммита ветки — фиксирует снимок, на котором построен отчёт. */
    suspend fun latestCommit(owner: String, name: String, branch: String): String

    /**
     * Размер репозитория помогает заранее открыть запрос архива. Состав снимка проверяется по дереву коммита.
     * onProgress вызывается последовательно, до возврата снимка.
     */
    suspend fun snapshot(
        owner: String,
        name: String,
        sha: String,
        limits: SnapshotLimits,
        repositorySizeKb: Long? = null,
        onProgress: (downloadedBytes: Long) -> Unit
    ): RepositorySnapshot
}

/**
 * Клиент GitHub REST API (https://docs.github.com/en/rest).
 * Для небольших проектов читает ZIP. Для больших запрашивает дерево и исходники выбранного коммита.
 */
class GitHubRestClient(
    private val io: CoroutineDispatcher,
    private val token: String? = null,
    private val baseUrl: String = "https://api.github.com",
    private val rawBaseUrl: String = "https://raw.githubusercontent.com",
    private val archiveBaseUrl: String = "https://codeload.github.com"
) : GitHubSource {

    override suspend fun repository(owner: String, name: String): RepositoryInfo {
        val json = requestJson("/repos/$owner/$name")
        return RepositoryInfo(
            owner = owner,
            name = json.optString("name", name),
            defaultBranch = json.optString("default_branch", "main"),
            isPrivate = json.optBoolean("private"),
            sizeKb = json.optLong("size"),
            pushedAt = json.optString("pushed_at").takeIf { it.isNotBlank() && it != "null" }
                ?.let { runCatching { Instant.parse(it) }.getOrNull() }
        )
    }

    override suspend fun latestCommit(owner: String, name: String, branch: String): String {
        val branchPath = branch.split('/').joinToString("/") { encode(it) }
        val ref = try {
            requestJson("/repos/$owner/$name/git/ref/heads/$branchPath")
        } catch (e: GitHubException) {
            // Для репозитория без коммитов GitHub отвечает 404/409.
            if (e.failure == GitHubFailure.NOT_ACCESSIBLE) {
                throw GitHubException(GitHubFailure.EMPTY, "Репозиторий пуст", e)
            }
            throw e
        }
        return ref.getJSONObject("object").getString("sha")
    }

    internal suspend fun readRepositoryReadme(owner: String, name: String, sha: String, path: String): String? {
        return try {
            request(
                "/${encode(owner)}/${encode(name)}/${encode(sha)}/${encode(path)}",
                host = rawBaseUrl,
                apiRequest = false,
                timeoutMillis = 5_000
            ) { stream ->
                val reader = stream.bufferedReader(Charsets.UTF_8)
                val characters = CharArray(README_EXCERPT_LENGTH + 1)
                var count = 0
                while (count < characters.size) {
                    currentCoroutineContext().ensureActive()
                    val read = reader.read(characters, count, characters.size - count)
                    if (read < 0) break
                    count += read
                }
                readmeExcerpt(String(characters, 0, count))
            }
        } catch (_: GitHubException) {
            // Сбой загрузки описания не мешает открыть готовый отчёт.
            null
        }
    }

    override suspend fun snapshot(
        owner: String,
        name: String,
        sha: String,
        limits: SnapshotLimits,
        repositorySizeKb: Long?,
        onProgress: (Long) -> Unit
    ): RepositorySnapshot = coroutineScope {
        val repositoryPath = "/repos/$owner/$name"
        val archivePath = "/${encode(owner)}/${encode(name)}/zip/${encode(sha)}"
        val archiveAllowed = CompletableDeferred<Boolean>()
        // Начинаем запрос заранее, но читаем архив только после проверки дерева того же SHA.
        val pendingArchive = if (repositorySizeKb != null && repositorySizeKb in 1..ARCHIVE_PREFETCH_MAX_KIB) {
            async { downloadArchive(archivePath, limits, onProgress, archiveAllowed) }
        } else {
            null
        }
        val body = request("$repositoryPath/git/trees/$sha?recursive=1") { stream ->
            stream.readAtMost(16 * 1024 * 1024)?.toString(Charsets.UTF_8)
                ?: throw GitHubException(GitHubFailure.TOO_LARGE, "Дерево репозитория превышает предел для анализа.")
        }
        val tree = RepositoryTree.parse(body)
        val archiveFits = tree.fitsArchiveBudget(limits.maxDownloadBytes)
        archiveAllowed.complete(archiveFits)
        if (archiveFits) {
            val archive = if (pendingArchive == null) {
                downloadArchive(archivePath, limits, onProgress)
            } else {
                pendingArchive.await()
            }
            if (archive != null) tree.completeSnapshotFrom(archive)?.let { return@coroutineScope it }
        } else {
            pendingArchive?.cancel()
        }
        tree.read(limits, onProgress) { path, size ->
            val encodedPath = path.split('/').joinToString("/") { encode(it) }
            try {
                request(
                    "/${encode(owner)}/${encode(name)}/${encode(sha)}/$encodedPath",
                    host = rawBaseUrl,
                    apiRequest = false
                ) { stream ->
                    // Дерево фиксирует точный размер Git-объекта. Не считываем большие ответы для LFS-файлов.
                    stream.readAtMost(size)?.takeIf { it.size == size }
                }
            } catch (error: GitHubException) {
                if (error.failure != GitHubFailure.NOT_ACCESSIBLE) throw error
                null
            }
        }
    }

    private suspend fun downloadArchive(
        path: String,
        limits: SnapshotLimits,
        onProgress: (Long) -> Unit,
        archiveAllowed: Deferred<Boolean>? = null
    ): RepositorySnapshot? = try {
        request(path, host = archiveBaseUrl, apiRequest = false) { stream ->
            if (archiveAllowed?.await() == false) return@request null
            val monitoredStream = CountingStream(BufferedInputStream(stream, 64 * 1024), limits.maxDownloadBytes, onProgress)
            ZipInputStream(monitoredStream).use { archive -> RepositoryArchive.read(archive, limits) }
        }
    } catch (error: GitHubException) {
        when (error.failure) {
            GitHubFailure.TOO_LARGE, GitHubFailure.NOT_ACCESSIBLE,
            GitHubFailure.UNAVAILABLE, GitHubFailure.RATE_LIMITED -> null
            else -> throw error
        }
    }

    private suspend fun requestJson(path: String): JSONObject {
        val text = request(path) { input -> input.readBytes().toString(Charsets.UTF_8) }
        return JSONObject(text)
    }

    private suspend fun <T> request(
        path: String,
        host: String = baseUrl,
        apiRequest: Boolean = true,
        timeoutMillis: Int? = null,
        read: suspend (InputStream) -> T
    ): T = withContext(io) {
        val connection = try {
            (URL(host + path).openConnection() as HttpURLConnection).apply {
                connectTimeout = timeoutMillis ?: 15_000
                readTimeout = timeoutMillis ?: 30_000
                instanceFollowRedirects = apiRequest
                if (apiRequest) {
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                    if (!token.isNullOrBlank()) setRequestProperty("Authorization", "Bearer $token")
                }
            }
        } catch (e: IOException) {
            throw GitHubException(GitHubFailure.UNAVAILABLE, "Нет подключения к GitHub", e)
        }
        try {
            val status = connection.responseCode
            if (status == 200) return@withContext connection.inputStream.use { read(it) }
            val remaining = connection.getHeaderField("x-ratelimit-remaining")
            throw when {
                status == 429 || (status == 403 && remaining == "0") ->
                    GitHubException(GitHubFailure.RATE_LIMITED, "Превышен лимит запросов GitHub")
                (!apiRequest && status in 300..399) || status == 403 || status == 404 || status == 409 || status == 451 ->
                    GitHubException(GitHubFailure.NOT_ACCESSIBLE, "Репозиторий недоступен")
                else -> GitHubException(GitHubFailure.UNAVAILABLE, "GitHub ответил $status")
            }
        } catch (e: GitHubException) {
            throw e
        } catch (e: IOException) {
            throw GitHubException(GitHubFailure.UNAVAILABLE, "Нет подключения к GitHub", e)
        } finally {
            connection.disconnect()
        }
    }

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    private companion object {
        const val ARCHIVE_PREFETCH_MAX_KIB = 128L * 1024
    }

    private suspend fun InputStream.readAtMost(limit: Int): ByteArray? {
        val result = ByteArrayOutputStream()
        val chunk = ByteArray(16 * 1024)
        while (true) {
            currentCoroutineContext().ensureActive()
            val remaining = limit - result.size()
            val size = read(chunk, 0, minOf(chunk.size, remaining + 1))
            if (size < 0) return result.toByteArray()
            if (size > remaining) return null
            result.write(chunk, 0, size)
        }
    }

    /** Считает скачанные байты и прерывает загрузку слишком большого архива. */
    private class CountingStream(
        input: InputStream,
        private val maxBytes: Long,
        private val onProgress: (Long) -> Unit
    ) : FilterInputStream(input) {
        private var total = 0L
        private var reported = 0L

        override fun read(): Int {
            val value = super.read()
            if (value >= 0) count(1)
            return value
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val read = super.read(b, off, len)
            if (read > 0) count(read.toLong())
            return read
        }

        private fun count(bytes: Long) {
            total += bytes
            if (total > maxBytes) {
                throw GitHubException(GitHubFailure.TOO_LARGE, "Архив больше ${maxBytes / 1024 / 1024} МБ")
            }
            if (total - reported >= 256 * 1024) {
                reported = total
                onProgress(total)
            }
        }
    }
}
