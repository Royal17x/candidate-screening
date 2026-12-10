package com.example.aicodescreening.repositoryanalysis.github

import com.example.aicodescreening.model.Entry
import com.example.aicodescreening.repositoryanalysis.RepositoryHeuristics
import com.example.aicodescreening.repositoryanalysis.TechDetector
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Извлекает дерево и разрешённые для анализа тексты, не записывая архив на диск. */
internal object RepositoryArchive {
    private const val BINARY_CHECK_BYTES = 4000
    private const val MAX_EXPANDED_BYTES = 256L * 1024 * 1024

    suspend fun read(archive: ZipInputStream, limits: SnapshotLimits): RepositorySnapshot {
        val entries = mutableListOf<Entry>()
        val texts = linkedMapOf<String, String>()
        var textBytes = 0L
        var truncated = false
        var expandedBytes = 0L
        val chunk = ByteArray(16 * 1024)

        while (true) {
            currentCoroutineContext().ensureActive()
            val item = archive.nextEntry ?: break
            // GitHub добавляет корневой каталог с названием репозитория и SHA.
            val path = item.name.substringAfter('/', "").trimEnd('/')
            val validPath = path.isNotEmpty() && path.split('/').none { it.isEmpty() || it == "." || it == ".." }
            val kind = if (validPath && !item.isDirectory) fileKind(path) else FileKind.SKIP
            val textLimit = minOf(limits.maxFileBytes.toLong(), limits.maxTextBytes - textBytes)
            var buffer = if (kind == FileKind.SKIP) null else ByteArrayOutputStream()
            var size = 0L
            // Считаем распакованные байты и для файлов, которые не будут анализироваться.
            while (true) {
                currentCoroutineContext().ensureActive()
                val count = archive.read(chunk)
                if (count < 0) break
                size += count
                expandedBytes += count
                if (expandedBytes > MAX_EXPANDED_BYTES) {
                    throw GitHubException(GitHubFailure.TOO_LARGE, "Слишком большой объём распакованных данных.")
                }
                if (size > textLimit) buffer = null
                buffer?.write(chunk, 0, count)
            }

            if (!validPath) continue
            entries += Entry(path, isDirectory = item.isDirectory, size = size)
            if (kind == FileKind.SKIP) continue
            val bytes = buffer?.toByteArray()
            if (bytes == null || looksBinary(bytes)) {
                truncated = true
                continue
            }

            texts[path] = bytes.toString(Charsets.UTF_8)
            textBytes += bytes.size
        }

        return RepositorySnapshot(entries, texts, truncated)
    }

    fun looksBinary(bytes: ByteArray): Boolean {
        val bytesToCheck = minOf(bytes.size, BINARY_CHECK_BYTES)
        for (index in 0 until bytesToCheck) {
            if (bytes[index] == 0.toByte()) return true
        }
        return false
    }

    enum class FileKind { SOURCE, TEXT, SKIP }

    fun fileKind(path: String): FileKind {
        val fileName = path.substringAfterLast('/').lowercase()
        val isLocalConfiguration = fileName == "local.properties" || fileName.startsWith(".env")
        val isSigningKey = fileName.endsWith(".jks") || fileName.endsWith(".keystore")
        if (isLocalConfiguration || isSigningKey) return FileKind.SKIP

        return when {
            RepositoryHeuristics.isIgnored(path) -> FileKind.SKIP
            RepositoryHeuristics.isCodeFile(path) -> FileKind.SOURCE
            TechDetector.isManifest(path) -> FileKind.TEXT
            fileName.startsWith("readme") && '/' !in path -> FileKind.TEXT
            else -> FileKind.SKIP
        }
    }
}
