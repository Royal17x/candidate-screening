package com.example.aicodescreening.repositoryanalysis

import com.example.aicodescreening.model.CodeLine

private const val DISPLAY_LINE_LENGTH = 120

internal fun sourceLines(content: String): List<String> {
    val normalized = content.replace("\r\n", "\n").replace('\t', ' ')
    return normalized.split('\n')
}

/** Убирает общий отступ для показа, сохраняя исходные номера строк. */
internal fun codeSnippet(
    lines: List<String>,
    range: IntRange,
    isHighlighted: (Int) -> Boolean
): List<CodeLine> {
    val visibleLines = lines.slice(range)
    val indentation = visibleLines
        .filter { it.isNotBlank() }
        .minOfOrNull { line -> line.length - line.trimStart().length } ?: 0

    return range.map { index ->
        val line = lines[index]
        val text = line.drop(indentation).trimEnd()
        val displayText = if (text.length > DISPLAY_LINE_LENGTH) {
            text.take(DISPLAY_LINE_LENGTH - 3) + "..."
        } else {
            text
        }
        CodeLine(number = index + 1, text = displayText, highlighted = isHighlighted(index))
    }
}
