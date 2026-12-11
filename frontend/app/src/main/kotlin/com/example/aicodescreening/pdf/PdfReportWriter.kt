package com.example.aicodescreening.pdf

import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.example.aicodescreening.model.Analysis
import com.example.aicodescreening.model.AnalysisResult
import com.example.aicodescreening.model.AnswerMark
import com.example.aicodescreening.model.InterviewDecision
import com.example.aicodescreening.model.InterviewReview
import com.example.aicodescreening.model.Hotspot
import com.example.aicodescreening.model.Question
import com.example.aicodescreening.model.QuestionNote
import com.example.aicodescreening.model.summarizeAnswers
import com.example.aicodescreening.model.RepositoryInfo
import com.example.aicodescreening.model.SkillAssessment
import com.example.aicodescreening.model.SkillStatus
import com.example.aicodescreening.repositoryanalysis.briefSummary
import com.example.aicodescreening.repositoryanalysis.interviewFocus
import com.example.aicodescreening.repositoryanalysis.itemsToVerify
import com.example.aicodescreening.repositoryanalysis.languagesInSnapshot
import com.example.aicodescreening.repositoryanalysis.projectDescription
import com.example.aicodescreening.repositoryanalysis.technologiesWithoutLanguages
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

    fun write(analysis: Analysis, notes: Map<String, QuestionNote>, interview: InterviewReview, output: OutputStream) {
        val result = requireNotNull(analysis.result) { "Отчёт доступен только для завершённого анализа" }
        val document = PdfDocument()
        try {
            writePages(document, analysis, result, notes, interview)
            document.writeTo(output)
        } finally {
            document.close()
        }
    }

    private fun writePages(
        document: PdfDocument,
        analysis: Analysis,
        result: AnalysisResult,
        notes: Map<String, QuestionNote>,
        interview: InterviewReview
    ) {
        val writer = PageFlow(document)
        try {
            writeHeader(writer, analysis, result.rubricVersion)
            writeSummary(writer, result)
            if (result.skillsAvailable) writeSkills(writer, result.skills, analysis.repository)
            writeInterviewSummary(writer, result.questions, notes, interview)
            writeQuestions(writer, result.questions, notes)
            writeHotspots(writer, result.hotspots)
        } finally {
            writer.finish()
        }
    }

    private fun writeHeader(writer: PageFlow, analysis: Analysis, rubricVersion: String) {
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
        val rubric = rubricVersion.takeIf { it.isNotBlank() }?.let { " · рубрика $it" }.orEmpty()
        writer.text("Роль: ${analysis.role} · уровень ${analysis.level.title}$rubric", smallPaint)
        if (analysis.filesProcessed > 0) {
            writer.text("Проверено файлов с кодом: ${analysis.filesProcessed}", smallPaint)
        }
        writer.text(repo.url, linkPaint, after = 10f)
        writer.text(
            "Отчёт — подсказка для интервьюера, а не решение о кандидате. Все строки кода взяты из указанного коммита.",
            mutedPaint,
            after = 14f
        )
    }

    private fun writeSummary(writer: PageFlow, result: AnalysisResult) {
        val languages = result.languagesInSnapshot()
        val technologies = result.technologiesWithoutLanguages(languages)
        if (languages.isNotEmpty()) {
            writer.text("Языки по числу файлов", headingPaint, after = 4f)
            writer.text(languages.joinToString(", ") { "${it.name} · ${it.count}" }, bodyPaint)
        }
        if (technologies.isNotEmpty()) writer.text("Технологии — ${technologies.joinToString(", ")}", bodyPaint)

        writer.text("Краткое резюме", headingPaint, after = 4f)
        writer.text(result.briefSummary(), bodyPaint)
        if (result.isPartial) writer.text("Частичный отчёт", mutedPaint)
        for (warning in result.warnings) writer.text(warning, mutedPaint)
        if (result.levelFit.isNotBlank()) writer.text(result.levelFit, bodyPaint)
        writeSummaryBlock(writer, "Подтверждено в коде", result.strengths.take(3))
        writeSummaryBlock(writer, "Что уточнить", result.itemsToVerify())
        result.interviewFocus()?.let { writeSummaryBlock(writer, "Первый вопрос для обсуждения", listOf(it)) }

        result.projectDescription()?.let { excerpt ->
            writer.text("Описание проекта из README", headingPaint, after = 4f)
            writer.text(excerpt, bodyPaint, after = 12f)
        }
        writer.space(12f)
    }

    private fun writeSummaryBlock(writer: PageFlow, title: String, items: List<String>) {
        if (items.isEmpty()) return
        writer.text(title, strongPaint)
        for (item in items) writer.text(item, bodyPaint)
        writer.space(6f)
    }

    private fun writeSkills(writer: PageFlow, skills: List<SkillAssessment>, repository: RepositoryInfo) {
        writer.text("Матрица навыков", headingPaint, after = 4f)
        for (skill in skills) {
            val skillPaint = if (skill.status == SkillStatus.CONFIRMED) strongPaint else bodyPaint
            writer.text("${skill.title} — ${skill.status.title}", skillPaint)
            writer.text(skill.reason, mutedPaint, indent = 12f)
            for (evidence in skill.evidence) {
                writer.text(
                    "• ${evidence.criterion}: ${evidence.path}, строки ${evidence.startLine}–${evidence.endLine}",
                    smallPaint,
                    indent = 12f
                )
                val link = repository.fileUrl(evidence.path, evidence.startLine, evidence.endLine)
                writer.text(link, linkPaint, indent = 20f)
            }
            writer.space(6f)
        }
        writer.space(8f)
    }

    private fun writeInterviewSummary(
        writer: PageFlow,
        questions: List<Question>,
        notes: Map<String, QuestionNote>,
        interview: InterviewReview
    ) {
        val summary = summarizeAnswers(questions, notes)
        if (summary.assessed == 0 && interview.decision == InterviewDecision.UNDECIDED && interview.rationale.isBlank()) return

        writer.text("Сводка интервью", headingPaint, after = 4f)
        if (summary.assessed > 0) {
            writer.text("Оценено ${summary.assessed} из ${summary.planned} вопросов", bodyPaint)
            writer.text("${summary.points} из ${summary.maximumPoints} баллов за оценённые ответы", bodyPaint)
        }
        if (interview.decision != InterviewDecision.UNDECIDED) {
            writer.text("Вывод интервьюера — ${interview.decision.title}", bodyPaint)
        }
        if (interview.rationale.isNotBlank()) writer.text(interview.rationale, bodyPaint)
        writer.space(8f)
    }

    private fun writeQuestions(writer: PageFlow, questions: List<Question>, notes: Map<String, QuestionNote>) {
        writer.text("Вопросы для интервью", headingPaint, after = 4f)
        for (question in questions) {
            val note = notes[question.id]
            if (note?.excluded == true) continue
            writer.text("${question.number}. ${question.text}", bodyPaint)
            val meta = listOfNotNull(
                question.category,
                question.file.takeIf { it.isNotBlank() },
                note?.mark?.takeIf { it != AnswerMark.NONE }?.let { "оценка: ${it.title.lowercase()}" }
            ).joinToString(" · ")
            writer.text(meta, mutedPaint, indent = 12f)
            note?.text?.takeIf { it.isNotBlank() }?.let { writer.text("Ответ — $it", smallPaint, indent = 12f) }
            note?.feedback?.takeIf { it.isNotBlank() }?.let { writer.text("Обоснование — $it", smallPaint, indent = 12f) }
            writer.space(4f)
        }
        writer.space(8f)
    }

    private fun writeHotspots(writer: PageFlow, hotspots: List<Hotspot>) {
        if (hotspots.isEmpty()) return
        writer.text("Ключевые участки", headingPaint, after = 4f)
        for (hotspot in hotspots) {
            writer.text("${hotspot.title} (${hotspot.complexity.title.lowercase()} сложность)", bodyPaint)
            writer.text("${hotspot.path}, строки ${hotspot.startLine}–${hotspot.endLine}", smallPaint, indent = 12f)
            writer.space(4f)
        }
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
