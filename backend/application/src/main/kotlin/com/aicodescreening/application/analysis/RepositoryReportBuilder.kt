package com.aicodescreening.application.analysis

import kotlinx.serialization.json.Json
import kotlinx.coroutines.withTimeoutOrNull

class RepositoryReportBuilder(
    private val blobs: RepositoryBlobSource,
    private val ai: AiAnalysisGateway? = null
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun build(
        job: ClaimedAnalysisJob,
        revision: RepositoryRevision,
        tree: RepositoryTree,
        blobSource: RepositoryBlobSource = blobs
    ): BuiltAnalysisReport {
        val settings = json.decodeFromString<ReportSettings>(job.settingsJson)
        val options = settings.options
        val warnings = mutableListOf<String>()
        if (tree.truncated) warnings += "Дерево репозитория усечено."
        val candidates = if (options.analyzeTechnologies || options.analyzeKeyPlaces || options.analyzeAiSignals) {
            tree.entries.filter { isCandidate(it, options.analyzeReadme) }
                .sortedWith(compareBy<RepositoryTreeEntry> { !isManifest(it.path) }.thenBy { it.path })
        } else {
            emptyList()
        }
        val sources = mutableListOf<IndexedSource>()
        val inspected = mutableListOf<InspectedFile>()
        withTimeoutOrNull(180_000) {
            for (entry in candidates.take(16)) {
                try {
                    val bytes = blobSource.fetchBlob(job.repositoryUrl, entry.objectSha)
                    sources += IndexedSource(entry, decodeSnapshotText(bytes).lines())
                    inspected += InspectedFile(checkNotNull(entry.fileId), bytes)
                } catch (_: AnalysisFileException) {
                    continue
                } catch (error: RepositoryFetchException) {
                    if (error.code == "GITHUB_ACCESS_REVOKED") throw error
                    if (error.code == "GITHUB_ACCESS_LIMITED") break
                }
            }
        }
        val incomplete = sources.size < candidates.size
        if (incomplete) {
            warnings += "Прочитано ${sources.size} из ${candidates.size} подходящих файлов."
        } else if (candidates.isEmpty() && tree.entries.isNotEmpty() &&
            (options.analyzeTechnologies || options.analyzeKeyPlaces || options.analyzeAiSignals)
        ) {
            warnings += "В снимке нет поддерживаемых файлов для выбранных факторов."
        }
        val technologies = if (options.analyzeTechnologies) detectTechnologies(sources) else emptyList()
        val ranked = if (options.analyzeKeyPlaces) keyPlaces(sources, settings.roleProfile) else emptyList()
        val places = ranked.map { place ->
            place.copy(relatedKeyPlaceIds = ranked.asSequence()
                .filter { it.id != place.id && it.topic == place.topic }
                .take(3).map { it.id }.toList())
        }
        val questions = enrich(places.map { question(it, settings.level) }, settings, warnings)
        val signals = if (options.analyzeAiSignals) repeatedComments(sources) else emptyList()
        val files = tree.entries.count { it.kind == "blob" }
        val summary = buildString {
            append("В снимке найдено файлов: $files. Изучено текстовых файлов: ${sources.size}.")
            if (technologies.isNotEmpty()) {
                append(" Обнаружены технологии: ${technologies.joinToString { it.name }}.")
            }
        }
        val report = AnalysisReport(
            commitSha = revision.commitSha,
            branch = revision.branch,
            rubricVersion = "1",
            summary = summary,
            fileCount = files,
            inspectedFileCount = sources.size,
            technologies = technologies,
            keyPlaces = places,
            questions = questions.items,
            aiSignals = signals,
            components = mapOf(
                "structure" to component(options.analyzeStructure, tree.truncated, tree.entries.isNotEmpty()),
                "technologies" to component(options.analyzeTechnologies, incomplete, technologies.isNotEmpty()),
                "keyPlaces" to component(options.analyzeKeyPlaces, incomplete, places.isNotEmpty()),
                "questions" to component(options.analyzeKeyPlaces, incomplete, questions.items.isNotEmpty()),
                "aiSignals" to component(options.analyzeAiSignals, incomplete, signals.isNotEmpty()),
                "aiEnrichment" to questions.state
            ),
            warnings = warnings
        )
        return BuiltAnalysisReport(report, inspected)
    }

    private data class Questions(val items: List<InterviewQuestion>, val state: String)

    private suspend fun enrich(
        questions: List<InterviewQuestion>,
        settings: ReportSettings,
        warnings: MutableList<String>
    ): Questions {
        if (!settings.aiConsent.granted || settings.aiConsent.noticeVersion != "1") {
            return Questions(questions, "DISABLED")
        }
        if (questions.isEmpty()) return Questions(questions, "EMPTY")
        if (ai == null) {
            warnings += "AI_NOT_CONFIGURED: вопросы подготовлены по правилам анализа."
            return Questions(questions, "UNAVAILABLE")
        }
        val topics = questions.take(6).mapIndexed { index, question -> AiQuestionTopic(index + 1, question.topic) }
        for (attempt in 1..2) {
            try {
                val drafts = ai.questions(topics, settings.level).sortedBy { it.number }
                if (drafts.map { it.number } != topics.map { it.number } ||
                    drafts.any { it.text.length !in 10..500 || it.text.any(Char::isISOControl) } ||
                    drafts.map { it.text.trim().lowercase() }.distinct().size != drafts.size
                ) {
                    throw AiAnalysisException("AI_INVALID_RESPONSE")
                }
                val byNumber = drafts.associateBy { it.number }
                return Questions(
                    questions.mapIndexed { index, question ->
                        val draft = byNumber[index + 1] ?: return@mapIndexed question
                        question.copy(text = "${question.evidence.path}:${question.evidence.fromLine}. ${draft.text.trim()}")
                    },
                    "READY"
                )
            } catch (error: AiAnalysisException) {
                if (error.code == "AI_INVALID_RESPONSE" && attempt == 1) continue
                warnings += "${error.code}: вопросы подготовлены по правилам анализа."
                return Questions(questions, "UNAVAILABLE")
            }
        }
        error("Исчерпан цикл попыток AI")
    }

    private fun component(enabled: Boolean, incomplete: Boolean, hasResults: Boolean): String =
        when {
            !enabled -> "DISABLED"
            incomplete && !hasResults -> "UNAVAILABLE"
            incomplete -> "PARTIAL"
            !hasResults -> "EMPTY"
            else -> "READY"
        }

    private fun isCandidate(entry: RepositoryTreeEntry, readme: Boolean): Boolean {
        if (entry.kind != "blob" || entry.mode !in setOf("100644", "100755") ||
            entry.sizeBytes == null || entry.sizeBytes > MAX_TEXT_FILE_BYTES
        ) return false
        val path = entry.path.lowercase()
        if (isExcludedRepositoryPath(path)) return false
        val name = path.substringAfterLast('/')
        if (name.startsWith("readme")) return readme
        if (name.startsWith('.')) return false
        return isManifest(path) || name.substringAfterLast('.', "") in sourceExtensions
    }

    private fun isManifest(path: String): Boolean =
        path.substringAfterLast('/').lowercase() in manifests

    private fun detectTechnologies(sources: List<IndexedSource>): List<TechnologyEvidence> {
        return technologyRules.mapNotNull { (name, pattern) ->
            sources.firstNotNullOfOrNull { source ->
                val line = source.lines.indexOfFirst { pattern.containsMatchIn(it) }
                if (line < 0) null else TechnologyEvidence(name, source.evidence(line, line))
            }
        }
    }

    private fun keyPlaces(sources: List<IndexedSource>, role: String): List<KeyPlace> {
        val preferred = when (role.uppercase()) {
            "ANDROID" -> setOf("UI", "ASYNC", "STATE")
            "FRONTEND" -> setOf("UI", "STATE", "API")
            "BACKEND" -> setOf("API", "DATA", "ASYNC")
            else -> emptySet()
        }
        return sources.flatMap { source ->
            placeRules.mapNotNull { rule ->
                val line = source.lines.indexOfFirst { rule.pattern.containsMatchIn(it) }
                if (line < 0) return@mapNotNull null
                val end = (line + 4).coerceAtMost(source.lines.lastIndex)
                val snippet = source.lines.subList(line, end + 1)
                val declaration = snippet.any { declarationPattern.containsMatchIn(it) }
                val boundaries = placeRules.count { candidate ->
                    snippet.any { candidate.pattern.containsMatchIn(it) }
                }
                val branchCount = snippet.count { branchPattern.containsMatchIn(it) }
                val score = (if (rule.topic in preferred) 40 else if (preferred.isNotEmpty()) 20 else 0) +
                    (if (declaration) 20 else 10) + (if (rule.topic == "UI") 10 else 20) +
                    (if (boundaries >= 2 || branchCount > 0) 20 else 10)
                KeyPlace(
                    id = "${source.entry.fileId}:${line + 1}:${rule.id}",
                    title = rule.title,
                    topic = rule.topic,
                    ruleId = rule.id,
                    relevanceScore = score,
                    complexity = if (branchCount >= 2 || boundaries >= 2) "MEDIUM" else "LOW",
                    evidence = source.evidence(line, end)
                )
            }
        }.sortedByDescending { it.relevanceScore }
            .groupBy { it.evidence.fileId }
            .values.flatMap { places ->
                val selected = mutableListOf<KeyPlace>()
                for (place in places) {
                    if (selected.none {
                            it.evidence.toLine >= place.evidence.fromLine &&
                                place.evidence.toLine >= it.evidence.fromLine
                        }
                    ) selected += place
                }
                selected
            }.sortedByDescending { it.relevanceScore }.take(12)
    }

    private fun question(place: KeyPlace, level: String): InterviewQuestion {
        val context = "${place.evidence.path}:${place.evidence.fromLine}"
        val topicQuestion = when (place.topic) {
            "UI" -> "Как фрагмент определяет структуру интерфейса и за что отвечает?"
            "STATE" -> "Как здесь обновляется состояние и кто получает обновление?"
            "API" -> "Как обрабатываются входные данные и ошибки на этой границе?"
            "DATA" -> "Как здесь читаются или изменяются данные и что гарантирует согласованность?"
            else -> "Когда эта операция начинается и как она завершается или отменяется?"
        }
        val followUp = when (level) {
            "JUNIOR" -> ""
            "SENIOR" -> " Какие ограничения появятся при росте нагрузки и как их проверить?"
            else -> " Какой тест подтвердит поведение при ошибке?"
        }
        return InterviewQuestion(
            "${place.id}:question", "$context. $topicQuestion$followUp",
            place.topic, place.id, place.evidence,
            when {
                isManifest(place.evidence.path) -> "MANIFEST"
                place.evidence.path.substringAfterLast('/').startsWith("readme", ignoreCase = true) -> "README"
                else -> "CODE"
            }
        )
    }

    private fun repeatedComments(sources: List<IndexedSource>): List<AiSignal> {
        return sources.mapNotNull { source ->
            val repeated = source.lines.withIndex()
                .filter { it.value.trim().startsWith("//") && it.value.trim().length >= 35 }
                .groupBy { it.value.trim() }.values.firstOrNull { it.size >= 3 } ?: return@mapNotNull null
            val first = repeated.first().index
            AiSignal(
                observation = "Одинаковый длинный комментарий встречается ${repeated.size} раз в файле.",
                alternativeExplanation = "Повтор мог появиться из шаблона команды или при копировании. Авторство по нему не определяется.",
                evidence = source.evidence(first, first)
            )
        }.take(8)
    }

    private data class IndexedSource(val entry: RepositoryTreeEntry, val lines: List<String>) {
        fun evidence(start: Int, end: Int) = SourceEvidence(
            fileId = checkNotNull(entry.fileId).toString(),
            path = entry.path,
            fromLine = start + 1,
            toLine = end + 1,
            lines = lines.subList(start, end + 1).toList()
        )
    }

    private data class PlaceRule(val id: String, val topic: String, val title: String, val pattern: Regex)

    private companion object {
        val manifests = setOf("package.json", "build.gradle", "build.gradle.kts", "libs.versions.toml", "pom.xml", "cargo.toml", "go.mod", "pyproject.toml", "requirements.txt")
        val sourceExtensions = setOf("kt", "kts", "java", "js", "ts", "jsx", "tsx", "html", "css", "py", "go", "rs", "sql", "vue")
        val technologyRules = listOf(
            "Ktor" to Regex("io\\.ktor"),
            "Jetpack Compose" to Regex("androidx\\.compose|org\\.jetbrains\\.kotlin\\.plugin\\.compose"),
            "Kotlin" to Regex("org\\.jetbrains\\.kotlin|^\\s*import kotlin\\."),
            "React" to Regex("[\"']react[\"']"),
            "Next.js" to Regex("[\"']next[\"']|from [\"']next/"),
            "PostgreSQL" to Regex("org\\.postgresql|jdbc:postgresql"),
            "HTML" to Regex("<!doctype html|<html(?:\\s|>)", RegexOption.IGNORE_CASE)
        )
        val declarationPattern = Regex("\\b(fun|function|class|const|val|def)\\b")
        val branchPattern = Regex("\\b(if|when|catch|else|switch)\\b")
        val placeRules = listOf(
            PlaceRule("UI-01", "UI", "Структура интерфейса", Regex("@Composable|<(html|main|form|section|nav)(?:\\s|>)", RegexOption.IGNORE_CASE)),
            PlaceRule("STATE-01", "STATE", "Обновление состояния", Regex("\\b(useState|useReducer|MutableStateFlow|mutableStateOf|rememberSaveable)\\b")),
            PlaceRule("API-01", "API", "Граница API", Regex("routing\\s*\\{|\\b(fetch|axios)\\s*\\(|\\b(post|get|put|delete)\\s*\\(\\s*[\"']/")),
            PlaceRule("DATA-01", "DATA", "Доступ к данным", Regex("transaction\\s*\\(|\\bSELECT\\s+.+\\s+FROM\\s+|\\b(RoomDatabase|EntityManager)\\b")),
            PlaceRule("ASYNC-01", "ASYNC", "Асинхронная операция", Regex("\\b(suspend fun|async function|coroutineScope|launch|await)\\b"))
        )
    }
}
