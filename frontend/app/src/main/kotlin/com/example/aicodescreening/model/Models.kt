package com.example.aicodescreening.model

import java.net.URLEncoder
import kotlinx.serialization.Serializable

@Serializable
enum class Level(val title: String) { JUNIOR("Junior"), MIDDLE("Middle"), SENIOR("Senior") }

@Serializable
enum class AnalysisStatus { QUEUED, RUNNING, COMPLETED, FAILED, CANCELLED }

@Serializable
enum class StageState { DONE, ACTIVE, PENDING }

@Serializable
enum class Tone { POSITIVE, WARNING, NEUTRAL }

@Serializable
enum class Complexity(val title: String) { HIGH("Высокая"), MEDIUM("Средняя"), LOW("Низкая") }

@Serializable
data class AnalysisFactors(
    val structure: Boolean = true,
    val technologies: Boolean = true,
    val roleHotspots: Boolean = true
)

/** Названия направлений в форме анализа и в сохранённых настройках. */
object Roles {
    const val FULL_STACK = "Full-stack-разработчик"
    const val BACKEND = "Backend-разработчик"
    const val FRONTEND = "Frontend-разработчик"
    // Эти названия ещё встречаются в сохранённых отчётах.
    const val DESKTOP = "Разработчик десктопных приложений"
    const val MOBILE = "Мобильный разработчик"
    val all = listOf(FULL_STACK, BACKEND, FRONTEND)
    const val default = FULL_STACK

    fun fromSavedTitle(title: String?): String = when {
        title != null && title in all -> title
        title == "Kotlin Backend-разработчик" -> BACKEND
        else -> default
    }

    fun fromReportTitle(title: String): String = when (title) {
        MOBILE, DESKTOP -> title
        else -> fromSavedTitle(title)
    }

    fun supportsKotlinServer(role: String): Boolean = role == BACKEND || role == MOBILE
}

/** Настройки анализа: экраны «Новый анализ» и «Настройки анализа». */
@Serializable
data class AnalysisSettings(
    val role: String = Roles.default,
    val level: Level = Level.MIDDLE,
    val factors: AnalysisFactors = AnalysisFactors(),
    val useKotlinServer: Boolean = false,
    val useGigaChat: Boolean = false
) {
    val requestsKotlinServer: Boolean get() = useKotlinServer && Roles.supportsKotlinServer(role)
}

@Serializable
data class RepositoryInfo(
    val owner: String,
    val name: String,
    val url: String,
    val branch: String?,
    val pushedAt: String?,
    /** Коммит, на котором выполнен анализ: все строки кода в отчёте взяты из этого снимка. */
    val commitSha: String? = null
) {
    val shortSha: String? get() = commitSha?.take(7)

    /** Ссылка на строки файла в том же снимке (AC-02). */
    fun fileUrl(path: String, startLine: Int, endLine: Int): String {
        val encodedPath = path.split('/').joinToString("/") {
            URLEncoder.encode(it, Charsets.UTF_8.name()).replace("+", "%20")
        }
        val lines = if (startLine == endLine) "L$startLine" else "L$startLine-L$endLine"
        return "$url/blob/${commitSha ?: branch ?: "HEAD"}/$encodedPath#$lines"
    }
}

/** Статус навыка в матрице. «Недостаточно данных» — не нулевая оценка, а отсутствие свидетельств (AC-03). */
@Serializable
enum class SkillStatus(val title: String) {
    CONFIRMED("Подтверждено"),
    DISCUSS("Обсудить"),
    INSUFFICIENT("Недостаточно данных")
}

/** Свидетельство навыка: критерий → файл и строки кода → объяснение → вопрос. */
@Serializable
data class Evidence(
    val criterion: String,
    val explanation: String,
    val path: String,
    val startLine: Int,
    val endLine: Int,
    val code: List<CodeLine>,
    val question: String
)

@Serializable
data class SkillAssessment(
    val id: String,
    val title: String,
    val description: String,
    val status: SkillStatus,
    val reason: String,
    val evidence: List<Evidence>
)

