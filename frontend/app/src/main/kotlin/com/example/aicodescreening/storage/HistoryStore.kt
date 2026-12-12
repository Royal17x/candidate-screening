package com.example.aicodescreening.storage

import com.example.aicodescreening.model.Analysis
import com.example.aicodescreening.model.AnalysisSettings
import com.example.aicodescreening.model.AnswerMark
import com.example.aicodescreening.model.InterviewDecision
import com.example.aicodescreening.model.InterviewReview
import com.example.aicodescreening.model.Level
import com.example.aicodescreening.model.QuestionNote
import com.example.aicodescreening.model.SkillStatus
import com.example.aicodescreening.model.summarizeAnswers
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Сохранённый отчёт: результат анализа и заметки интервьюера по вопросам. */
@Serializable
data class HistoryRecord(
    val analysis: Analysis,
    /** id вопроса → заметка. */
    val notes: Map<String, QuestionNote> = emptyMap(),
    val launchSettings: AnalysisSettings? = null,
    val interview: InterviewReview = InterviewReview()
)

/** Краткая строка для экрана «История». */
@Serializable
data class HistoryItem(
    val id: String,
    val repository: String,
    val shortSha: String?,
    val role: String,
    val level: Level,
    val createdAt: String,
    val confirmedSkills: Int,
    val totalSkills: Int,
    val notesCount: Int,
    val assessedAnswers: Int = 0,
    val plannedQuestions: Int = 0,
    val decision: InterviewDecision = InterviewDecision.UNDECIDED
)

/**
 * История анализов и заметок. Хранится только на устройстве, в личной папке приложения
 * (Context.filesDir недоступна другим приложениям), и удаляется по запросу пользователя.
 * Каждый отчёт — отдельный JSON-файл; храним не больше [maxRecords] последних отчётов.
 */
class HistoryStore(private val directory: File, private val maxRecords: Int = 50) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun list(): List<HistoryItem> = files()
        .mapNotNull(::read)
        .map(::toHistoryItem)
        .sortedByDescending { it.createdAt }

    fun load(id: String): HistoryRecord? = read(fileFor(id))

    fun save(record: HistoryRecord) {
        directory.mkdirs()
        val target = fileFor(record.analysis.id)
        writeReport(record, target)
        files().sortedByDescending { it.lastModified() }.drop(maxRecords).forEach { it.delete() }
    }

    internal fun toHistoryItem(record: HistoryRecord): HistoryItem {
        val analysis = record.analysis
        val repository = analysis.repository
        val skills = analysis.result?.skills.orEmpty()
        val answers = summarizeAnswers(analysis.result?.questions.orEmpty(), record.notes)
        val notesCount = record.notes.values.count { note ->
            note.text.isNotBlank() || note.feedback.isNotBlank() || note.mark != AnswerMark.NONE
        }

        return HistoryItem(
            id = analysis.id,
            repository = "${repository.owner}/${repository.name}",
            shortSha = repository.shortSha,
            role = analysis.role,
            level = analysis.level,
            createdAt = analysis.createdAt,
            confirmedSkills = skills.count { it.status == SkillStatus.CONFIRMED },
            totalSkills = skills.size,
            notesCount = notesCount,
            assessedAnswers = answers.assessed,
            plannedQuestions = answers.planned,
            decision = record.interview.decision
        )
    }

    private fun writeReport(record: HistoryRecord, target: File) {
        // Старый отчёт остаётся доступен, пока новый JSON целиком не записан.
        val temporaryFile = File.createTempFile("report-", ".tmp", directory)
        try {
            temporaryFile.writeText(json.encodeToString(HistoryRecord.serializer(), record))
            val source = temporaryFile.toPath()
            val destination = target.toPath()
            try {
                Files.move(source, destination, ATOMIC_MOVE, REPLACE_EXISTING)
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(source, destination, REPLACE_EXISTING)
            }
        } finally {
            temporaryFile.delete()
        }
    }

    fun delete(id: String): Boolean = fileFor(id).delete()

    fun clear() {
        files().forEach { it.delete() }
    }

    private fun files(): List<File> =
        directory.listFiles { file -> file.isFile && file.name.endsWith(".json") }?.toList().orEmpty()

    private fun read(file: File): HistoryRecord? {
        if (!file.exists()) return null
        return runCatching {
            json.decodeFromString(HistoryRecord.serializer(), file.readText())
        }.getOrNull()
    }

    private fun fileFor(id: String): File {
        val safeName = id.replace(unsafeFileNameCharacters, "_")
        return File(directory, "$safeName.json")
    }

    private companion object {
        val unsafeFileNameCharacters = Regex("[^A-Za-z0-9._-]")
    }
}
