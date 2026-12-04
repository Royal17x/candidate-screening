package com.example.aicodescreening.storage

import com.example.aicodescreening.model.Analysis
import com.example.aicodescreening.model.AnswerMark
import com.example.aicodescreening.model.Level
import com.example.aicodescreening.model.QuestionNote
import com.example.aicodescreening.model.SkillStatus
import java.io.File
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Сохранённый отчёт: результат анализа и заметки интервьюера по вопросам. */
@Serializable
data class HistoryRecord(
    val analysis: Analysis,
    /** id вопроса → заметка. */
    val notes: Map<String, QuestionNote> = emptyMap()
)

/** Краткая строка для экрана «История». */
data class HistoryItem(
    val id: String,
    val repository: String,
    val shortSha: String?,
    val role: String,
    val level: Level,
    val createdAt: String,
    val confirmedSkills: Int,
    val totalSkills: Int,
    val notesCount: Int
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
        .mapNotNull { read(it) }
        .map { record ->
            val analysis = record.analysis
            val skills = analysis.result?.skills.orEmpty()
            HistoryItem(
                id = analysis.id,
                repository = "${analysis.repository.owner}/${analysis.repository.name}",
                shortSha = analysis.repository.shortSha,
                role = analysis.role,
                level = analysis.level,
                createdAt = analysis.createdAt,
                confirmedSkills = skills.count { it.status == SkillStatus.CONFIRMED },
                totalSkills = skills.size,
                notesCount = record.notes.values.count { it.text.isNotBlank() || it.mark != AnswerMark.NONE }
            )
        }
        .sortedByDescending { it.createdAt }

    fun load(id: String): HistoryRecord? = read(fileFor(id))

    fun save(record: HistoryRecord) {
        directory.mkdirs()
        val target = fileFor(record.analysis.id)
        // Запись через временный файл: при сбое старый отчёт не повреждается.
        val temp = File(directory, target.name + ".tmp")
        temp.writeText(json.encodeToString(HistoryRecord.serializer(), record))
        if (!temp.renameTo(target)) {
            target.delete()
            temp.renameTo(target)
        }
        files().sortedByDescending { it.lastModified() }.drop(maxRecords).forEach { it.delete() }
    }

    fun delete(id: String): Boolean = fileFor(id).delete()

    fun clear() {
        files().forEach { it.delete() }
    }

    private fun files(): List<File> =
        directory.listFiles { file -> file.isFile && file.name.endsWith(".json") }?.toList().orEmpty()

    private fun read(file: File): HistoryRecord? =
        if (!file.exists()) null else runCatching { json.decodeFromString(HistoryRecord.serializer(), file.readText()) }.getOrNull()

    private fun fileFor(id: String): File = File(directory, id.replace(Regex("[^A-Za-z0-9._-]"), "_") + ".json")
}
