package com.example.aicodescreening.repositoryanalysis

import com.example.aicodescreening.model.Analysis
import com.example.aicodescreening.model.AnalysisResult
import com.example.aicodescreening.model.AnalysisSettings
import com.example.aicodescreening.model.AnalysisStatus
import com.example.aicodescreening.model.Complexity
import com.example.aicodescreening.model.Entry
import com.example.aicodescreening.model.Level
import com.example.aicodescreening.model.Metrics
import com.example.aicodescreening.model.Question
import com.example.aicodescreening.model.RepositoryInfo
import com.example.aicodescreening.model.SkillAssessment
import com.example.aicodescreening.model.SkillStatus
import com.example.aicodescreening.model.SourceLanguage
import com.example.aicodescreening.model.StageState
import com.example.aicodescreening.repositoryanalysis.github.GitHubException
import com.example.aicodescreening.repositoryanalysis.github.GitHubFailure
import com.example.aicodescreening.repositoryanalysis.github.GitHubSource
import com.example.aicodescreening.repositoryanalysis.github.RepositorySnapshot
import com.example.aicodescreening.repositoryanalysis.github.SnapshotLimits
import com.example.aicodescreening.repositoryanalysis.github.isRootReadme
import com.example.aicodescreening.repositoryanalysis.github.readmeExcerpt
import com.example.aicodescreening.repositoryanalysis.skills.CodeQualityRubric
import com.example.aicodescreening.repositoryanalysis.skills.Rubric
import com.example.aicodescreening.repositoryanalysis.skills.Rubrics
import com.example.aicodescreening.repositoryanalysis.skills.SkillEvaluator
import java.time.Instant
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Ошибка анализа с кодом для понятного сообщения на экране «Новый анализ». */
class AnalysisFailure(val code: Code, message: String) : Exception(message) {
    enum class Code { NOT_ACCESSIBLE, EMPTY, NO_SUPPORTED_CODE, TOO_LARGE, RATE_LIMITED, NETWORK }
}

/**
 * Анализирует один снимок репозитория на устройстве и публикует этапы для экрана загрузки.
 */
