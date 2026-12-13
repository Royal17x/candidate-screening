package com.example.aicodescreening.repositoryanalysis

import com.example.aicodescreening.model.AnalysisResult
import com.example.aicodescreening.model.Entry
import com.example.aicodescreening.model.LanguageFiles
import com.example.aicodescreening.model.SkillStatus
import com.example.aicodescreening.model.SourceLanguage
import com.example.aicodescreening.repositoryanalysis.github.readmeExcerpt as cleanReadmeExcerpt

internal fun countLanguageFiles(entries: List<Entry>): List<LanguageFiles> =
    entries.asSequence()
        .filter { !it.isDirectory && RepositoryHeuristics.isCodeFile(it.path) }
        .mapNotNull { SourceLanguage.forPath(it.path) }
        .groupingBy { it.title }
        .eachCount()
        .map { (language, count) -> LanguageFiles(language, count) }
        .sortedWith(compareByDescending<LanguageFiles> { it.count }.thenBy { it.name })

internal fun AnalysisResult.languagesInSnapshot(): List<LanguageFiles> =
    languageFiles ?: countLanguageFiles(entries)

internal fun AnalysisResult.technologiesWithoutLanguages(languages: List<LanguageFiles>): List<String> =
    technologies.filterNot { technology ->
        languages.any { it.name.equals(technology, ignoreCase = true) }
    }

private const val OLD_README_FINDING = "README не описывает проект"
private val questionLocation = Regex("""^[^\n]+, строки \d+–\d+\.\s+""")

internal fun AnalysisResult.projectDescription(): String? = readmeExcerpt?.let(::cleanReadmeExcerpt)

internal fun AnalysisResult.briefSummary(): String =
    if (summary.contains(OLD_README_FINDING, ignoreCase = true)) {
        "Отчёт собран по исходникам выбранного коммита."
    } else {
        summary
    }

internal fun AnalysisResult.itemsToVerify(): List<String> =
    weaknesses.filterNot { it.contains(OLD_README_FINDING, ignoreCase = true) }.take(3)

internal fun AnalysisResult.interviewFocus(): String? {
    val unconfirmed = skills.filter { it.status != SkillStatus.CONFIRMED }
    val nextQuestion = unconfirmed.firstNotNullOfOrNull { skill -> questions.firstOrNull { it.id == "skill-${skill.id}" } }
        ?: questions.firstOrNull() ?: return null
    val prompt = nextQuestion.text.replaceFirst(questionLocation, "")
    return if (prompt == nextQuestion.text || nextQuestion.file.isBlank()) prompt else "${nextQuestion.file} — $prompt"
}
