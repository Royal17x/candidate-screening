package com.example.aicodescreening.repositoryanalysis

import com.example.aicodescreening.model.AnalysisFactors
import com.example.aicodescreening.model.Complexity
import com.example.aicodescreening.model.Hotspot
import com.example.aicodescreening.model.Level
import com.example.aicodescreening.model.Question
import com.example.aicodescreening.model.SourceLanguage
import com.example.aicodescreening.model.Signal
import com.example.aicodescreening.model.SkillAssessment
import com.example.aicodescreening.model.SkillStatus
import com.example.aicodescreening.model.Tone
import com.example.aicodescreening.repositoryanalysis.skills.CodeQualityRubric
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
        private val nativeInterfaceTopics = setOf("compose", "mobile_ui", "desktop_ui")
        private val webInterfaceExtensions = setOf("tsx", "jsx", "html", "css", "vue", "svelte")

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

        fun isCodeFile(path: String): Boolean =
            !isIgnored(path) && !path.endsWith(".d.ts", ignoreCase = true) && SourceLanguage.forPath(path) != null

        private val testDirectory = Regex(
            """(?:^|/)(?:test|tests|__tests__|commonTest|jvmTest|jsTest|wasmJsTest|nativeTest|iosTest|androidTest|androidUnitTest|androidInstrumentedTest|integrationTest)/""",
            RegexOption.IGNORE_CASE
        )
        private val namedTest = Regex("""[._-](test|spec)\.[a-z]+$|tests?\.(kt|java|py|go|cs|swift|dart|php|rb)$""")

        fun isTestFile(path: String): Boolean {
            val name = path.substringAfterLast('/').lowercase()
            return testDirectory.containsMatchIn(path) || namedTest.containsMatchIn(name) || name.startsWith("test_")
        }

        fun languageName(path: String): String =
            SourceLanguage.forPath(path)?.title ?: extension(path).uppercase()
    }

    data class ScoredFile(
        val metrics: FileMetrics,
        val topic: Topic,
        val relevance: Int,
        val complexity: Complexity,
        val score: Double
    )

    fun score(metrics: FileMetrics): ScoredFile? {
        if (!profile.includesPath(metrics.path)) return null
        val isInterfaceFile = extension(metrics.path) in webInterfaceExtensions ||
            metrics.topicHits.keys.any { it in nativeInterfaceTopics }
        if (profile.key == "backend" && isInterfaceFile) return null

        val ranked = metrics.topicHits.entries
            .filter { (key, _) -> isRoleTopic(key) }
            .mapNotNull { (key, hits) -> Topics.byKey(key)?.let { it to hits * profile.topicWeights.getValue(key) } }
            .sortedByDescending { it.second }
        val (topic, weightedHits) = ranked.firstOrNull() ?: return null
        if (weightedHits < 0.9) return null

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
        val topicMatch = profile.topicWeights.getValue(topic.key)
        val hitsFactor = minOf(1.0, weightedHits / 12.0)
        val relevance = (45 + 20 * extensionMatch + 10 * pathMatch + 12 * topicMatch + 12 * hitsFactor)
            .roundToInt()
            .coerceIn(40, 99)

        val score = relevance + complexityScore + (if (complexity == Complexity.HIGH) 10 else 0)
        return ScoredFile(metrics, topic, relevance, complexity, score)
    }

    fun buildHotspots(scored: List<ScoredFile>, sources: Map<String, String>, max: Int): List<Hotspot> {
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
            val (start, code) = FileInspector.codeWindow(sources.getValue(file.metrics.path), file.topic)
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
                        .filter { isRoleTopic(it.key) }
                        .mapNotNull { Topics.byKey(it.key)?.title }
                    ).distinct().take(3)
            )
        }.sortedByDescending { it.roleRelevance }
            .mapIndexed { index, hotspot -> hotspot.copy(id = "h${index + 1}") }
    }

    private fun isRoleTopic(key: String): Boolean =
        key in profile.topicWeights && (factors.structure || key != "architecture")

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

    fun overview(skills: List<SkillAssessment>, hotspots: List<Hotspot>): Overview {
        val qualitySkills = CodeQualityRubric.skills.map { rule -> skills.first { it.id == rule.id } }
        val confirmed = qualitySkills.count { it.status == SkillStatus.CONFIRMED }
        val found = qualitySkills.count { it.status != SkillStatus.INSUFFICIENT }
        val requiredConfirmed = when (level) {
            Level.JUNIOR -> 0
            Level.MIDDLE -> 2
            Level.SENIOR -> 3
        }
        val (fit, fitTone) = when {
            found == 0 -> "недостаточно данных" to Tone.NEUTRAL
            found == qualitySkills.size && confirmed >= requiredConfirmed -> "высокое" to Tone.POSITIVE
            else -> "частичное" to Tone.NEUTRAL
        }
        val levelFit = "Соответствие уровню ${level.title}: $fit"
        val signals = listOf(Signal("${level.title}: $fit", fitTone)) + qualitySkills.map { skill ->
            val tone = when (skill.status) {
                SkillStatus.CONFIRMED -> Tone.POSITIVE
                SkillStatus.DISCUSS, SkillStatus.INSUFFICIENT -> Tone.NEUTRAL
            }
            Signal("${skill.title}: ${skill.status.title.lowercase()}", tone)
        }
        val strengths = qualitySkills.filter { it.status == SkillStatus.CONFIRMED }.map { skill ->
            "${skill.title} — ${skill.evidence.joinToString(", ") { it.criterion.lowercase() }}"
        }
        val weaknesses = qualitySkills.filter { it.status != SkillStatus.CONFIRMED }.map { skill ->
            "${skill.title} — ${skill.status.title.lowercase()}. ${skill.reason}"
        }
        val qualitySummary = when (found) {
            0 -> "В прочитанном коде недостаточно сведений об архитектуре, обработке ошибок и тестах."
            else -> "Найдены признаки по $found из ${qualitySkills.size} направлений: архитектура, обработка ошибок и тесты."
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
            summary = "$qualitySummary $second",
            levelFit = levelFit,
            strengths = strengths,
            weaknesses = weaknesses,
            signals = signals
        )
    }
}
