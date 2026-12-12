package com.example.aicodescreening.presentation.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.aicodescreening.R
import com.example.aicodescreening.model.Analysis
import com.example.aicodescreening.model.SkillAssessment
import com.example.aicodescreening.model.SkillStatus
import com.example.aicodescreening.presentation.components.AppTopBar
import com.example.aicodescreening.presentation.components.DrawableIcon
import com.example.aicodescreening.presentation.components.IconTile
import com.example.aicodescreening.presentation.components.MetadataChip
import com.example.aicodescreening.presentation.components.OutlinedPillButton
import com.example.aicodescreening.presentation.components.PrimaryButton
import com.example.aicodescreening.presentation.components.elevatedCard
import com.example.aicodescreening.presentation.questionsWord
import com.example.aicodescreening.presentation.theme.AICodeScreeningTheme
import com.example.aicodescreening.presentation.theme.Accent
import com.example.aicodescreening.presentation.theme.AccentContainer
import com.example.aicodescreening.presentation.theme.Background
import com.example.aicodescreening.presentation.theme.NumberMedium
import com.example.aicodescreening.presentation.theme.OnSuccessContainer
import com.example.aicodescreening.presentation.theme.OnSurface
import com.example.aicodescreening.presentation.theme.OnSurfaceVariant
import com.example.aicodescreening.presentation.theme.OnWarningContainer
import com.example.aicodescreening.presentation.theme.WarningContainer
import com.example.aicodescreening.presentation.theme.Primary
import com.example.aicodescreening.presentation.theme.PrimaryContainer
import com.example.aicodescreening.presentation.theme.SuccessContainer
import com.example.aicodescreening.presentation.theme.SurfaceContainerLow
import com.example.aicodescreening.preview.SampleData
import com.example.aicodescreening.repositoryanalysis.briefSummary
import com.example.aicodescreening.repositoryanalysis.interviewFocus
import com.example.aicodescreening.repositoryanalysis.itemsToVerify
import com.example.aicodescreening.repositoryanalysis.languagesInSnapshot
import com.example.aicodescreening.repositoryanalysis.projectDescription
import com.example.aicodescreening.model.practiceCards
import com.example.aicodescreening.repositoryanalysis.technologiesWithoutLanguages
import java.time.Duration
import java.time.Instant

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ResultScreen(
    analysis: Analysis,
    onBack: () -> Unit,
    onSearch: () -> Unit,
    onPlaces: () -> Unit,
    onComplexPlaces: () -> Unit,
    onQuestions: () -> Unit,
    onStructure: () -> Unit,
    onSkills: () -> Unit,
    onExportPdf: () -> Unit,
    onNewAnalysis: () -> Unit,
    onPractice: () -> Unit
) {
    val result = analysis.result ?: return
    val languages = result.languagesInSnapshot()
    val technologies = result.technologiesWithoutLanguages(languages)
    Column(Modifier.fillMaxSize().background(Background)) {
        AppTopBar(
            title = "Результат анализа",
            onBack = onBack,
            actionIcon = R.drawable.ic_search,
            actionDescription = "Поиск по ключевым местам",
            onAction = onSearch
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Сводка по репозиторию.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .elevatedCard()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    IconTile(R.drawable.ic_circle_check_big, SuccessContainer, size = 48.dp, iconSize = 28.dp, corner = 16.dp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            analysis.repository.name,
                            style = MaterialTheme.typography.titleLarge,
                            color = OnSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            listOfNotNull(
                                analysis.repository.owner,
                                analysis.repository.branch,
                                analysis.repository.shortSha?.let { "коммит $it" },
                                relativeTime(analysis.repository.pushedAt)
                            ).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = OnSurfaceVariant
                        )
                    }
                    if (result.isPartial) {
                        MetadataChip("Частично", WarningContainer, OnWarningContainer)
                    } else {
                        MetadataChip("Готово", SuccessContainer, OnSuccessContainer)
                    }
                }
                if (analysis.filesProcessed > 0) {
                    Text(
                        "Проверено файлов с кодом: ${analysis.filesProcessed}",
                        style = MaterialTheme.typography.bodySmall,
                        color = OnSurfaceVariant
                    )
                }
                ReportTags("Языки по числу файлов", languages.map { "${it.name} · ${it.count}" })
                ReportTags("Технологии", technologies)
            }

            // Метрики.
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Metric(R.drawable.ic_files, result.metrics.files.toString(), "файлов", Primary, onStructure, Modifier.weight(1f))
                Metric(R.drawable.ic_code_2, result.metrics.hotspots.toString(), "ключевых мест", Primary, onPlaces, Modifier.weight(1f))
                Metric(R.drawable.ic_braces, result.metrics.complexHotspots.toString(), "сложных мест", OnWarningContainer, onComplexPlaces, Modifier.weight(1f))
                Metric(R.drawable.ic_messages_square, result.metrics.questions.toString(), "вопросов", Accent, onQuestions, Modifier.weight(1f))
            }

            // Матрица навыков по рубрике роли.
            if (result.skillsAvailable) {
                SkillsSummary(result.skills, result.rubricVersion, onSkills)
            }

            // Краткое резюме.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AccentContainer, RoundedCornerShape(16.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DrawableIcon(R.drawable.ic_sparkles, 20.dp)
                    Text("Краткое резюме", style = MaterialTheme.typography.titleMedium, color = Accent)
                }
                Text(result.briefSummary(), style = MaterialTheme.typography.bodyMedium, color = OnSurface)
                if (result.levelFit.isNotBlank()) {
                    Text(result.levelFit, style = MaterialTheme.typography.labelLarge, color = OnSurfaceVariant)
                }
                SummaryBlock("Подтверждено в коде", result.strengths.take(3))
                SummaryBlock("Что уточнить", result.itemsToVerify())
                if (!result.skillsAvailable) {
                    SummaryBlock("Наблюдения сервера", result.signals.map { it.label })
                }
                result.interviewFocus()?.let { question ->
                    SummaryBlock("Первый вопрос для обсуждения", listOf(question))
                }
                if (result.usedLanguageModel) {
                    MetadataChip("Вопросы дополнены ИИ", SuccessContainer, OnSuccessContainer)
                }
                for (warning in result.warnings) {
                    Text(warning, style = MaterialTheme.typography.bodySmall, color = OnSurfaceVariant)
                }
            }

            result.projectDescription()?.let { excerpt ->
                SummaryBlock("Описание проекта из README", listOf(excerpt))
            }

            Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                PrimaryButton("К ключевым местам", R.drawable.ic_play, onPlaces, large = false)
                OutlinedPillButton(
                    "${result.metrics.questions} ${questionsWord(result.metrics.questions)} для интервью",
                    onClick = onQuestions,
                    icon = R.drawable.ic_star_circle
                )
                OutlinedPillButton("Экспорт в PDF", onClick = onExportPdf, icon = R.drawable.ic_file_text)
                if (result.practiceCards().isNotEmpty()) {
                    OutlinedPillButton("Тренировка по репозиторию", onClick = onPractice, icon = R.drawable.ic_play)
                }
                TextButton(onClick = onNewAnalysis) { Text("Новый анализ", color = Primary) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReportTags(title: String, labels: List<String>) {
    if (labels.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = OnSurface)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (label in labels) {
                MetadataChip(label, SurfaceContainerLow, OnSurface)
            }
        }
    }
}

