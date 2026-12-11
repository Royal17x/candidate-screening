package com.example.aicodescreening.repositoryanalysis.github

private val readmeName = Regex("README(?:\\.(?:md|markdown|mdx|txt|rst|adoc|asciidoc|textile|org))?", RegexOption.IGNORE_CASE)
internal const val README_EXCERPT_LENGTH = 600

internal fun isRootReadme(path: String): Boolean = readmeName.matches(path)

internal fun readmeExcerpt(text: String): String? {
    val excerpt = text.trim().takeIf { it.isNotEmpty() && '\u0000' !in it } ?: return null
    if (excerpt.length <= README_EXCERPT_LENGTH) return excerpt
    val end = if (excerpt[README_EXCERPT_LENGTH - 1].isHighSurrogate()) {
        README_EXCERPT_LENGTH - 1
    } else {
        README_EXCERPT_LENGTH
    }
    return excerpt.take(end).trimEnd() + "…"
}