class AnalysisEngine(
    private val github: GitHubSource,
    private val insights: CodeAnalysisClient = HeuristicOnlyClient,
    private val now: () -> Instant = Instant::now,
    private val limits: SnapshotLimits = SnapshotLimits()
) {
    @Volatile
    private var lastSnapshot: CachedSnapshot? = null
    private val inspectionDispatcher = Dispatchers.Default.limitedParallelism(4)

    suspend fun analyze(
        owner: String,
        name: String,
        settings: AnalysisSettings,
        source: RepositoryInfo? = null,
        onUpdate: (Analysis) -> Unit
    ): Analysis {
        val startedAt = now()
        val initialState = runningAnalysis(
            owner = owner,
            name = name,
            settings = settings,
            id = "$owner/$name@${startedAt.toEpochMilli()}",
            createdAt = startedAt.toString(),
            progress = 2
        )
        val progress = Progress(
            initial = initialState,
            startedAt = startedAt,
            now = now,
            onUpdate = onUpdate
        )
        val heuristics = RepositoryHeuristics(settings.role, settings.level, settings.factors)
        progress.publish()
        val snapshot = downloadSnapshot(owner, name, progress, source)
        val entries = snapshot.entries

        val sources = snapshot.texts.filterKeys { RepositoryHeuristics.isCodeFile(it) }
        if (sources.isEmpty()) {
            throw AnalysisFailure(
                AnalysisFailure.Code.NO_SUPPORTED_CODE,
                if (snapshot.truncated) {
                    "В доступной части репозитория не удалось прочитать исходный код."
                } else {
                    "В репозитории нет файлов поддерживаемых языков. Поддерживаются " + SourceLanguage.titles + "."
                }
            )
        }
        val languages = sources.keys.mapNotNull(SourceLanguage::forPath)
            .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }
        val readme = snapshot.texts.entries.firstOrNull { (path, _) -> isRootReadme(path) }
            ?.value?.let(::readmeExcerpt)
        val projectStack = snapshot.detectTechnologies(languages)
        val technologies = if (settings.factors.technologies) projectStack else emptyList()
        val relatedStack = technologies.take(3)
        val skillsDescription = relatedStack.takeIf { it.isNotEmpty() }
            ?.let { "Проверяем ${it.joinToString(", ")} с учётом роли" }
        progress.update {
            it.copy(progress = 30, filesTotal = sources.size)
                .withStage(AnalysisStep.STRUCTURE, StageState.DONE, structureNote(sources.size, snapshot.truncated))
                .withStage(AnalysisStep.SKILLS, StageState.ACTIVE, skillsDescription)
        }

        val rubric = Rubrics.forProject(heuristics.profile, languages, projectStack)
        val skills = SkillEvaluator.evaluate(rubric, sources)
        val scored = inspectSources(sources, heuristics, liveInsight(skills), progress)
        val confirmedCount = skills.count { it.status == SkillStatus.CONFIRMED }
        progress.update {
            it.copy(progress = 84, filesProcessed = sources.size)
                .withStage(AnalysisStep.SKILLS, StageState.DONE, "Навыков подтверждено: $confirmedCount из ${skills.size}")
                .withStage(AnalysisStep.HOTSPOTS, StageState.ACTIVE)
        }

        val localHotspots = heuristics.buildHotspots(scored, sources, if (settings.factors.roleHotspots) 12 else 6)
        progress.update {
            it.copy(progress = 90)
                .withStage(AnalysisStep.HOTSPOTS, StageState.DONE, "Найдено участков: ${localHotspots.size}")
                .withStage(AnalysisStep.QUESTIONS, StageState.ACTIVE)
        }

        val overview = heuristics.overview(skills)
        val enrichmentRequest = InsightRequest(
            repository = "$owner/$name",
            role = settings.role,
            level = settings.level,
            technologies = technologies,
            hotspots = localHotspots,
            draftSummary = overview.summary
        )
        val enrichment = tryEnrichment(enrichmentRequest)
        val hotspots = localHotspots.map { hotspot ->
            val explanation = enrichment?.whyImportant?.get(hotspot.id)
            if (explanation == null) hotspot else hotspot.copy(whyImportant = explanation)
        }
        // Вопросы по навыкам всегда остаются, поскольку привязаны к рубрике и коду.
        val hotspotQuestions = enrichment?.questions?.takeIf { it.isNotEmpty() }
            ?: heuristics.buildQuestions(localHotspots)
        val questions = renumber(skillQuestions(skills, rubric, settings.level) + hotspotQuestions)

        val result = AnalysisResult(
            rubricVersion = rubric.version,
            skills = skills,
            summary = enrichment?.summary ?: overview.summary,
            levelFit = overview.levelFit,
            strengths = overview.strengths,
            weaknesses = overview.weaknesses,
            signals = overview.signals,
            technologies = technologies,
            metrics = Metrics(
                files = entries.count { !it.isDirectory },
                directories = entries.count { it.isDirectory },
                sizeBytes = entries.sumOf { it.size },
                hotspots = hotspots.size,
                complexHotspots = hotspots.count { it.complexity == Complexity.HIGH },
                questions = questions.size
            ),
            hotspots = hotspots,
            questions = questions,
            estimatedInterviewMinutes = estimateMinutes(questions.size),
            entries = limitEntries(entries, sources.keys),
            usedLanguageModel = enrichment != null,
            readmeExcerpt = readme,
            languageFiles = countLanguageFiles(entries),
            isPartial = snapshot.truncated,
            warnings = if (snapshot.truncated) {
                listOf("Часть файлов пропущена из-за ограничения размера или недоступна на GitHub.")
            } else {
                emptyList()
            }
        )
        progress.update {
            it.copy(status = AnalysisStatus.COMPLETED, progress = 100, result = result)
                .withStage(AnalysisStep.QUESTIONS, StageState.DONE, "Подготовлено вопросов: ${questions.size}")
        }
        return progress.current
    }

    private suspend fun downloadSnapshot(
        owner: String, name: String, progress: Progress, source: RepositoryInfo?
    ): RepositorySnapshot {
        val pinned = source?.takeIf { it.commitSha != null && it.owner == owner && it.name == name }
        val repository = if (pinned == null) github.call { repository(owner, name) } else null
        if (repository?.isPrivate == true) {
            throw AnalysisFailure(AnalysisFailure.Code.NOT_ACCESSIBLE, "Поддерживаются только публичные репозитории")
        }
        if (repository?.sizeKb == 0L) {
            throw AnalysisFailure(AnalysisFailure.Code.EMPTY, "В репозитории нет кода для анализа")
        }
        val branch = pinned?.branch ?: repository?.defaultBranch
        val commitSha = pinned?.commitSha ?: github.call { latestCommit(owner, name, requireNotNull(branch)) }
        val shortSha = commitSha.take(7)
        val cached = lastSnapshot?.takeIf { it.owner == owner && it.name == name && it.sha == commitSha }
        progress.update {
            it.copy(
                progress = 6,
                repository = pinned ?: it.repository.copy(
                    name = repository?.name ?: name,
                    branch = branch,
                    pushedAt = repository?.pushedAt?.toString(),
                    commitSha = commitSha
                )
            ).withStage(
                AnalysisStep.SNAPSHOT, StageState.ACTIVE,
                if (cached == null) "Загружаем коммит $shortSha" else "Используем коммит $shortSha из памяти"
            )
        }
        val snapshot = if (cached != null) {
            cached.snapshot
        } else {
            lastSnapshot = null
            github.call { snapshot(owner, name, commitSha, limits, repository?.sizeKb, progress::onBytesDownloaded) }.also {
                currentCoroutineContext().ensureActive()
                if (!it.truncated) lastSnapshot = CachedSnapshot(owner, name, commitSha, it)
            }
        }
        progress.update {
            it.copy(progress = 22)
                .withStage(
                    AnalysisStep.SNAPSHOT, StageState.DONE,
                    if (cached == null) "Снимок коммита $shortSha получен" else "Коммит $shortSha уже загружен"
                )
                .withStage(AnalysisStep.STRUCTURE, StageState.ACTIVE)
        }
        return snapshot
    }

    private fun RepositorySnapshot.detectTechnologies(languages: List<SourceLanguage>): List<String> {
        val manifests = texts.filterKeys { path ->
            TechDetector.isManifest(path) && !RepositoryHeuristics.isIgnored(path)
        }
        return TechDetector.detect(entries, manifests, languages)
    }

    private suspend fun inspectSources(
        sources: Map<String, String>,
        heuristics: RepositoryHeuristics,
        insight: String?,
        progress: Progress
    ): List<RepositoryHeuristics.ScoredFile> = coroutineScope {
        val scored = mutableListOf<RepositoryHeuristics.ScoredFile>()
        var inspected = 0
        for (batch in sources.entries.chunked(32)) {
            val results = batch.map { (path, content) ->
                async(inspectionDispatcher) {
                    heuristics.score(FileInspector.inspect(path, content))
                }
            }.awaitAll()
            scored += results.filterNotNull()
            inspected += batch.size
            val share = inspected.toDouble() / sources.size
            progress.update { current ->
                current.copy(
                    progress = (30 + 50 * share).roundToInt().coerceIn(30, 80),
                    filesProcessed = inspected,
                    liveInsight = if (inspected >= maxOf(3, sources.size / 3)) insight else current.liveInsight
                )
            }
        }
        scored
    }

    private suspend fun tryEnrichment(request: InsightRequest): InsightResult? {
        if (!insights.isEnabled || request.hotspots.isEmpty()) return null
        return try {
            insights.enrich(request)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Если сервис недоступен или вернул неверный ответ, остаётся локальный результат.
            null
        }
    }

    /**
     * По одному вопросу на навык: для подтверждённых и спорных — по найденному коду,
     * для «Недостаточно данных» — общий вопрос рубрики, чтобы проверить навык устно.
     */
    private fun skillQuestions(skills: List<SkillAssessment>, rubric: Rubric, level: Level): List<Question> =
        skills.mapNotNull { skill ->
            val evidence = skill.evidence.firstOrNull()
            val text = CodeQualityRubric.interviewQuestion(skill.id, level, evidence)
                ?: evidence?.question ?: SkillEvaluator.fallbackQuestion(rubric, skill.id) ?: return@mapNotNull null
            Question(
                id = "skill-${skill.id}",
                number = 0,
                text = text,
                category = skill.title,
                file = evidence?.path?.substringAfterLast('/') ?: "",
                hotspotId = null
            )
        }

    private fun renumber(questions: List<Question>): List<Question> =
        questions.distinctBy { it.text }.mapIndexed { index, q ->
            q.copy(id = if (q.id.startsWith("skill-")) q.id else "q${index + 1}", number = index + 1)
        }

    private fun structureNote(sourceFiles: Int, truncated: Boolean): String =
        if (truncated) {
            "Файлов с кодом: $sourceFiles (снимок получен частично)"
        } else {
            "Файлов с кодом: $sourceFiles. Определены модули и зависимости."
        }

    /** Переводит ошибки GitHub в ошибки анализа с текстом для пользователя. */
    private suspend fun <T> GitHubSource.call(block: suspend GitHubSource.() -> T): T = try {
        block()
    } catch (e: GitHubException) {
        throw when (e.failure) {
            GitHubFailure.NOT_ACCESSIBLE -> AnalysisFailure(
                AnalysisFailure.Code.NOT_ACCESSIBLE,
                "Репозиторий не найден или приватный. Поддерживаются только публичные репозитории"
            )
            GitHubFailure.EMPTY -> AnalysisFailure(AnalysisFailure.Code.EMPTY, "В репозитории нет кода для анализа")
            GitHubFailure.TOO_LARGE -> AnalysisFailure(
                AnalysisFailure.Code.TOO_LARGE,
                e.message ?: "Не удалось загрузить дерево репозитория из-за ограничения размера"
            )
            GitHubFailure.RATE_LIMITED -> AnalysisFailure(
                AnalysisFailure.Code.RATE_LIMITED,
                "Превышен лимит запросов к GitHub (60 в час). Попробуйте позже"
            )
            GitHubFailure.UNAVAILABLE -> AnalysisFailure(
                AnalysisFailure.Code.NETWORK,
                "Нет подключения к интернету или GitHub недоступен"
            )
        }
    }

    private fun liveInsight(skills: List<SkillAssessment>): String? {
        val confirmed = skills.filter { it.status == SkillStatus.CONFIRMED }.map { it.title }.take(2)
        return when (confirmed.size) {
            0 -> null
            1 -> "${confirmed[0]} — подтверждено кодом."
            else -> "${confirmed[0]} и ${confirmed[1].replaceFirstChar { it.lowercase() }} — подтверждены кодом."
        }
    }

    private fun estimateMinutes(questions: Int): Int =
        if (questions == 0) 0 else ((questions * 2.5 / 5.0).roundToInt() * 5).coerceAtLeast(5)

    /** Дерево включает все проанализированные исходники даже у проектов с большим числом ресурсов. */
    private fun limitEntries(entries: List<Entry>, sourcePaths: Set<String>): List<Entry> {
        val visible = entries.filterNot { RepositoryHeuristics.isIgnored(it.path) }
        val maxEntries = 10_000
        if (visible.size <= maxEntries) return visible
        val (sources, rest) = visible.partition { it.path in sourcePaths }
        val remaining = (maxEntries - sources.size).coerceAtLeast(0)
        return (sources + rest.sortedBy { it.path.count { c -> c == '/' } }.take(remaining)).sortedBy { it.path }
    }

    private data class CachedSnapshot(
        val owner: String,
        val name: String,
        val sha: String,
        val snapshot: RepositorySnapshot
    )

    private class Progress(
        initial: Analysis,
        private val startedAt: Instant,
        private val now: () -> Instant,
        private val onUpdate: (Analysis) -> Unit
    ) {
        var current = initial
            private set

        fun update(transform: (Analysis) -> Analysis) {
            current = transform(current)
            publish()
        }

        fun publish() {
            current = current.copy(elapsedSeconds = now().epochSecond - startedAt.epochSecond)
            onUpdate(current)
        }

        fun onBytesDownloaded(bytes: Long) {
            val megabytes = bytes / (1024.0 * 1024.0)
            val percent = (6 + megabytes * 2).roundToInt().coerceIn(6, 20)
            if (percent > current.progress) update { it.copy(progress = percent) }
        }
    }
}