/** Отметка интервьюера по ответу кандидата. */
@Serializable
enum class AnswerMark(val title: String, val description: String, val points: Int) {
    NONE("Не оценён", "Вопрос ещё не оценён интервьюером.", 0),
    GOOD("Убедительно", "Ответ корректен и обоснован на конкретном примере.", 2),
    PARTIAL("Частично", "Подход в целом верный, но не хватает деталей или проверки.", 1),
    INCORRECT("С ошибками", "Ключевой вывод неверен или объяснение противоречит коду.", 0),
    WEAK("Не ответил", "Кандидат не предложил ответа на заданный вопрос.", 0)
}

/** Заметка к вопросу: отметка ответа, текст и исключение из плана интервью. */
@Serializable
data class QuestionNote(
    val mark: AnswerMark = AnswerMark.NONE,
    val text: String = "",
    val excluded: Boolean = false,
    val feedback: String = ""
)

@Serializable
data class Stage(val key: String, val title: String, val description: String, val state: StageState)

@Serializable
data class Signal(val label: String, val tone: Tone)

@Serializable
data class CodeLine(val number: Int, val text: String, val highlighted: Boolean)

@Serializable
data class CodeFragment(
    val path: String,
    val startLine: Int,
    val endLine: Int,
    val language: String,
    val code: List<CodeLine>
)

@Serializable
data class Hotspot(
    val id: String,
    val title: String,
    val path: String,
    val description: String,
    val whyImportant: String,
    val complexity: Complexity,
    val roleRelevance: Int,
    val language: String,
    val startLine: Int,
    val endLine: Int,
    val code: List<CodeLine>,
    val topics: List<String>,
    val targetFragment: CodeFragment? = null
) {
    val fileName: String get() = path.substringAfterLast('/')
    val sourceFragment: CodeFragment get() = CodeFragment(path, startLine, endLine, language, code)
}

@Serializable
data class Question(
    val id: String,
    val number: Int,
    val text: String,
    val category: String,
    val file: String,
    val hotspotId: String?
)

@Serializable
data class Entry(val path: String, val isDirectory: Boolean, val size: Long)

@Serializable
data class Metrics(
    val files: Int,
    val directories: Int,
    val sizeBytes: Long,
    val hotspots: Int,
    /** Участки с высокой сложностью — о них стоит спросить в первую очередь. */
    val complexHotspots: Int,
    val questions: Int
)

@Serializable
data class LanguageFiles(val name: String, val count: Int)

@Serializable
data class AnalysisResult(
    /** Версия рубрики навыков, по которой построена матрица (NFR-06). */
    val rubricVersion: String,
    val skills: List<SkillAssessment>,
    val summary: String,
    val levelFit: String,
    val strengths: List<String>,
    val weaknesses: List<String>,
    val signals: List<Signal>,
    val technologies: List<String>,
    val metrics: Metrics,
    val hotspots: List<Hotspot>,
    val questions: List<Question>,
    val estimatedInterviewMinutes: Int,
    val entries: List<Entry>,
    val usedLanguageModel: Boolean,
    val skillsAvailable: Boolean = true,
    val isPartial: Boolean = false,
    val warnings: List<String> = emptyList(),
    val readmeExcerpt: String? = null,
    val languageFiles: List<LanguageFiles>? = null
)

@Serializable
data class ApiError(val code: String, val message: String, val example: String? = null)

@Serializable
data class Analysis(
    val id: String,
    val status: AnalysisStatus,
    val progress: Int,
    val filesTotal: Int,
    val filesProcessed: Int,
    val elapsedSeconds: Long,
    val repository: RepositoryInfo,
    val role: String,
    val level: Level,
    val stages: List<Stage>,
    val liveInsight: String?,
    val error: ApiError?,
    val result: AnalysisResult?,
    val createdAt: String
) {
    val isFinished: Boolean
        get() = status == AnalysisStatus.COMPLETED || status == AnalysisStatus.FAILED || status == AnalysisStatus.CANCELLED
}
