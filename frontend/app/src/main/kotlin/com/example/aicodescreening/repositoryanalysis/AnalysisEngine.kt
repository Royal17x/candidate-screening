package com.example.aicodescreening.repositoryanalysis

import com.example.aicodescreening.model.Analysis
import com.example.aicodescreening.model.AnalysisResult
import com.example.aicodescreening.model.AnalysisSettings
import com.example.aicodescreening.model.AnalysisStatus
import com.example.aicodescreening.model.Complexity
import com.example.aicodescreening.model.Entry
import com.example.aicodescreening.model.Metrics
import com.example.aicodescreening.model.Question
import com.example.aicodescreening.model.RepositoryInfo as RepositorySummary
import com.example.aicodescreening.model.SkillAssessment
import com.example.aicodescreening.model.SkillStatus
import com.example.aicodescreening.model.Stage
import com.example.aicodescreening.model.StageState
import com.example.aicodescreening.repositoryanalysis.github.GitHubException
import com.example.aicodescreening.repositoryanalysis.github.GitHubFailure
import com.example.aicodescreening.repositoryanalysis.github.GitHubSource
import com.example.aicodescreening.repositoryanalysis.github.RepositorySnapshot
import com.example.aicodescreening.repositoryanalysis.github.SnapshotLimits
import com.example.aicodescreening.repositoryanalysis.skills.Rubric
import com.example.aicodescreening.repositoryanalysis.skills.Rubrics
import com.example.aicodescreening.repositoryanalysis.skills.SkillEvaluator
import java.time.Instant
import kotlin.math.roundToInt
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Ошибка анализа с кодом для понятного сообщения на экране «Новый анализ». */
class AnalysisFailure(val code: Code, message: String) : Exception(message) {
    enum class Code { NOT_ACCESSIBLE, EMPTY, NO_KOTLIN, TOO_LARGE, RATE_LIMITED, NETWORK }
}

/**
 * Анализ репозитория прямо на устройстве (этап 1, без своего сервера):
 * последний коммит → снимок кода на этом коммите → стек → матрица навыков по рубрике роли →
 * ключевые участки → вопросы. Промежуточное состояние отдаётся в [onUpdate] для экрана загрузки.
 */
