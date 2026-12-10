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

    suspend fun read(archive: ZipInputStream, limits: SnapshotLimits): RepositorySnapshot {
        val entries = mutableListOf<Entry>()
        val texts = linkedMapOf<String, String>()
        var sourceFiles = 0
        var textBytes = 0L
        var truncated = false

        while (true) {
            currentCoroutineContext().ensureActive()
            val item = archive.nextEntry ?: break
            // GitHub добавляет корневой каталог с названием репозитория и SHA.
            val path = item.name.substringAfter('/', "").trimEnd('/')
            if (path.isEmpty() || ".." in path.split('/')) continue

            if (item.isDirectory) {
                entries += Entry(path, isDirectory = true, size = 0)
                continue
            }

            val kind = fileKind(path)
            val isSource = kind == FileKind.SOURCE
            val sourceLimitReached = isSource && sourceFiles >= limits.maxSourceFiles
            val bytes = if (kind == FileKind.SKIP || sourceLimitReached) {
                null
            } else {
                readLimited(archive, limits.maxFileBytes)
            }

            val size = bytes?.size?.toLong() ?: item.size.coerceAtLeast(0)
            entries += Entry(path, isDirectory = false, size = size)

            if (bytes == null || textBytes + bytes.size > limits.maxTextBytes || looksBinary(bytes)) {
                if (isSource) truncated = true
                continue
            }

            texts[path] = bytes.toString(Charsets.UTF_8)
            textBytes += bytes.size
            if (isSource) sourceFiles++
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

    /** Если файл слишком большой, дочитывает запись архива без сохранения её содержимого. */
    private fun readLimited(archive: ZipInputStream, maxBytes: Int): ByteArray? {
        val buffer = ByteArrayOutputStream()
        val chunk = ByteArray(16 * 1024)
        var tooLarge = false

        while (true) {
            val bytesRead = archive.read(chunk)
            if (bytesRead < 0) break
            if (tooLarge) continue

            if (buffer.size() + bytesRead > maxBytes) {
                tooLarge = true
            } else {
                buffer.write(chunk, 0, bytesRead)
            }
        }
        return if (tooLarge) null else buffer.toByteArray()
    }
}