@Composable
private fun SummaryBlock(title: String, items: List<String>) {
    if (items.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = OnSurface)
        for (item in items) {
            Text(item, style = MaterialTheme.typography.bodyMedium, color = OnSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SkillsSummary(skills: List<SkillAssessment>, rubricVersion: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .elevatedCard()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        IconTile(R.drawable.ic_target, PrimaryContainer, iconSize = 22.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Матрица навыков", style = MaterialTheme.typography.titleMedium, color = OnSurface)
            Text("Рубрика $rubricVersion · навыков: ${skills.size}", style = MaterialTheme.typography.bodySmall, color = OnSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SkillStatus.entries.forEach { status ->
                    val count = skills.count { it.status == status }
                    if (count > 0) {
                        val (container, content) = skillStatusColors(status)
                        MetadataChip("${status.title}: $count", container, content)
                    }
                }
            }
        }
        DrawableIcon(R.drawable.ic_chevron_open, 24.dp)
    }
}

@Composable
private fun Metric(
    icon: Int,
    value: String,
    label: String,
    valueColor: Color,
    onClick: () -> Unit,
    modifier: Modifier,
    iconTint: Color? = valueColor
) {
    Column(
        modifier = modifier
            .heightIn(min = 96.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(SurfaceContainerLow)
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        DrawableIcon(icon, 18.dp, tint = iconTint)
        Text(value, style = NumberMedium, color = valueColor, maxLines = 1)
        Text(label, style = MaterialTheme.typography.bodySmall, color = OnSurfaceVariant)
    }
}

internal fun relativeTime(iso: String?): String? {
    val instant = iso?.let { runCatching { Instant.parse(it) }.getOrNull() } ?: return null
    val minutes = Duration.between(instant, Instant.now()).toMinutes().coerceAtLeast(0)
    return when {
        minutes < 1 -> "только что"
        minutes < 60 -> "$minutes мин назад"
        minutes < 60 * 24 -> "${minutes / 60} ч назад"
        else -> "${minutes / (60 * 24)} дн назад"
    }
}

@Preview(widthDp = 412, heightDp = 915)
@Composable
private fun ResultPreview() {
    AICodeScreeningTheme {
        ResultScreen(
            analysis = SampleData.completed,
            onBack = {},
            onSearch = {},
            onPlaces = {},
            onComplexPlaces = {},
            onQuestions = {},
            onStructure = {},
            onSkills = {},
            onExportPdf = {},
            onNewAnalysis = {},
            onPractice = {}
        )
    }
}
