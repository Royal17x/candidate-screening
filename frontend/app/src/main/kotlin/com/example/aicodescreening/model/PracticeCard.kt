package com.example.aicodescreening.model

internal data class PracticeCard(val hotspot: Hotspot, val task: String)

internal fun AnalysisResult.practiceCards(): List<PracticeCard> {
    val questionsByHotspot = questions.groupBy { it.hotspotId }
    return hotspots.asSequence()
        .filter { it.code.any { line -> line.text.isNotBlank() } }
        .distinctBy { Triple(it.path, it.startLine, it.endLine) }
        .take(8)
        .map { hotspot ->
            val prefix = "${hotspot.path}:${hotspot.startLine}. "
            val question = questionsByHotspot[hotspot.id]
                ?.firstNotNullOfOrNull { it.text.removePrefix(prefix).trim().takeIf(String::isNotEmpty) }
            PracticeCard(
                hotspot,
                question ?: "Объясните, за что отвечает этот фрагмент. Какой тест подтвердит его поведение?"
            )
        }
        .toList()
}
