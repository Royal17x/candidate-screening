package com.example.aicodescreening.model

import kotlinx.serialization.Serializable

@Serializable
enum class InterviewDecision(val title: String) {
    UNDECIDED("Без решения"),
    MATCH("Соответствует роли"),
    FOLLOW_UP("Нужно уточнить"),
    MISMATCH("Пока не соответствует")
}

@Serializable
data class InterviewReview(
    val decision: InterviewDecision = InterviewDecision.UNDECIDED,
    val rationale: String = ""
)

data class AnswerSummary(
    val planned: Int,
    val assessed: Int,
    val points: Int,
    val counts: Map<AnswerMark, Int>
) {
    val maximumPoints: Int get() = assessed * AnswerMark.GOOD.points
}

fun summarizeAnswers(questions: List<Question>, notes: Map<String, QuestionNote>): AnswerSummary {
    val included = questions.filter { notes[it.id]?.excluded != true }
    val marks = included.mapNotNull { notes[it.id]?.mark?.takeIf { mark -> mark != AnswerMark.NONE } }
    return AnswerSummary(
        planned = included.size,
        assessed = marks.size,
        points = marks.sumOf { it.points },
        counts = marks.groupingBy { it }.eachCount()
    )
}
