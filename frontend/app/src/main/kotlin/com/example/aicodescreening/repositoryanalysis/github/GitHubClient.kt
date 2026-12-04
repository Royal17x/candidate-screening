package com.example.aicodescreening.repositoryanalysis.github

import com.example.aicodescreening.model.Entry
import java.io.ByteArrayOutputStream
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import java.util.zip.ZipInputStream
import kotlinx.coroutines.CoroutineDispatcher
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

    /** Архив репозитория больше допустимого размера. */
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
    /** Путь → текст: Kotlin-исходники, скрипты сборки (*.kts), каталог версий (*.toml), README. */
    val texts: Map<String, String>,
    /** true, если из-за лимитов часть Kotlin-файлов не прочитана. */
    val truncated: Boolean
)

/** Ограничения снимка (NFR: проект до 500 Kotlin-файлов и 20 МБ исходников). */
data class SnapshotLimits(
    val maxKotlinFiles: Int = 500,
    val maxTextBytes: Long = 20L * 1024 * 1024,
    val maxDownloadBytes: Long = 60L * 1024 * 1024,
    val maxFileBytes: Int = 200_000
)

/** Доступ к публичным репозиториям GitHub. Реализация подменяется в тестах. */
interface GitHubSource {
    suspend fun repository(owner: String, name: String): RepositoryInfo

    /** SHA последнего коммита ветки — фиксирует снимок, на котором построен отчёт. */
    suspend fun latestCommit(owner: String, name: String, branch: String): String

    suspend fun snapshot(
        owner: String,
        name: String,
        sha: String,
        limits: SnapshotLimits,
        onProgress: (downloadedBytes: Long) -> Unit
    ): RepositorySnapshot
}

/**
 * Клиент GitHub REST API (https://docs.github.com/en/rest).
 * Код скачивается одним архивом на конкретном коммите
 * (https://docs.github.com/en/rest/repos/contents#download-a-repository-archive-zip),
 * поэтому анализ тратит 3 запроса из 60 доступных в час без токена
 * (https://docs.github.com/en/rest/using-the-rest-api/rate-limits-for-the-rest-api).
 * Архив читается в памяти: файлы не сохраняются на диск, код кандидата не запускается.
 */
class GitHubRestClient(
    private val io: CoroutineDispatcher,
    private val token: String? = null,
    private val baseUrl: String = "https://api.github.com"
) : GitHubSource {

    override suspend fun repository(owner: String, name: String): RepositoryInfo {
        val json = JSONObject(request("/repos/$owner/$name") { it.readBytes().toString(Charsets.UTF_8) })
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
        val text = try {
            request("/repos/$owner/$name/commits/${encode(branch)}") { it.readBytes().toString(Charsets.UTF_8) }
        } catch (e: GitHubException) {
            // Для репозитория без коммитов GitHub отвечает 404/409.
            if (e.failure == GitHubFailure.NOT_ACCESSIBLE) {
                throw GitHubException(GitHubFailure.EMPTY, "Репозиторий пуст", e)
            }
            throw e
        }
        return JSONObject(text).getString("sha")
    }

    override suspend fun snapshot(
        owner: String,
        name: String,
        sha: String,
        limits: SnapshotLimits,
        onProgress: (Long) -> Unit
    ): RepositorySnapshot = request("/repos/$owner/$name/zipball/$sha", readTimeoutMs = 120_000) { stream ->
        ZipInputStream(CountingStream(stream, limits.maxDownloadBytes, onProgress)).use { readZip(it, limits) }
    }

    private suspend fun readZip(zip: ZipInputStream, limits: SnapshotLimits): RepositorySnapshot {
        val entries = ArrayList<Entry>()
        val texts = LinkedHashMap<String, String>()
        var kotlinFiles = 0
        var textBytes = 0L
        var truncated = false
        while (true) {
            currentCoroutineContext().ensureActive()
            val item = zip.nextEntry ?: break
            // GitHub кладёт всё в корневую папку «owner-repo-sha/»; её отбрасываем.
            val path = item.name.substringAfter('/', "").trimEnd('/')
            if (path.isEmpty() || path.split('/').any { it == ".." }) continue
            if (item.isDirectory) {
                entries += Entry(path, isDirectory = true, size = 0)
                continue
            }
            val kind = fileKind(path)
            val isKotlin = kind == FileKind.KOTLIN
            val bytes = when {
                kind == FileKind.SKIP -> null
                isKotlin && kotlinFiles >= limits.maxKotlinFiles -> null
                else -> readLimited(zip, limits.maxFileBytes)
            }
            entries += Entry(path, isDirectory = false, size = bytes?.size?.toLong() ?: item.size.coerceAtLeast(0))
            val accepted = bytes != null &&
                textBytes + bytes.size <= limits.maxTextBytes &&
                bytes.asSequence().take(4000).none { it == 0.toByte() }
            if (!accepted) {
                if (isKotlin) truncated = true
                continue
            }
            texts[path] = requireNotNull(bytes).toString(Charsets.UTF_8)
            textBytes += bytes.size
            if (isKotlin) kotlinFiles++
        }
        return RepositorySnapshot(entries, texts, truncated)
    }

    private enum class FileKind { KOTLIN, TEXT, SKIP }

    /** Секреты (local.properties, ключи подписи) никогда не читаются. */
    private fun fileKind(path: String): FileKind {
        val fileName = path.substringAfterLast('/').lowercase()
        return when {
            fileName == "local.properties" || fileName.endsWith(".jks") || fileName.endsWith(".keystore") ||
                fileName.startsWith(".env") -> FileKind.SKIP
            fileName.endsWith(".kt") -> FileKind.KOTLIN
            fileName.endsWith(".kts") || fileName.endsWith(".toml") -> FileKind.TEXT
            fileName.startsWith("readme") && !path.contains('/') -> FileKind.TEXT
            else -> FileKind.SKIP
        }
    }

    /** Читает файл из архива; null — если файл больше лимита. */
    private fun readLimited(zip: ZipInputStream, maxBytes: Int): ByteArray? {
        val buffer = ByteArrayOutputStream()
        val chunk = ByteArray(16 * 1024)
        var tooLarge = false
        while (true) {
            val read = zip.read(chunk)
            if (read < 0) break
            if (tooLarge) continue
            if (buffer.size() + read > maxBytes) tooLarge = true else buffer.write(chunk, 0, read)
        }
        return if (tooLarge) null else buffer.toByteArray()
    }

    private suspend fun <T> request(
        path: String,
        readTimeoutMs: Int = 30_000,
        read: suspend (InputStream) -> T
    ): T = withContext(io) {
        val connection = try {
            (URL(baseUrl + path).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = readTimeoutMs
                // zipball отвечает 302 на codeload.github.com — переход в пределах HTTPS.
                instanceFollowRedirects = true
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                if (!token.isNullOrBlank()) setRequestProperty("Authorization", "Bearer $token")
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
                status == 403 || status == 404 || status == 409 || status == 451 ->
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
