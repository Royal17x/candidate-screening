package com.example.aicodescreening.presentation.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.aicodescreening.R
import com.example.aicodescreening.model.Analysis
import com.example.aicodescreening.model.AnswerMark
import com.example.aicodescreening.model.Question
import com.example.aicodescreening.model.QuestionNote
import com.example.aicodescreening.model.summarizeAnswers
import com.example.aicodescreening.presentation.components.AppTopBar
import com.example.aicodescreening.presentation.components.DrawableIcon
import com.example.aicodescreening.presentation.components.EmptyState
import com.example.aicodescreening.presentation.components.MetadataChip
import com.example.aicodescreening.presentation.components.OutlinedPillButton
import com.example.aicodescreening.presentation.components.appTextFieldColors
import com.example.aicodescreening.presentation.questionsWord
import com.example.aicodescreening.presentation.theme.AICodeScreeningTheme
import com.example.aicodescreening.presentation.theme.Background
import com.example.aicodescreening.presentation.theme.OnPrimary
import com.example.aicodescreening.presentation.theme.OnPrimaryContainer
import com.example.aicodescreening.presentation.theme.OnSecondaryContainer
import com.example.aicodescreening.presentation.theme.OnSurface
import com.example.aicodescreening.presentation.theme.OnSurfaceVariant
import com.example.aicodescreening.presentation.theme.Primary
import com.example.aicodescreening.presentation.theme.PrimaryContainer
import com.example.aicodescreening.presentation.theme.SecondaryContainer
import com.example.aicodescreening.presentation.theme.Surface
import com.example.aicodescreening.presentation.theme.SurfaceContainer
import com.example.aicodescreening.preview.SampleData

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuestionsScreen(
    analysis: Analysis,
    onBack: () -> Unit,
    notes: Map<String, QuestionNote>,
    onNoteChange: (questionId: String, note: QuestionNote) -> Unit,
    onOpenHotspot: (String) -> Unit,
    onCopied: (String) -> Unit,
    onSummary: () -> Unit
) {
    val result = analysis.result ?: return
    val clipboard = LocalClipboardManager.current
    var category by rememberSaveable { mutableStateOf<String?>(null) }
    var searchVisible by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var editingNote by rememberSaveable { mutableStateOf<String?>(null) }
    val summary = summarizeAnswers(result.questions, notes)

    val categories = result.questions.groupingBy { it.category }.eachCount()
        .entries.sortedByDescending { it.value }
    val visible = result.questions.filter { question ->
        val matchesCategory = category == null || question.category == category
        val matchesSearch = query.isBlank() ||
            question.text.contains(query, ignoreCase = true) ||
            question.file.contains(query, ignoreCase = true)
        matchesCategory && matchesSearch
    }

    Column(Modifier.fillMaxSize().background(Background)) {
        AppTopBar(
            title = "Вопросы для интервью",
            onBack = onBack,
            actionIcon = R.drawable.ic_search,
            actionDescription = "Поиск",
            onAction = { searchVisible = !searchVisible }
        )
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            "${result.questions.size} ${questionsWord(result.questions.size)}",
                            style = MaterialTheme.typography.titleLarge,
                            color = OnSurface
                        )
                        Text(
                            "≈ ${result.estimatedInterviewMinutes} минут · оценено ${summary.assessed} из ${summary.planned}",
                            style = MaterialTheme.typography.bodySmall,
                            color = OnSurfaceVariant
                        )
                    }
                    OutlinedPillButton(
                        "Копировать все",
                        onClick = {
                            clipboard.setText(
                                AnnotatedString(
                                    visible.filterNot { notes[it.id]?.excluded == true }
                                        .joinToString("\n\n") { "${it.number}. ${it.text}" }
                                )
                            )
                            onCopied("Вопросы скопированы")
                        },
                        height = 32.dp,
                        contentPadding = PaddingValues(horizontal = 12.dp)
                    )
                }
            }
            item {
                OutlinedPillButton("Сводка интервью", onSummary, icon = R.drawable.ic_check_small)
            }
            if (searchVisible) {
                item {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("Текст вопроса или файл") },
                        singleLine = true,
                        colors = appTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            item {
                FlowRow(
                    modifier = Modifier.padding(bottom = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CategoryChip("Все ${result.questions.size}", selected = category == null) { category = null }
                    categories.forEach { (name, count) ->
                        CategoryChip("$name $count", selected = category == name) {
                            category = if (category == name) null else name
                        }
                    }
                }
            }
            if (visible.isEmpty()) item { EmptyState("Вопросов не найдено") }
            items(visible, key = { it.id }) { question ->
                QuestionCard(
                    question,
                    note = notes[question.id] ?: QuestionNote(),
                    onNoteChange = { onNoteChange(question.id, it) },
                    onEditNote = { editingNote = question.id },
                    onCopy = {
                        clipboard.setText(AnnotatedString(question.text))
                        onCopied("Вопрос скопирован")
                    },
                    onOpen = question.hotspotId?.let { id -> { onOpenHotspot(id) } }
                )
            }
        }
    }
    val editing = result.questions.firstOrNull { it.id == editingNote }
    if (editing != null) {
        NoteDialog(
            question = editing,
            initial = notes[editing.id] ?: QuestionNote(),
            onDismiss = { editingNote = null },
            onSave = { updatedNote ->
                onNoteChange(editing.id, updatedNote)
                editingNote = null
            }
        )
    }
}

