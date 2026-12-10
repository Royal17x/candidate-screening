package com.example.aicodescreening.repositoryanalysis.github

import com.example.aicodescreening.model.Entry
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
internal class RepositoryTree private constructor(
    private val items: List<TreeItem>,
    private val truncated: Boolean
) {
    private val filesForAnalysis = items.filter { it.isRegularFile }
        .groupBy { RepositoryArchive.fileKind(it.path) }
        .let { files ->
            files[RepositoryArchive.FileKind.SOURCE].orEmpty() + files[RepositoryArchive.FileKind.TEXT].orEmpty()
        }
    private val entries = items.map { item -> Entry(item.path, item.type == "tree", item.size?.coerceAtLeast(0) ?: 0) }

    fun fitsArchiveBudget(maxDownloadBytes: Long): Boolean =
        !truncated && items.filter { it.type == "blob" }.sumOf { it.size ?: maxDownloadBytes } <= maxDownloadBytes

    fun completeSnapshotFrom(archive: RepositorySnapshot): RepositorySnapshot? {
        if (truncated || archive.truncated) return null
        val archiveSizes = archive.entries.associate { it.path to it.size }
        val texts = linkedMapOf<String, String>()
        for (item in filesForAnalysis) {
            val text = archive.texts[item.path] ?: return null
            if (archiveSizes[item.path] != item.size) return null
            texts[item.path] = text
        }
        return RepositorySnapshot(entries, texts, truncated = false)
    }

    suspend fun read(
        limits: SnapshotLimits,
        onProgress: (Long) -> Unit,
        fetch: suspend (path: String, size: Int) -> ByteArray?
    ): RepositorySnapshot {
        var partial = truncated
        var remainingTextBytes = limits.maxTextBytes
        val selected = mutableListOf<Pair<String, Int>>()
        for (item in filesForAnalysis) {
            currentCoroutineContext().ensureActive()
            val size = item.size
            if (size == null || size !in 0L..limits.maxFileBytes.toLong() || size > remainingTextBytes) {
                partial = true
                continue
            }
            selected += item.path to size.toInt()
            remainingTextBytes -= size
        }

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
    private data class TreeItem(val path: String, val type: String, val mode: String, val size: Long? = null) {
        val isRegularFile: Boolean get() = type == "blob" && (mode == "100644" || mode == "100755")
    }

    companion object {
        private const val PARALLEL_DOWNLOADS = 6
        private val json = Json { ignoreUnknownKeys = true }

        fun parse(body: String): RepositoryTree {
            val tree = try {
                json.decodeFromString<TreeResponse>(body)
            } catch (error: SerializationException) {
                throw GitHubException(GitHubFailure.UNAVAILABLE, "GitHub вернул некорректное дерево коммита", error)
            }
            val items = tree.items.filter { item -> item.path.split('/').none { it.isEmpty() || it == "." || it == ".." } }
            return RepositoryTree(items, tree.truncated)
        }
    }
}
