package com.example.aicodescreening.repositoryanalysis.github

import com.example.aicodescreening.model.Entry
import com.example.aicodescreening.repositoryanalysis.RepositoryHeuristics
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** Собирает снимок по дереву коммита, загружая только файлы, которые используются в анализе. */
internal object RepositoryTree {
    private const val MAX_SUPPORTING_FILES = 100
    private const val PARALLEL_DOWNLOADS = 6
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun read(
        body: String,
        limits: SnapshotLimits,
        onProgress: (Long) -> Unit,
        fetch: suspend (path: String, size: Int) -> ByteArray?
    ): RepositorySnapshot {
        val tree = try {
            json.decodeFromString<TreeResponse>(body)
        } catch (error: SerializationException) {
            throw GitHubException(GitHubFailure.UNAVAILABLE, "GitHub вернул некорректное дерево коммита", error)
        }
        val entries = mutableListOf<Entry>()
        val sourceFiles = mutableListOf<TreeItem>()
        val supportingFiles = mutableListOf<TreeItem>()
        for (item in tree.items) {
            currentCoroutineContext().ensureActive()
            if (item.path.split('/').any { it.isEmpty() || it == "." || it == ".." }) continue

            val isDirectory = item.type == "tree"
            entries += Entry(item.path, isDirectory, item.size?.coerceAtLeast(0) ?: 0)
            if (item.type != "blob" || (item.mode != "100644" && item.mode != "100755")) continue
            when (RepositoryArchive.fileKind(item.path)) {
                RepositoryArchive.FileKind.SOURCE -> sourceFiles += item
                RepositoryArchive.FileKind.TEXT -> supportingFiles += item
                RepositoryArchive.FileKind.SKIP -> Unit
            }
        }

        var partial = tree.truncated
        var remainingTextBytes = limits.maxTextBytes
        val selected = mutableListOf<Pair<String, Int>>()
        // Сначала резервируем место для исходников. Из конфигураций в приоритете README и корневые файлы сборки.
        fun selectFiles(candidates: List<TreeItem>, maxFiles: Int) {
            var fileCount = 0
            for (item in candidates) {
                val size = item.size
                if (fileCount == maxFiles || size == null || size !in 0L..limits.maxFileBytes.toLong() ||
                    size > remainingTextBytes
                ) {
                    partial = true
                    continue
                }
                selected += item.path to size.toInt()
                remainingTextBytes -= size
                fileCount++
            }
        }
        val (tests, applicationFiles) = sourceFiles.partition { RepositoryHeuristics.isTestFile(it.path) }
        val preferredTests = tests.take(limits.maxSourceFiles / 5)
        selectFiles(preferredTests + applicationFiles + tests.drop(preferredTests.size), limits.maxSourceFiles)
        selectFiles(supportingFiles.sortedBy { it.path.count { char -> char == '/' } }, MAX_SUPPORTING_FILES)

        val texts = linkedMapOf<String, String>()
        var downloaded = 0L
        for (batch in selected.chunked(PARALLEL_DOWNLOADS)) {
            val results = coroutineScope {
                batch.map { (path, size) -> async { fetch(path, size) } }.awaitAll()
            }
            for (index in batch.indices) {
                val (path, _) = batch[index]
                val bytes = results[index]
                if (bytes == null || RepositoryArchive.looksBinary(bytes)) {
                    partial = true
                    continue
                }
                texts[path] = bytes.toString(Charsets.UTF_8)
                downloaded += bytes.size
                onProgress(downloaded)
            }
        }
        return RepositorySnapshot(entries, texts, partial)
    }

    @Serializable
    private data class TreeResponse(
        @SerialName("tree") val items: List<TreeItem>,
        val truncated: Boolean = false
    )

    @Serializable
    private data class TreeItem(val path: String, val type: String, val mode: String, val size: Long? = null)
}
