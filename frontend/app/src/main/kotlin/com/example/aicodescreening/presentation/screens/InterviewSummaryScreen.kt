package com.example.aicodescreening.presentation.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.aicodescreening.R
import com.example.aicodescreening.model.Analysis
import com.example.aicodescreening.model.AnswerMark
import com.example.aicodescreening.model.InterviewDecision
import com.example.aicodescreening.model.InterviewReview
import com.example.aicodescreening.model.QuestionNote
import com.example.aicodescreening.model.summarizeAnswers
import com.example.aicodescreening.presentation.components.AppTopBar
import com.example.aicodescreening.presentation.components.PrimaryButton
import com.example.aicodescreening.presentation.components.SectionHeading
import com.example.aicodescreening.presentation.components.appTextFieldColors
import com.example.aicodescreening.presentation.theme.Background
import com.example.aicodescreening.presentation.theme.OnSurface
import com.example.aicodescreening.presentation.theme.OnSurfaceVariant

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InterviewSummaryScreen(
    analysis: Analysis,
    notes: Map<String, QuestionNote>,
    review: InterviewReview,
    onBack: () -> Unit,
    onSave: (InterviewReview) -> Unit
) {
    val questions = analysis.result?.questions.orEmpty()
    val summary = summarizeAnswers(questions, notes)
    var decision by rememberSaveable(analysis.id) { mutableStateOf(review.decision) }
    var rationale by rememberSaveable(analysis.id) { mutableStateOf(review.rationale) }

    Column(Modifier.fillMaxSize().background(Background).imePadding()) {
        AppTopBar(title = "Сводка интервью", onBack = onBack)
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SectionHeading("Оценено ${summary.assessed} из ${summary.planned}", "${analysis.role} · ${analysis.level.title}")
            Text(
                if (summary.assessed == 0) "Пока нет оценённых ответов"
                else "${summary.points} из ${summary.maximumPoints} баллов за оценённые ответы",
                style = MaterialTheme.typography.titleMedium,
                color = OnSurface
            )
            for (mark in AnswerMark.entries) {
                if (mark == AnswerMark.NONE) continue
                Text(
                    "${mark.title} · ${summary.counts[mark] ?: 0}\n${mark.description}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = OnSurfaceVariant
                )
            }

            if (summary.planned > 0) {
                SectionHeading("Ответы по темам")
                for ((category, group) in questions.groupBy { it.category }) {
                    val categorySummary = summarizeAnswers(group, notes)
                    if (categorySummary.planned == 0) continue
                    val progress = "${categorySummary.assessed}/${categorySummary.planned} оценено"
                    val score = if (categorySummary.assessed > 0) {
                        " · ${categorySummary.points}/${categorySummary.maximumPoints} баллов"
                    } else {
                        ""
                    }
                    Text("$category · $progress$score", color = OnSurface, style = MaterialTheme.typography.bodyMedium)
                }
            }

            SectionHeading("Вывод интервьюера")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (option in InterviewDecision.entries) {
                    FilterChip(
                        selected = decision == option,
                        onClick = { decision = option },
                        label = { Text(option.title) }
                    )
                }
            }
            OutlinedTextField(
                value = rationale,
                onValueChange = { rationale = it },
                label = { Text("Основания и что ещё уточнить") },
                modifier = Modifier.fillMaxWidth(),
                colors = appTextFieldColors(),
                minLines = 2
            )
            PrimaryButton(
                "Сохранить вывод",
                R.drawable.ic_check,
                onClick = { onSave(InterviewReview(decision, rationale.trim())) },
                large = false
            )
        }
    }
}