class AnalysisEngine(
    private val github: GitHubSource,
    private val insights: CodeAnalysisClient = HeuristicOnlyClient,
    private val now: () -> Instant = Instant::now,
    private val limits: SnapshotLimits = SnapshotLimits(),
    private val maxHotspotCandidates: Int = 60
) {
    suspend fun analyze(
        owner: String,
        name: String,
        settings: AnalysisSettings,
        onUpdate: (Analysis) -> Unit
    ): Analysis {
        val startedAt = now()
        val heuristics = RepositoryHeuristics(settings.role, settings.level, settings.factors)
        var state = Analysis(
            id = "$owner/$name@${startedAt.toEpochMilli()}",
            status = AnalysisStatus.RUNNING,
            progress = 2,
            filesTotal = 0,
            filesProcessed = 0,
            elapsedSeconds = 0,
            repository = RepositorySummary(owner, name, "https://github.com/$owner/$name", null, null),
            role = settings.role,
            level = settings.level,
            stages = initialStages(),
            liveInsight = null,
            error = null,
            result = null,
            createdAt = startedAt.toString()
        )
        val lock = Mutex()
        suspend fun update(transform: (Analysis) -> Analysis) = lock.withLock {
            state = transform(state).copy(elapsedSeconds = now().epochSecond - startedAt.epochSecond)
            onUpdate(state)
        }
        update { it.withStage("clone", StageState.ACTIVE) }

        // 1. Фиксируем коммит и скачиваем снимок кода именно на нём (воспроизводимость отчёта).
        val info = github.call { repository(owner, name) }
        if (info.isPrivate) {
            throw AnalysisFailure(AnalysisFailure.Code.NOT_ACCESSIBLE, "Поддерживаются только публичные репозитории")
        }
        if (info.sizeKb == 0L) throw AnalysisFailure(AnalysisFailure.Code.EMPTY, "В репозитории нет кода для анализа")
        val branch = info.defaultBranch
        val sha = github.call { latestCommit(owner, name, branch) }
        update {
            it.copy(
                progress = 6,
                repository = it.repository.copy(
                    name = info.name,
                    branch = branch,
                    pushedAt = info.pushedAt?.toString(),
                    commitSha = sha
                )
            ).withStage("clone", StageState.ACTIVE, "Скачиваем коммит ${sha.take(7)} ветки $branch")
        }
        val snapshot = github.call {
            snapshot(owner, name, sha, limits) { bytes ->
                // Колбэк вызывается из потока загрузки; прогресс обновляется без блокировки состояния.
                val mb = bytes / (1024.0 * 1024.0)
                state = state.copy(progress = (6 + mb * 2).roundToInt().coerceIn(6, 20))
                onUpdate(state)
            }
        }
        val entries = snapshot.entries
        update {
            it.copy(progress = 22)
                .withStage("clone", StageState.DONE, "Снимок коммита ${sha.take(7)} получен")
                .withStage("structure", StageState.ACTIVE)
        }

        // 2. Структура и стек. MVP анализирует только Kotlin.
        val kotlinSources = snapshot.texts.filterKeys { RepositoryHeuristics.isCodeFile(it) }
        if (kotlinSources.isEmpty()) {
            throw AnalysisFailure(
                AnalysisFailure.Code.NO_KOTLIN,
                "В репозитории нет Kotlin-кода. MVP анализирует только Kotlin-проекты"
            )
        }
        val manifests = snapshot.texts.filterKeys {
            it.substringAfterLast('/').lowercase() in TechDetector.manifestNames && !RepositoryHeuristics.isIgnored(it)
        }
        val readme = if (settings.analyzeReadme) {
            snapshot.texts.entries.firstOrNull { (path, _) -> !path.contains('/') && path.lowercase().startsWith("readme") }
                ?.value?.take(20_000)
        } else {
            null
        }
        val technologies = if (settings.factors.technologies) TechDetector.detect(entries, manifests) else emptyList()
        update {
            it.copy(progress = 30, filesTotal = kotlinSources.size)
                .withStage("structure", StageState.DONE, structureNote(kotlinSources.size, snapshot.truncated))
                .withStage(
                    "code",
                    StageState.ACTIVE,
                    technologies.drop(1).takeIf { t -> t.isNotEmpty() }
                        ?.let { t -> "Проверяем ${t.take(2).joinToString(", ")} с учётом роли" }
                )
        }

        // 3. Матрица навыков по рубрике роли — по всем Kotlin-файлам снимка.
        val rubric = Rubrics.forRole(heuristics.profile)
        val skills = SkillEvaluator.evaluate(rubric, kotlinSources)

        // Метрики файлов — для поиска ключевых участков.
        val candidates = heuristics.selectCandidates(entries, maxHotspotCandidates)
            .filter { it.path in kotlinSources }
        val inspected = ArrayList<FileMetrics>()
        candidates.forEachIndexed { index, entry ->
            currentCoroutineContext().ensureActive()
            inspected += FileInspector.inspect(entry.path, requireNotNull(kotlinSources[entry.path]))
            val share = (index + 1).toDouble() / candidates.size
            if ((index + 1) % 5 == 0 || index == candidates.lastIndex) {
                val insight = if (index + 1 >= maxOf(3, candidates.size / 3)) liveInsight(skills) else null
                update { current ->
                    current.copy(
                        progress = (30 + 50 * share).roundToInt().coerceIn(30, 80),
                        filesProcessed = (kotlinSources.size * share).roundToInt().coerceAtMost(kotlinSources.size),
                        liveInsight = insight ?: current.liveInsight
                    )
                }
            }
        }

        // 4. Ключевые участки.
        update {
            it.copy(progress = 84, filesProcessed = kotlinSources.size)
                .withStage("code", StageState.DONE, "Навыков подтверждено: ${skills.count { s -> s.status == SkillStatus.CONFIRMED }} из ${skills.size}")
                .withStage("hotspots", StageState.ACTIVE)
        }
        val scored = inspected.mapNotNull { heuristics.score(it) }
        var hotspots = heuristics.buildHotspots(scored, if (settings.factors.roleHotspots) 12 else 6)
        update {
            it.copy(progress = 90)
                .withStage("hotspots", StageState.DONE, "Найдено участков: ${hotspots.size}")
                .withStage("questions", StageState.ACTIVE)
        }

        // 5. Вопросы: сначала по матрице навыков, затем по ключевым участкам.
        var questions = renumber(skillQuestions(skills, rubric) + heuristics.buildQuestions(hotspots))
        val overview = heuristics.overview(entries, technologies, hotspots, readme)
        var summary = overview.summary
        var levelFit = overview.levelFit
        var strengths = overview.strengths
        var weaknesses = overview.weaknesses
        var usedModel = false
        if (insights.isEnabled && hotspots.isNotEmpty()) {
            val enrichment = runCatching {
                insights.enrich(
                    InsightRequest("$owner/$name", settings.role, settings.level, technologies, readme, hotspots, summary)
                )
            }.getOrNull()
            if (enrichment != null) {
                usedModel = true
                enrichment.summary?.let { summary = it }
                enrichment.levelFit?.let { levelFit = it }
                if (enrichment.strengths.isNotEmpty()) strengths = enrichment.strengths
                if (enrichment.weaknesses.isNotEmpty()) weaknesses = enrichment.weaknesses
                // Вопросы по навыкам остаются: они привязаны к рубрике и строкам кода.
                if (enrichment.questions.isNotEmpty()) questions = renumber(skillQuestions(skills, rubric) + enrichment.questions)
                hotspots = hotspots.map { h -> enrichment.whyImportant[h.id]?.let { h.copy(whyImportant = it) } ?: h }
            }
        }

        val result = AnalysisResult(
            rubricVersion = rubric.version,
            skills = skills,
            summary = summary,
            levelFit = levelFit,
            strengths = strengths,
            weaknesses = weaknesses,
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
            entries = limitEntries(entries, hotspots.map { it.path }.toSet()),
            usedLanguageModel = usedModel
        )
        update {
            it.copy(status = AnalysisStatus.COMPLETED, progress = 100, result = result)
                .withStage("questions", StageState.DONE, "Подготовлено вопросов: ${questions.size}")
        }
        return state
    }

    /**
     * По одному вопросу на навык: для подтверждённых и спорных — по найденному коду,
     * для «Недостаточно данных» — общий вопрос рубрики, чтобы проверить навык устно.
     */
    private fun skillQuestions(skills: List<SkillAssessment>, rubric: Rubric): List<Question> =
        skills.mapNotNull { skill ->
            val evidence = skill.evidence.firstOrNull()
            val text = evidence?.question ?: SkillEvaluator.fallbackQuestion(rubric, skill.id) ?: return@mapNotNull null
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

    private fun structureNote(kotlinFiles: Int, truncated: Boolean): String =
        if (truncated) {
            "Kotlin-файлов: $kotlinFiles (часть файлов пропущена из-за лимита размера)"
        } else {
            "Kotlin-файлов: $kotlinFiles; определены модули и зависимости"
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
                "Репозиторий слишком большой для анализа на телефоне (${limits.maxDownloadBytes / 1024 / 1024} МБ)"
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

    /** Дерево проекта ограничено 3000 записями; ключевые файлы и их папки остаются всегда. */
    private fun limitEntries(entries: List<Entry>, keyPaths: Set<String>): List<Entry> {
        val visible = entries.filterNot { RepositoryHeuristics.isIgnored(it.path) }
        if (visible.size <= 3000) return visible
        val keyDirs = keyPaths.flatMap { path ->
            val parts = path.split('/')
            (1 until parts.size).map { parts.take(it).joinToString("/") }
        }.toSet()
        val (must, rest) = visible.partition { it.path in keyPaths || it.path in keyDirs }
        return (must + rest.sortedBy { it.path.count { c -> c == '/' } }.take(3000 - must.size)).sortedBy { it.path }
    }

    private fun initialStages() = listOf(
        Stage("clone", "Снимок коммита", "Зафиксируем коммит и скачаем код", StageState.PENDING),
        Stage("structure", "Анализ структуры", "Определим модули, зависимости и стек", StageState.PENDING),
        Stage("code", "Матрица навыков", "Сверим код с рубрикой роли", StageState.PENDING),
        Stage("hotspots", "Поиск ключевых участков", "Сопоставим сложность и влияние", StageState.PENDING),
        Stage("questions", "Формирование вопросов", "Создадим сценарий технического интервью", StageState.PENDING)
    )

    private fun Analysis.withStage(key: String, state: StageState, description: String? = null): Analysis =
        copy(stages = stages.map { if (it.key == key) it.copy(state = state, description = description ?: it.description) else it })
}
