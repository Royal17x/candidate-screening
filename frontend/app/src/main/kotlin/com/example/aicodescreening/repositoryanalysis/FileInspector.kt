package com.example.aicodescreening.repositoryanalysis

import com.example.aicodescreening.model.CodeLine

/** Метрики одного файла с кодом. */
internal data class FileMetrics(
    val path: String,
    val lines: List<String>,
    val codeLines: Int,
    val commentLines: Int,
    val maxNesting: Int,
    val branches: Int,
    val functions: Int,
    val documentedFunctions: Int,
    /** Сколько строк содержит ключевые слова каждой темы. */
    val topicHits: Map<String, Int>
) {
    val commentRatio: Double
        get() = if (codeLines + commentLines == 0) 0.0 else commentLines.toDouble() / (codeLines + commentLines)
}

internal object FileInspector {
    private val commentStart = Regex("^\\s*(//|#(?!include|!)|/\\*|\\*|<!--|--|\"\"\"|''')")
    private val branchPattern = Regex("\\b(if|else if|elif|when|switch|case|catch|for|while)\\b|&&|\\|\\||\\?\\s*[^:.]")
    private val functionPattern = Regex(
        "\\b(fun|function|def|func|fn)\\s+[A-Za-z_]|" +
            "\\b(const|let|val|var)\\s+[A-Za-z_][A-Za-z0-9_]*\\s*=\\s*(async\\s*)?\\(?[^)]*\\)?\\s*=>|" +
            "\\b(public|private|protected|internal)\\s+[\\w<>\\[\\], ]+\\s+\\w+\\s*\\("
    )
    private val symbolPatterns = listOf(
        Regex("\\b(?:fun|function|def|func|fn)\\s+([A-Za-z_][A-Za-z0-9_]*)"),
        Regex("\\b(?:const|let|val|var)\\s+([A-Za-z_][A-Za-z0-9_]*)\\s*="),
        Regex("\\b(?:class|object|interface|struct)\\s+([A-Za-z_][A-Za-z0-9_]*)")
    )
    fun inspect(path: String, content: String): FileMetrics {
        val lines = content.replace("\r\n", "\n").replace('\t', ' ').split('\n')
        var code = 0
        var comments = 0
        var depth = 0
        var maxDepth = 0
        var branches = 0
        var functions = 0
        var documented = 0
        var previousWasComment = false
        val hits = HashMap<String, Int>()
        val indentUnit = detectIndent(lines)
        val usesBraces = content.count { it == '{' } > lines.size / 20

        for (line in lines) {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) {
                previousWasComment = false
                continue
            }
            val isComment = commentStart.containsMatchIn(line)
            if (isComment) {
                comments++
            } else {
                code++
                branches += branchPattern.findAll(trimmed).count()
                if (functionPattern.containsMatchIn(trimmed)) {
                    functions++
                    if (previousWasComment) documented++
                }
            }

            if (usesBraces) {
                depth += trimmed.count { it == '{' } - trimmed.count { it == '}' }
                if (depth < 0) depth = 0
                if (depth > maxDepth) maxDepth = depth
            } else if (indentUnit > 0) {
                val indent = line.length - line.trimStart().length
                val level = indent / indentUnit
                if (level > maxDepth) maxDepth = level
            }

            if (!isComment) {
                for (topic in Topics.all) {
                    if (topic.keywords.containsMatchIn(trimmed)) {
                        hits[topic.key] = (hits[topic.key] ?: 0) + 1
                    }
                }
            }
            previousWasComment = isComment
        }

        val lowerPath = path.lowercase()
        for (topic in Topics.all) {
            if (topic.pathHints.any { lowerPath.contains(it) }) {
                hits[topic.key] = (hits[topic.key] ?: 0) + 3
            }
        }

        return FileMetrics(
            path = path,
            lines = lines,
            codeLines = code,
            commentLines = comments,
            maxNesting = maxDepth,
            branches = branches,
            functions = functions,
            documentedFunctions = documented,
            topicHits = hits
        )
    }

    private fun detectIndent(lines: List<String>): Int {
        val indents = lines.asSequence()
            .filter { it.isNotBlank() }
            .map { it.length - it.trimStart().length }
            .filter { it > 0 }
            .take(200)
            .toList()
        if (indents.isEmpty()) return 0
        return indents.minOrNull()?.coerceIn(2, 8) ?: 4
    }

    /** Находит фрагмент файла, где больше всего строк по выбранной теме. */
    fun codeWindow(metrics: FileMetrics, topic: Topic, size: Int = 15): Pair<Int, List<CodeLine>> {
        val lines = metrics.lines
        if (lines.isEmpty()) return 1 to emptyList()
        val matches = BooleanArray(lines.size) { topic.keywords.containsMatchIn(lines[it]) }
        var bestStart = 0
        var bestScore = -1
        val window = minOf(size, lines.size)
        var current = (0 until window).count { matches[it] }
        bestScore = current
        for (start in 1..(lines.size - window)) {
            if (matches[start - 1]) current--
            if (matches[start + window - 1]) current++
            if (current > bestScore) {
                bestScore = current
                bestStart = start
            }
        }
        // Начинаем окно с объявления функции, если оно рядом выше.
        for (back in 0..4) {
            val idx = bestStart - back
            if (idx < 0) break
            if (functionPattern.containsMatchIn(lines[idx])) {
                bestStart = idx
                break
            }
        }
        val end = minOf(lines.size, bestStart + window)
        val baseIndent = (bestStart until end)
            .map { lines[it] }
            .filter { it.isNotBlank() }
            .minOfOrNull { it.length - it.trimStart().length } ?: 0

        var highlighted = 0
        val result = (bestStart until end).map { i ->
            val raw = lines[i]
            val text = (if (raw.length >= baseIndent) raw.substring(baseIndent) else raw.trimStart())
                .trimEnd()
                .let { if (it.length > 120) it.take(117) + "..." else it }
            val highlight = matches[i] && highlighted < 3 && !commentStart.containsMatchIn(raw)
            if (highlight) highlighted++
            CodeLine(number = i + 1, text = text, highlighted = highlight)
        }
        return (bestStart + 1) to result
    }

    fun primarySymbol(code: List<CodeLine>, fallback: String): String {
        for (line in code) {
            for (pattern in symbolPatterns) {
                val match = pattern.find(line.text)
                if (match != null) return match.groupValues[1]
            }
        }
        return fallback
    }
}
