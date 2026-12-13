package com.example.aicodescreening.repositoryanalysis.skills

import com.example.aicodescreening.model.Evidence
import com.example.aicodescreening.model.SkillAssessment
import com.example.aicodescreening.model.SkillStatus
import com.example.aicodescreening.repositoryanalysis.FileInspector
import com.example.aicodescreening.repositoryanalysis.RepositoryHeuristics
import com.example.aicodescreening.repositoryanalysis.codeSnippet
import com.example.aicodescreening.repositoryanalysis.sourceLines
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * Строит матрицу навыков по исходникам снимка.
 * Подтверждено — найдены свидетельства по нескольким критериям; Обсудить — по одному;
 * Недостаточно данных — свидетельств нет, указывается причина (AC-03).
 */
internal object SkillEvaluator {
    private const val CONTEXT_LINES = 5

    suspend fun evaluate(rubric: Rubric, files: Map<String, String>): List<SkillAssessment> {
        val sources = files.filterKeys { path -> RepositoryHeuristics.isCodeFile(path) }
        val criteria = rubric.skills.flatMap { it.criteria }
        val (testCriteria, sourceCriteria) = criteria.partition { it.testsOnly }
        val bestMatches = mutableMapOf<Criterion, EvidenceMatch>()
        for ((path, content) in sources) {
            currentCoroutineContext().ensureActive()
            val applicable = if (RepositoryHeuristics.isTestFile(path)) testCriteria else sourceCriteria
            if (applicable.isEmpty()) continue

            val lines = sourceLines(content)
            val counts = IntArray(applicable.size)
            val firstMatches = IntArray(applicable.size) { -1 }
            for ((lineIndex, line) in lines.withIndex()) {
                if (line.isBlank() || FileInspector.isComment(line)) continue
                for (criterionIndex in applicable.indices) {
                    if (applicable[criterionIndex].pattern.containsMatchIn(line)) {
                        if (counts[criterionIndex] == 0) firstMatches[criterionIndex] = lineIndex
                        counts[criterionIndex]++
                    }
                }
            }
            for ((index, criterion) in applicable.withIndex()) {
                if (counts[index] > (bestMatches[criterion]?.count ?: 0)) {
                    bestMatches[criterion] = EvidenceMatch(path, lines, firstMatches[index], counts[index])
                }
            }
        }

        return rubric.skills.map { skill ->
            val evidence = skill.criteria.mapNotNull { criterion ->
                bestMatches[criterion]?.let { match -> buildEvidence(criterion, match) }
            }
            val (status, reason) = when {
                evidence.isEmpty() -> SkillStatus.INSUFFICIENT to insufficientReason(skill, sources.size)
                evidence.size >= 2 || skill.criteria.size == 1 ->
                    SkillStatus.CONFIRMED to "Найдено свидетельств: ${evidence.size} из ${skill.criteria.size} критериев."
                else -> SkillStatus.DISCUSS to
                    "Найдено свидетельство только по критерию «${evidence.first().criterion}». Уточните остальное на интервью."
            }
            SkillAssessment(
                id = skill.id,
                title = skill.title,
                description = skill.description,
                status = status,
                reason = reason,
                evidence = evidence
            )
        }
    }

    fun fallbackQuestion(rubric: Rubric, skillId: String): String? =
        rubric.skills.firstOrNull { it.id == skillId }?.fallbackQuestion

    private fun insufficientReason(skill: SkillRule, filesCount: Int): String {
        val missing = skill.criteria.joinToString("; ") { it.title.replaceFirstChar { c -> c.lowercase() } }
        return "В $filesCount файлах с кодом не найдено признаков: $missing. Это не нулевая оценка — уточните навык на интервью."
    }

    private fun buildEvidence(criterion: Criterion, match: EvidenceMatch): Evidence {
        val (path, lines, center) = match
        val start = (center - CONTEXT_LINES).coerceAtLeast(0)
        val end = (center + CONTEXT_LINES).coerceAtMost(lines.lastIndex)
        val code = codeSnippet(lines, start..end) { index ->
            val line = lines[index]
            !FileInspector.isComment(line) && criterion.pattern.containsMatchIn(line)
        }
        val fileName = path.substringAfterLast('/')
        return Evidence(
            criterion = criterion.title,
            explanation = criterion.explanation,
            path = path,
            startLine = start + 1,
            endLine = end + 1,
            code = code,
            question = criterion.question.replace("{file}", fileName)
        )
    }

    private data class EvidenceMatch(
        val path: String,
        val lines: List<String>,
        val firstLine: Int,
        val count: Int
    )
}
