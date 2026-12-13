package com.example.aicodescreening.repositoryanalysis.github

private val readmeName = Regex("README(?:\\.(?:md|markdown|mdx|txt|rst|adoc|asciidoc|textile|org))?", RegexOption.IGNORE_CASE)
private val decorativeHtml = Regex("""<(picture|svg|style|script)\b[^>]*>.*?</\1\s*>|<!--.*?-->""",
    setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
private val htmlTag = Regex("""</?[A-Za-z][^>]*>""")
private val codeBlock = Regex("""(?ms)^ *(\x60{3}|~~~).*?^ *\1[^\n]*""")
private val linkedBadge = Regex("""\[\s*!\[[^\]\n]*]\([^)\n]*\)\s*]\([^)\n]*\)""")
private val image = Regex("""!\[[^\]\n]*]\([^)\n]*\)""")
private val link = Regex("""\[([^\]\n]+)]\([^)\n]*\)""")
internal const val README_PREFIX_LENGTH = 8_192
private const val README_EXCERPT_LENGTH = 600

internal fun isRootReadme(path: String): Boolean = readmeName.matches(path)

internal fun readmeExcerpt(text: String): String? {
    val prefix = text.take(README_PREFIX_LENGTH)
    if ('\u0000' in prefix) return null
    val excerpt = prefix.replace(decorativeHtml, "").replace(codeBlock, "")
        .replace(linkedBadge, "").replace(image, "").replace(link, "$1").replace(htmlTag, "")
        .lineSequence()
        .map { it.trim().trimStart('#').trim() }
        .filter { it.isNotBlank() && it.any(Char::isLetterOrDigit) }
        .joinToString("\n")
        .takeIf { it.isNotBlank() } ?: return null
    if (excerpt.length <= README_EXCERPT_LENGTH) return excerpt
    val end = if (excerpt[README_EXCERPT_LENGTH - 1].isHighSurrogate()) {
        README_EXCERPT_LENGTH - 1
    } else {
        README_EXCERPT_LENGTH
    }
    return excerpt.take(end).trimEnd() + "…"
}
