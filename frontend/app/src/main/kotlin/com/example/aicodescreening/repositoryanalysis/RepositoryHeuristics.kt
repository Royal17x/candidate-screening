package com.example.aicodescreening.repositoryanalysis

import com.example.aicodescreening.model.AnalysisFactors
import com.example.aicodescreening.model.Complexity
import com.example.aicodescreening.model.Entry
import com.example.aicodescreening.model.Hotspot
import com.example.aicodescreening.model.Level
import com.example.aicodescreening.model.Question
import com.example.aicodescreening.model.Signal
import com.example.aicodescreening.model.Tone
import kotlin.math.roundToInt

/** Эвристический анализ репозитория без внешних сервисов. */
internal class RepositoryHeuristics(
    private val role: String,
    private val level: Level,
    private val factors: AnalysisFactors
) {
    val profile: RoleProfile = RoleProfile.from(role)

    companion object {
        private val ignoredSegments = setOf(
            "node_modules", "dist", "build", "out", "target", "vendor", ".next", ".nuxt", ".gradle",
            ".idea", "coverage", "__pycache__", ".venv", "venv", "pods", "generated", "third_party"
        )
        private val layerNames = setOf(
            "domain", "data", "ui", "presentation", "features", "feature", "core", "shared", "services",
            "service", "controllers", "repositories", "repository", "usecases", "infrastructure",
            "application", "components", "hooks", "store", "api", "modules", "lib", "utils", "di"
        )

        fun extension(path: String): String {
            val name = path.substringAfterLast('/')
            if (name.equals("dockerfile", ignoreCase = true)) return "dockerfile"
            return name.substringAfterLast('.', "").lowercase()
        }

        fun isIgnored(path: String): Boolean {
            val segments = path.lowercase().split('/')
            return segments.any { it in ignoredSegments } ||
                path.endsWith(".min.js") ||
                path.contains(".lock") ||
                path.endsWith("-lock.json")
        }

        /** MVP анализирует только исходники Kotlin (*.kt); скрипты сборки *.kts учитываются как манифесты. */
        fun isCodeFile(path: String): Boolean =
            !isIgnored(path) && extension(path) == "kt"

        fun isTestFile(path: String): Boolean {
            val lower = path.lowercase()
            return lower.contains("/test/") || lower.contains("/tests/") || lower.contains("__tests__") ||
                lower.startsWith("test/") || lower.startsWith("tests/") ||
                Regex("[._-](test|spec)\\.[a-z]+$").containsMatchIn(lower) ||
                Regex("test[s]?\\.(kt|java|py|go)$").containsMatchIn(lower.substringAfterLast('/')) ||
                lower.substringAfterLast('/').startsWith("test_")
        }

        fun languageName(path: String): String = when (extension(path)) {
            "kt", "kts" -> "Kotlin"
            "java" -> "Java"
            "ts", "tsx" -> "TypeScript"
            "js", "jsx", "mjs" -> "JavaScript"
            "py" -> "Python"
            "go" -> "Go"
            "rs" -> "Rust"
            "swift" -> "Swift"
            "dart" -> "Dart"
            "cs" -> "C#"
            "rb" -> "Ruby"
            "php" -> "PHP"
            "vue" -> "Vue"
            "sql" -> "SQL"
            "sh" -> "Shell"
            "c", "h" -> "C"
            "cpp", "cc", "hpp" -> "C++"
            else -> extension(path).uppercase()
        }
    }

    /** Выбирает из снимка файлы, для которых нужно посчитать сложность и найти ключевые участки. */
    fun selectCandidates(entries: List<Entry>, limit: Int): List<Entry> {
        return entries
            .filter { !it.isDirectory && isCodeFile(it.path) && it.size in 200..200_000 }
            .filterNot { isTestFile(it.path) }
            .sortedByDescending { pathScore(it) }
            .take(limit)
    }

    private fun pathScore(entry: Entry): Double {
        val lower = entry.path.lowercase()
        var score = 0.0
        score += profile.pathHints.count { lower.contains(it) } * 1.5
        for (topic in Topics.all) {
            if (topic.pathHints.any { lower.contains(it) }) score += 2 * profile.topicWeight(topic.key)
        }
        // Средний размер файла интереснее крошечного или огромного.
        val kb = entry.size / 1024.0
        score += when {
            kb < 1 -> 0.0
            kb < 3 -> 1.0
            kb < 25 -> 2.0
            else -> 0.5
        }
        if (lower.contains("config") || lower.endsWith(".d.ts") || lower.contains("constants")) score -= 2
        if (lower.count { it == '/' } > 6) score -= 1
        return score
    }

    data class ScoredFile(
        val metrics: FileMetrics,
        val topic: Topic,
        val relevance: Int,
        val complexity: Complexity,
        val score: Double
    )

    fun score(metrics: FileMetrics): ScoredFile? {
        val ranked = metrics.topicHits.entries
            .mapNotNull { (key, hits) -> Topics.byKey(key)?.let { it to hits * profile.topicWeight(key) } }
            .sortedByDescending { it.second }
        val (topic, weightedHits) = ranked.firstOrNull() ?: return null
        if (weightedHits < 2.0) return null

        val complexityScore = metrics.maxNesting * 2.0 +
            metrics.branches / 4.0 +
            metrics.codeLines / 40.0 +
            ranked.size
        val complexity = when {
            complexityScore >= 22 -> Complexity.HIGH
            complexityScore >= 11 -> Complexity.MEDIUM
            else -> Complexity.LOW
        }

        val extensionMatch = 1.0
        val pathMatch = minOf(1.0, profile.pathHints.count { metrics.path.lowercase().contains(it) } / 2.0)
        val topicMatch = profile.topicWeight(topic.key)
        val hitsFactor = minOf(1.0, weightedHits / 12.0)
        val relevance = (45 + 20 * extensionMatch + 10 * pathMatch + 12 * topicMatch + 12 * hitsFactor)
            .roundToInt()
            .coerceIn(40, 99)

        val score = relevance + complexityScore + (if (complexity == Complexity.HIGH) 10 else 0)
        return ScoredFile(metrics, topic, relevance, complexity, score)
    }

    fun buildHotspots(scored: List<ScoredFile>, max: Int): List<Hotspot> {
        val usedTopics = HashMap<String, Int>()
        val ordered = scored.sortedByDescending { it.score }
        val picked = ArrayList<ScoredFile>()
        for (file in ordered) {
            if (picked.size >= max) break
            val count = usedTopics[file.topic.key] ?: 0
            if (count >= 2 && ordered.size > max) continue
            usedTopics[file.topic.key] = count + 1
            picked += file
        }
        return picked.mapIndexed { index, file ->
            val (start, code) = FileInspector.codeWindow(file.metrics, file.topic)
            val fileName = file.metrics.path.substringAfterLast('/')
            Hotspot(
                id = "h${index + 1}",
                title = titleFor(file.topic, fileName),
                path = file.metrics.path,
                description = file.topic.description,
                whyImportant = file.topic.whyImportant,
                complexity = file.complexity,
                roleRelevance = file.relevance,
                language = languageName(file.metrics.path),
                startLine = start,
                endLine = start + code.size - 1,
                code = code,
                topics = (
                    listOf(file.topic.title) + file.metrics.topicHits.entries
                        .sortedByDescending { it.value }
                        .mapNotNull { Topics.byKey(it.key)?.title }
                    ).distinct().take(3)
            )
        }.sortedByDescending { it.roleRelevance }
            .mapIndexed { index, hotspot -> hotspot.copy(id = "h${index + 1}") }
    }

    private fun titleFor(topic: Topic, fileName: String): String {
        val base = fileName.substringBeforeLast('.')
        return when (topic.key) {
            "caching" -> if (base.contains("query", true) || base.contains("catalog", true)) "Кэширование каталога" else topic.title
            "architecture" -> if (base.contains("layout", true)) "Корневой layout" else topic.title
            else -> topic.title
        }
    }

    fun buildQuestions(hotspots: List<Hotspot>, maxQuestions: Int = 24): List<Question> {
        val questions = ArrayList<Question>()
        val levels = when (level) {
            Level.JUNIOR -> listOf(Level.JUNIOR, Level.MIDDLE)
            Level.MIDDLE -> listOf(Level.MIDDLE, Level.JUNIOR, Level.SENIOR)
            Level.SENIOR -> listOf(Level.SENIOR, Level.MIDDLE)
        }
        val usedTexts = HashSet<String>()
        // Первый проход — по одному вопросу на участок, второй и третий — дополнительные.
        for (round in 0 until 3) {
            for (hotspot in hotspots) {
                if (questions.size >= maxQuestions) break
                val mainTopicTitle = hotspot.topics.firstOrNull()
                val topic = Topics.all.firstOrNull { it.title == mainTopicTitle }
                    ?: Topics.all.firstOrNull { it.description == hotspot.description }
                    ?: continue
                val templates = levels.flatMap { topic.questions[it].orEmpty() }
                val template = templates.getOrNull(round) ?: continue
                val fileName = hotspot.fileName
                val symbol = FileInspector.primarySymbol(hotspot.code, fileName)
                val text = template
                    .replace("{file}", fileName)
                    .replace("{symbol}", symbol)
                if (!usedTexts.add(text)) continue
                val questionNumber = questions.size + 1
                questions += Question(
                    id = "q$questionNumber",
                    number = questionNumber,
                    text = text,
                    category = topic.category,
                    file = fileName,
                    hotspotId = hotspot.id
                )
            }
        }
        return questions
    }

    data class Overview(
        val summary: String,
        val levelFit: String,
        val strengths: List<String>,
        val weaknesses: List<String>,
        val signals: List<Signal>
    )

    fun overview(
        entries: List<Entry>,
        technologies: List<String>,
        hotspots: List<Hotspot>,
        readme: String?
    ): Overview {
        val files = entries.filter { !it.isDirectory }
        val codeFiles = files.filter { isCodeFile(it.path) }
        val testFiles = codeFiles.filter { isTestFile(it.path) }
        val testRatio = if (codeFiles.isEmpty()) 0.0 else testFiles.size.toDouble() / codeFiles.size
        val directories = entries.filter { it.isDirectory }.map { it.path.substringAfterLast('/').lowercase() }.toSet()
        val layers = directories.count { it in layerNames }
        val hasCi = files.any { it.path.startsWith(".github/workflows/") || it.path.endsWith(".gitlab-ci.yml") }
        val hasDocker = files.any { extension(it.path) == "dockerfile" || it.path.contains("docker-compose") }
        // Kotlin — статически типизированный язык, проект всегда получает этот балл зрелости.
        val typed = true
        val hasReadme = readme != null && readme.length > 200

        val strengths = ArrayList<String>()
        val weaknesses = ArrayList<String>()
        val signals = ArrayList<Signal>()

        val architectureStrong = layers >= 3
        if (factors.structure) {
            if (architectureStrong) {
                strengths += "модульная структура с понятными слоями"
                signals += Signal("Архитектура: сильная", Tone.POSITIVE)
            } else if (layers >= 1) {
                signals += Signal("Архитектура: базовая", Tone.NEUTRAL)
            } else {
                weaknesses += "нет явного разделения на слои"
                signals += Signal("Архитектура: слабая", Tone.WARNING)
            }
        }

        when {
            testFiles.isEmpty() -> {
                weaknesses += "нет автотестов"
                signals += Signal("Тесты: нет", Tone.WARNING)
            }
            testRatio < 0.15 -> {
                weaknesses += "тестами покрыта небольшая часть кода"
                signals += Signal("Тесты: средне", Tone.WARNING)
            }
            else -> {
                strengths += "заметная доля автотестов"
                signals += Signal("Тесты: хорошо", Tone.POSITIVE)
            }
        }
        if (hasCi) strengths += "настроен CI" else if (level != Level.JUNIOR) weaknesses += "нет CI"
        if (hasDocker) strengths += "есть контейнеризация"
        if (!hasReadme) weaknesses += "README не описывает проект"

        // Оценка зрелости проекта относительно ожиданий уровня.
        var maturity = 0
        if (architectureStrong) maturity += 2 else if (layers >= 1) maturity += 1
        if (testFiles.isNotEmpty()) maturity += 1
        if (testRatio >= 0.15) maturity += 1
        if (typed) maturity += 1
        if (hasCi) maturity += 1
        if (hasReadme) maturity += 1
        if (hotspots.count { it.complexity == Complexity.HIGH } >= 2) maturity += 1
        if (codeFiles.size >= 40) maturity += 1
        val expected = when (level) {
            Level.JUNIOR -> 3
            Level.MIDDLE -> 5
            Level.SENIOR -> 7
        }
        val fit = when {
            maturity >= expected -> "высокое"
            maturity >= expected - 2 -> "частичное"
            else -> "низкое"
        }
        val levelFit = "Соответствие уровню ${level.title}: $fit"
        signals.add(
            0,
            Signal(
                "${level.title}: $fit",
                when (fit) {
                    "высокое" -> Tone.POSITIVE
                    "частичное" -> Tone.NEUTRAL
                    else -> Tone.WARNING
                }
            )
        )

        val first = buildString {
            if (strengths.isNotEmpty()) {
                append(strengths.take(2).joinToString(" и ").replaceFirstChar { it.uppercase() })
                append(". ")
            }
            if (weaknesses.isNotEmpty()) {
                append("Слабые места: ")
                append(weaknesses.take(2).joinToString(", "))
                append(". ")
            }
        }
        val focus = hotspots
            .take(3)
            .map { it.title.replaceFirstChar { c -> c.lowercase() } }
            .distinct()
        val second = if (focus.isEmpty()) {
            "Ключевых участков для интервью найдено немного — стоит обсудить общий подход кандидата."
        } else {
            "На интервью стоит проверить: ${focus.joinToString(", ")}."
        }
        return Overview(
            summary = (first + second).trim(),
            levelFit = levelFit,
            strengths = strengths,
            weaknesses = weaknesses,
            signals = signals.take(4)
        )
    }
}
