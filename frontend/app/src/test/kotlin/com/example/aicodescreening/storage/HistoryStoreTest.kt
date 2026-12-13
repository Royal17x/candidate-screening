package com.example.aicodescreening.storage

import com.example.aicodescreening.model.AnswerMark
import com.example.aicodescreening.model.AnalysisFactors
import com.example.aicodescreening.model.AnalysisSettings
import com.example.aicodescreening.model.InterviewDecision
import com.example.aicodescreening.model.InterviewReview
import com.example.aicodescreening.model.Level
import com.example.aicodescreening.model.QuestionNote
import com.example.aicodescreening.model.Roles
import com.example.aicodescreening.model.summarizeAnswers
import com.example.aicodescreening.preview.SampleData
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** История анализов и заметки: сохранение, чтение и удаление (только на устройстве). */
class HistoryStoreTest {
    private val directory = Files.createTempDirectory("history").toFile()
    private val store = HistoryStore(directory, maxRecords = 2)

    @Test
    fun savesLoadsAndDeletesReport() {
        val notes = mapOf("q2" to QuestionNote(AnswerMark.PARTIAL, "Объяснил WhileSubscribed, но не stateIn"))
        store.save(HistoryRecord(SampleData.completed, notes))

        val item = store.list().single()
        assertEquals("alexdev/shop-android", item.repository)
        assertEquals("3f9c2ab", item.shortSha)
        assertEquals(1, item.notesCount)
        assertEquals(1, item.confirmedSkills)

        val loaded = requireNotNull(store.load(item.id))
        assertEquals(SampleData.completed, loaded.analysis)
        assertEquals(notes, loaded.notes)

        assertTrue(store.delete(item.id))
        assertNull(store.load(item.id))
        assertTrue(store.list().isEmpty())
    }

    @Test
    fun updatesNotesInExistingReport() {
        val analysis = SampleData.completed
        val updatedNotes = mapOf("q2" to QuestionNote(text = "Уточнить выбор архитектуры"))
        val settings = AnalysisSettings(
            role = Roles.BACKEND, level = Level.SENIOR,
            factors = AnalysisFactors(technologies = false), useKotlinServer = true, useGigaChat = true
        )

        store.save(HistoryRecord(analysis, launchSettings = settings))
        val original = checkNotNull(store.load(analysis.id))
        store.save(original.copy(notes = updatedNotes))

        assertEquals(1, store.list().size)
        assertEquals(updatedNotes, store.load(analysis.id)?.notes)
        assertEquals(settings, store.load(analysis.id)?.launchSettings)
        assertEquals(1, directory.listFiles()?.size)
    }

    @Test
    fun restoresAnswersAndManualReviewWithoutCountingExcludedOrUnassessedQuestions() {
        val result = requireNotNull(SampleData.completed.result)
        val questions = result.questions + result.questions.first().copy(id = "unassessed", number = 4)
        val analysis = SampleData.completed.copy(result = result.copy(questions = questions))
        val notes = mapOf(
            questions[0].id to QuestionNote(
                mark = AnswerMark.PARTIAL, text = "Объяснил таймаут", feedback = "Не проверил повтор"
            ),
            questions[1].id to QuestionNote(mark = AnswerMark.GOOD, excluded = true),
            questions[2].id to QuestionNote(mark = AnswerMark.INCORRECT, text = "Предложил повторить запись без условий")
        )
        val review = InterviewReview(InterviewDecision.FOLLOW_UP, "Нужен пример теста повторной записи")
        store.save(HistoryRecord(analysis, notes, interview = review))

        val restored = requireNotNull(store.load(analysis.id))
        val summary = summarizeAnswers(questions, restored.notes)
        assertEquals(notes, restored.notes)
        assertEquals(review, restored.interview)
        assertEquals(questions.size - 1, summary.planned)
        assertEquals(2, summary.assessed)
        assertEquals(1, summary.points)
        assertEquals(4, summary.maximumPoints)
        assertEquals(InterviewDecision.FOLLOW_UP, store.list().single().decision)
        assertEquals(2, store.list().single().assessedAnswers)
    }

    @Test
    fun keepsOnlyLatestRecords() {
        listOf("a", "b", "c").forEachIndexed { index, id ->
            store.save(HistoryRecord(SampleData.completed.copy(id = id, createdAt = "2026-11-1${index}T10:00:00Z")))
            // lastModified имеет точность до секунды на части файловых систем.
            directory.listFiles()?.firstOrNull { it.name == "$id.json" }?.setLastModified(1_000_000L * (index + 1))
        }
        store.save(HistoryRecord(SampleData.completed.copy(id = "d", createdAt = "2026-11-19T10:00:00Z")))
        assertEquals(listOf("d", "c"), store.list().map { it.id })
    }
}
