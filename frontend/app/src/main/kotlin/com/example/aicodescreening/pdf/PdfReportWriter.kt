package com.example.aicodescreening.pdf

import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.example.aicodescreening.model.Analysis
import com.example.aicodescreening.model.AnswerMark
import com.example.aicodescreening.model.QuestionNote
import com.example.aicodescreening.model.SkillStatus
import java.io.OutputStream
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Экспорт отчёта в PDF средствами Android (android.graphics.pdf.PdfDocument,
 * https://developer.android.com/reference/android/graphics/pdf/PdfDocument), без сторонних библиотек.
 * В отчёт попадают снимок (репозиторий и SHA), матрица навыков, вопросы с заметками и ключевые участки.
 */
class PdfReportWriter {
    private val pageWidth = 595 // A4 в пунктах (1/72 дюйма)
    private val pageHeight = 842
    private val margin = 48f

    fun write(analysis: Analysis, notes: Map<String, QuestionNote>, output: OutputStream) {
        val result = requireNotNull(analysis.result) { "Отчёт доступен только для завершённого анализа" }
        val document = PdfDocument()
        val writer = PageFlow(document)
        val repo = analysis.repository

        writer.text("AI Code Screening — отчёт по репозиторию", titlePaint, after = 6f)
        writer.text("${repo.owner}/${repo.name}", headingPaint, after = 2f)
        writer.text(
            listOfNotNull(
                "Коммит ${repo.commitSha ?: "—"}",
                repo.branch?.let { "ветка $it" },
                formatDate(analysis.createdAt)?.let { "анализ $it" }
            ).joinToString(" · "),
            smallPaint
        )
        writer.text("Роль: ${analysis.role} · уровень ${analysis.level.title} · рубрика ${result.rubricVersion}", smallPaint)
        writer.text(repo.url, linkPaint, after = 10f)
        writer.text(
            "Отчёт — подсказка для интервьюера, а не решение о кандидате. Все строки кода взяты из указанного коммита.",
            mutedPaint,
            after = 14f
        )

        writer.text("Резюме", headingPaint, after = 4f)
        writer.text(result.summary, bodyPaint)
        writer.text(result.levelFit, bodyPaint)
        if (result.technologies.isNotEmpty()) writer.text("Стек: ${result.technologies.joinToString(", ")}", bodyPaint)
        writer.space(12f)

        writer.text("Матрица навыков", headingPaint, after = 4f)
        result.skills.forEach { skill ->
            writer.text("${skill.title} — ${skill.status.title}", if (skill.status == SkillStatus.CONFIRMED) strongPaint else bodyPaint)
            writer.text(skill.reason, mutedPaint, indent = 12f)
            skill.evidence.forEach { evidence ->
                writer.text(
                    "• ${evidence.criterion}: ${evidence.path}, строки ${evidence.startLine}–${evidence.endLine}",
                    smallPaint,
                    indent = 12f
                )
                writer.text(repo.fileUrl(evidence.path, evidence.startLine, evidence.endLine), linkPaint, indent = 20f)
            }
            writer.space(6f)
        }
        writer.space(8f)

        writer.text("Вопросы для интервью", headingPaint, after = 4f)
        result.questions.forEach { question ->
            val note = notes[question.id]
            if (note?.excluded == true) return@forEach
            writer.text("${question.number}. ${question.text}", bodyPaint)
            val meta = listOfNotNull(
                question.category,
                question.file.takeIf { it.isNotBlank() },
                note?.mark?.takeIf { it != AnswerMark.NONE }?.let { "оценка: ${it.title.lowercase()}" }
            ).joinToString(" · ")
            writer.text(meta, mutedPaint, indent = 12f)
            note?.text?.takeIf { it.isNotBlank() }?.let { writer.text("Заметка: $it", smallPaint, indent = 12f) }
            writer.space(4f)
        }
        writer.space(8f)

        if (result.hotspots.isNotEmpty()) {
            writer.text("Ключевые участки", headingPaint, after = 4f)
            result.hotspots.forEach { hotspot ->
                writer.text("${hotspot.title} (${hotspot.complexity.title.lowercase()} сложность)", bodyPaint)
                writer.text("${hotspot.path}, строки ${hotspot.startLine}–${hotspot.endLine}", smallPaint, indent = 12f)
                writer.space(4f)
            }
        }

        writer.finish()
        document.writeTo(output)
        document.close()
    }

    private fun formatDate(iso: String): String? = runCatching {
        DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm").withZone(ZoneId.systemDefault()).format(Instant.parse(iso))
    }.getOrNull()

    /** Раскладывает текст по страницам с переносом строк. */
    private inner class PageFlow(private val document: PdfDocument) {
        private var pageNumber = 0
        private var page: PdfDocument.Page = newPage()
        private var y = margin

        private fun newPage(): PdfDocument.Page {
            pageNumber++
            return document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
        }

        fun text(value: String, paint: TextPaint, indent: Float = 0f, after: Float = 2f) {
            if (value.isBlank()) return
            val width = (pageWidth - 2 * margin - indent).toInt()
            val layout = StaticLayout.Builder.obtain(value, 0, value.length, paint, width)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .build()
            for (line in 0 until layout.lineCount) {
                val height = (layout.getLineBottom(line) - layout.getLineTop(line)).toFloat()
                if (y + height > pageHeight - margin) {
                    finishPage()
                    page = newPage()
                    y = margin
                }
                val start = layout.getLineStart(line)
                val end = layout.getLineEnd(line)
                page.canvas.drawText(value, start, end, margin + indent, y - layout.getLineAscent(line), paint)
                y += height
            }
            y += after
        }

        fun space(height: Float) {
            y += height
        }

        private fun finishPage() {
            page.canvas.drawText("$pageNumber", pageWidth - margin, pageHeight - margin / 2, mutedPaint)
            document.finishPage(page)
        }

        fun finish() = finishPage()
    }

    private fun paint(size: Float, color: Int = Color.rgb(28, 27, 33), bold: Boolean = false) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.color = color
        typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    }

    private val titlePaint = paint(18f, bold = true)
    private val headingPaint = paint(13f, Color.rgb(91, 89, 146), bold = true)
    private val strongPaint = paint(10.5f, bold = true)
    private val bodyPaint = paint(10.5f)
    private val smallPaint = paint(9f, Color.rgb(71, 70, 79))
    private val mutedPaint = paint(8.5f, Color.rgb(120, 118, 128))
    private val linkPaint = paint(8.5f, Color.rgb(116, 70, 232))
}
