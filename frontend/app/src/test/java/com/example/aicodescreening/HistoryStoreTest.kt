package com.example.aicodescreening

import com.example.aicodescreening.data.AnswerMark
import com.example.aicodescreening.data.HistoryRecord
import com.example.aicodescreening.data.HistoryStore
import com.example.aicodescreening.data.QuestionNote
import com.example.aicodescreening.data.SampleData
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