@Composable
private fun NoteDialog(
    question: Question,
    initial: QuestionNote,
    onDismiss: () -> Unit,
    onSave: (QuestionNote) -> Unit
) {
    var text by rememberSaveable(question.id) { mutableStateOf(initial.text) }
    var feedback by rememberSaveable(question.id) { mutableStateOf(initial.feedback) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ответ на вопрос ${question.number}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Что ответил кандидат") },
                    minLines = 2,
                    colors = appTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = feedback,
                    onValueChange = { feedback = it },
                    label = { Text("Обоснование оценки") },
                    placeholder = { Text("Что объяснил, что пропустил") },
                    minLines = 2,
                    colors = appTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(initial.copy(text = text.trim(), feedback = feedback.trim())) }) {
                Text("Сохранить", color = Primary)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена", color = Primary) } }
    )
}

@Composable
private fun CategoryChip(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .height(28.dp)
            .clip(CircleShape)
            .background(if (selected) PrimaryContainer else SurfaceContainer)
            .clickable(role = Role.Checkbox, onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodySmall,
            color = if (selected) OnPrimaryContainer else OnSurfaceVariant
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuestionCard(
    question: Question,
    note: QuestionNote,
    onNoteChange: (QuestionNote) -> Unit,
    onEditNote: () -> Unit,
    onCopy: () -> Unit,
    onOpen: (() -> Unit)?
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (note.excluded) 0.5f else 1f)
            .clip(RoundedCornerShape(16.dp))
            .background(Surface)
            .then(if (onOpen != null) Modifier.clickable(onClick = onOpen) else Modifier)
            .padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .background(Primary, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(question.number.toString(), color = OnPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Text(question.text, style = MaterialTheme.typography.bodyMedium, color = OnSurface)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                MetadataChip(question.category, PrimaryContainer, OnPrimaryContainer)
                if (question.file.isNotBlank()) MetadataChip(question.file, SurfaceContainer, OnSurfaceVariant)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                AnswerMark.entries.filter { it != AnswerMark.NONE }.forEach { mark ->
                    CategoryChip(mark.title, selected = note.mark == mark) {
                        onNoteChange(note.copy(mark = if (note.mark == mark) AnswerMark.NONE else mark))
                    }
                }
            }
            if (note.mark != AnswerMark.NONE) {
                Text(note.mark.description, style = MaterialTheme.typography.bodySmall, color = OnSurfaceVariant)
            }
            if (note.text.isNotBlank()) {
                Text("Ответ — ${note.text}", style = MaterialTheme.typography.bodySmall, color = OnSurfaceVariant)
            }
            if (note.feedback.isNotBlank()) {
                Text("Обоснование — ${note.feedback}", style = MaterialTheme.typography.bodySmall, color = OnSurfaceVariant)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onEditNote) {
                    Text(if (note.text.isBlank() && note.feedback.isBlank()) "Записать ответ" else "Изменить запись", color = Primary)
                }
                TextButton(onClick = { onNoteChange(note.copy(excluded = !note.excluded)) }) {
                    Text(if (note.excluded) "Вернуть в план" else "Исключить", color = OnSurfaceVariant)
                }
            }
        }
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(SecondaryContainer)
                .clickable(role = Role.Button, onClick = onCopy),
            contentAlignment = Alignment.Center
        ) {
            DrawableIcon(R.drawable.ic_copy, 20.dp, tint = OnSecondaryContainer)
        }
    }
}

@Preview(widthDp = 412, heightDp = 915)
@Composable
private fun QuestionsPreview() {
    AICodeScreeningTheme {
        QuestionsScreen(
            analysis = SampleData.completed,
            onBack = {},
            notes = emptyMap(),
            onNoteChange = { _, _ -> },
            onOpenHotspot = {},
            onCopied = {},
            onSummary = {}
        )
    }
}
