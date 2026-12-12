package com.example.aicodescreening.backend

import com.example.aicodescreening.model.Analysis
import com.example.aicodescreening.model.AnalysisResult
import com.example.aicodescreening.model.AnalysisStatus
import com.example.aicodescreening.model.CodeFragment
import com.example.aicodescreening.model.CodeLine
import com.example.aicodescreening.model.Complexity
import com.example.aicodescreening.model.Entry
import com.example.aicodescreening.model.Hotspot
import com.example.aicodescreening.model.Metrics
import com.example.aicodescreening.model.Question
import com.example.aicodescreening.model.Signal
import com.example.aicodescreening.model.Stage
import com.example.aicodescreening.model.StageState
import com.example.aicodescreening.model.Tone
import com.example.aicodescreening.repositoryanalysis.RepositoryHeuristics
import com.example.aicodescreening.repositoryanalysis.RoleProfile
import com.example.aicodescreening.repositoryanalysis.countLanguageFiles

internal fun Analysis.withBackendProgress(status: BackendAnalysisStatus, elapsedSeconds: Long): Analysis {
    val stage = when (status.stage) {
        "STRUCTURE", "ROLE_ANALYSIS" -> 1
        "PUBLISHING" -> 2
        else -> 0
    }
    val queued = status.status == BackendAnalysisState.QUEUED
    return copy(
        status = if (queued) AnalysisStatus.QUEUED else AnalysisStatus.RUNNING,
        progress = status.progressPercent.coerceIn(0, 100),
        elapsedSeconds = elapsedSeconds,
        stages = backendStages(stage, queued),
        liveInsight = status.warnings.firstOrNull()
    )
}

internal fun Analysis.withBackendResult(
    status: BackendAnalysisStatus,
    report: BackendAnalysisReport?,
    tree: BackendAnalysisTree,
    readmeExcerpt: String?
): Analysis {
    if (report != null && report.commitSha != tree.commitSha) {
        throw BackendFailure("Сервер вернул отчёт и дерево из разных коммитов.")
    }
    val entries = tree.entries.map { entry ->
        Entry(path = entry.path, isDirectory = entry.kind == "tree", size = entry.sizeBytes ?: 0L)
    }
    val profile = RoleProfile.from(role)
    val hotspots = report?.keyPlaces.orEmpty()
        .filter { it.matchesRole(profile) }
        .map(BackendKeyPlace::toHotspot)
    val hotspotIds = hotspots.map { it.id }.toSet()
    val questions = report?.questions.orEmpty()
        .filter { it.keyPlaceId in hotspotIds }
        .mapIndexed { index, question -> question.toQuestion(index + 1) }
    val warnings = (status.warnings + report?.warnings.orEmpty() +
        if (tree.truncated) listOf("Дерево репозитория усечено.") else emptyList()).distinct()
    val result = AnalysisResult(
        rubricVersion = report?.rubricVersion.orEmpty(),
        skills = emptyList(),
        summary = report?.summary ?: "Дерево репозитория готово. Подробный отчёт пока недоступен.",
        levelFit = "",
        strengths = emptyList(),
        weaknesses = emptyList(),
        signals = report?.aiSignals.orEmpty().map { Signal(it.observation, Tone.NEUTRAL) },
        technologies = report?.technologies.orEmpty().map { it.name },
        metrics = Metrics(
            files = report?.fileCount ?: entries.count { !it.isDirectory },
            directories = entries.count { it.isDirectory },
            sizeBytes = entries.sumOf { it.size },
            hotspots = hotspots.size,
            complexHotspots = hotspots.count { it.complexity == Complexity.HIGH },
            questions = questions.size
        ),
        hotspots = hotspots,
        questions = questions,
        estimatedInterviewMinutes = if (questions.isEmpty()) 0 else (questions.size * 3).coerceIn(15, 60),
        entries = entries,
        usedLanguageModel = report?.components?.get("aiEnrichment") in setOf("READY", "PARTIAL"),
        skillsAvailable = false,
        isPartial = status.status == BackendAnalysisState.PARTIAL,
        warnings = warnings,
        readmeExcerpt = readmeExcerpt,
        languageFiles = countLanguageFiles(entries)
    )
    return copy(
        status = AnalysisStatus.COMPLETED,
        progress = 100,
        filesTotal = result.metrics.files,
        filesProcessed = report?.inspectedFileCount ?: 0,
        stages = backendStages(if (report == null) 1 else 3),
        repository = repository.copy(branch = report?.branch, commitSha = tree.commitSha),
        result = result
    )
}

private fun backendStages(activeStage: Int, queued: Boolean = false): List<Stage> {
    val names = listOf(
        Triple("snapshot", "Снимок коммита", if (queued) "Ожидаем свободного места в очереди" else "Сервер получает данные из GitHub"),
        Triple("analysis", "Анализ репозитория", "Сервер проверяет выбранные факторы"),
        Triple("report", "Подготовка отчёта", "Получаем отчёт и дерево проекта")
    )
    return names.mapIndexed { index, (key, title, description) ->
        val state = when {
            index < activeStage -> StageState.DONE
            index == activeStage -> StageState.ACTIVE
            else -> StageState.PENDING
        }
        Stage(key, title, description, state)
    }
}

private fun BackendKeyPlace.matchesRole(profile: RoleProfile): Boolean {
    val topicKey = when (topic) {
        "STRUCTURE" -> "architecture"
        "API" -> "network"
        "DATA" -> "database"
        "ASYNC" -> "coroutines"
        "UI", "STATE" -> "web_ui"
        else -> return false
    }
    return topicKey in profile.topicWeights && profile.includesPath(evidence.path) &&
        targetEvidence?.let { profile.includesPath(it.path) } != false
}

private fun BackendKeyPlace.toHotspot(): Hotspot = Hotspot(
    id = id,
    title = title,
    path = evidence.path,
    description = title,
    whyImportant = "Правило анализа $ruleId",
    complexity = Complexity.entries.firstOrNull { it.name == complexity } ?: Complexity.LOW,
    roleRelevance = relevanceScore,
    language = RepositoryHeuristics.languageName(evidence.path),
    startLine = evidence.fromLine,
    endLine = evidence.toLine,
    code = evidence.toCodeLines(),
    topics = listOf(topic),
    targetFragment = targetEvidence?.let {
        CodeFragment(it.path, it.fromLine, it.toLine, RepositoryHeuristics.languageName(it.path), it.toCodeLines())
    }
)

private fun BackendEvidence.toCodeLines(): List<CodeLine> = lines.mapIndexed { index, line ->
    CodeLine(number = fromLine + index, text = line, highlighted = index == 0)
}

private fun BackendQuestion.toQuestion(number: Int): Question = Question(
    id = id,
    number = number,
    text = text,
    category = topic,
    file = evidence.path,
    hotspotId = keyPlaceId
)
