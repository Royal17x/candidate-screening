package com.example.aicodescreening.presentation.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.aicodescreening.R
import com.example.aicodescreening.model.Analysis
import com.example.aicodescreening.model.Evidence
import com.example.aicodescreening.model.RepositoryInfo
import com.example.aicodescreening.model.SkillAssessment
import com.example.aicodescreening.model.SkillStatus
import com.example.aicodescreening.model.SourceLanguage
import com.example.aicodescreening.presentation.components.AppTopBar
import com.example.aicodescreening.presentation.components.CodeBlock
import com.example.aicodescreening.presentation.components.DrawableIcon
import com.example.aicodescreening.presentation.components.MetadataChip
import com.example.aicodescreening.presentation.components.OutlinedPillButton
import com.example.aicodescreening.presentation.components.elevatedCard
import com.example.aicodescreening.presentation.theme.AICodeScreeningTheme
import com.example.aicodescreening.presentation.theme.Background
import com.example.aicodescreening.presentation.theme.MonoSmall
import com.example.aicodescreening.presentation.theme.OnPrimaryContainer
import com.example.aicodescreening.presentation.theme.OnSuccessContainer
import com.example.aicodescreening.presentation.theme.OnSurface
import com.example.aicodescreening.presentation.theme.OnSurfaceVariant
import com.example.aicodescreening.presentation.theme.OnWarningContainer
import com.example.aicodescreening.presentation.theme.Primary
import com.example.aicodescreening.presentation.theme.PrimaryContainer
import com.example.aicodescreening.presentation.theme.SuccessContainer
import com.example.aicodescreening.presentation.theme.SurfaceContainer
import com.example.aicodescreening.presentation.theme.WarningContainer
import com.example.aicodescreening.preview.SampleData

@Composable
internal fun skillStatusColors(status: SkillStatus): Pair<Color, Color> = when (status) {
    SkillStatus.CONFIRMED -> SuccessContainer to OnSuccessContainer
    SkillStatus.DISCUSS -> WarningContainer to OnWarningContainer
    SkillStatus.INSUFFICIENT -> SurfaceContainer to OnSurfaceVariant
}

/** Матрица навыков: навык → статус → причина; по нажатию — свидетельства в коде. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SkillsScreen(
    analysis: Analysis,
    onBack: () -> Unit,
    onOpenSkill: (SkillAssessment) -> Unit
) {
    val result = analysis.result ?: return
    Column(Modifier.fillMaxSize().background(Background)) {
        AppTopBar(title = "Матрица навыков", onBack = onBack)
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 6.dp)) {
                    Text(
                        "${analysis.role} · ${analysis.level.title}",
                        style = MaterialTheme.typography.titleMedium,
                        color = OnSurface
                    )
                    Text(
                        listOfNotNull(
                            "Рубрика ${result.rubricVersion}",
                            analysis.repository.shortSha?.let { "коммит $it" }
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = OnSurfaceVariant
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SkillStatus.entries.forEach { status ->
                            val (container, content) = skillStatusColors(status)
                            MetadataChip("${status.title}: ${result.skills.count { it.status == status }}", container, content)
                        }
                    }
                    Text(
                        "«Недостаточно данных» — не нулевая оценка: в коде нет свидетельств, навык стоит проверить устно.",
                        style = MaterialTheme.typography.bodySmall,
                        color = OnSurfaceVariant
                    )
                }
            }
            items(result.skills, key = { it.id }) { skill ->
                SkillRow(skill, onClick = { onOpenSkill(skill) })
            }
        }
    }
}

@Composable
private fun SkillRow(skill: SkillAssessment, onClick: () -> Unit) {
    val (container, content) = skillStatusColors(skill.status)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .elevatedCard()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(skill.title, style = MaterialTheme.typography.titleMedium, color = OnSurface)
            Text(skill.reason, style = MaterialTheme.typography.bodySmall, color = OnSurfaceVariant, maxLines = 3)
            MetadataChip(skill.status.title, container, content)
        }
        DrawableIcon(R.drawable.ic_chevron_open, 24.dp)
    }
}

/** Детали навыка: критерий → строки кода из снимка → объяснение → вопрос (AC-02). */
@Composable
fun SkillDetailScreen(
    analysis: Analysis,
    skill: SkillAssessment,
    onBack: () -> Unit,
    onCopied: (String) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val uriHandler = LocalUriHandler.current
    val (container, content) = skillStatusColors(skill.status)
    Column(Modifier.fillMaxSize().background(Background)) {
        AppTopBar(title = skill.title, onBack = onBack)
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                MetadataChip(skill.status.title, container, content)
                Text(skill.description, style = MaterialTheme.typography.bodyMedium, color = OnSurface)
                Text(skill.reason, style = MaterialTheme.typography.bodySmall, color = OnSurfaceVariant)
            }
            if (skill.evidence.isEmpty()) {
                Text(
                    "Свидетельств в коде нет. Вопрос по этому навыку добавлен в список вопросов для интервью.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = OnSurfaceVariant
                )
            }
            skill.evidence.forEach { evidence ->
                EvidenceCard(
                    evidence = evidence,
                    repository = analysis.repository,
                    onCopy = {
                        clipboard.setText(AnnotatedString(evidence.code.joinToString("\n") { it.text }))
                        onCopied("Код скопирован")
                    },
                    onCopyQuestion = {
                        clipboard.setText(AnnotatedString(evidence.question))
                        onCopied("Вопрос скопирован")
                    },
                    onOpenGitHub = {
                        uriHandler.openUri(analysis.repository.fileUrl(evidence.path, evidence.startLine, evidence.endLine))
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EvidenceCard(
    evidence: Evidence,
    repository: RepositoryInfo,
    onCopy: () -> Unit,
    onCopyQuestion: () -> Unit,
    onOpenGitHub: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .elevatedCard()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(evidence.criterion, style = MaterialTheme.typography.titleMedium, color = OnSurface)
        Text(evidence.path, style = MonoSmall.copy(fontSize = 12.sp), color = Primary)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            MetadataChip("Строки ${evidence.startLine}–${evidence.endLine}", SurfaceContainer, OnSurfaceVariant)
            repository.shortSha?.let { MetadataChip("Коммит $it", SurfaceContainer, OnSurfaceVariant) }
        }
        val language = SourceLanguage.forPath(evidence.path)?.title ?: evidence.path.substringAfterLast('.')
        CodeBlock(evidence.code, language, onCopy = onCopy)
        Text(evidence.explanation, style = MaterialTheme.typography.bodyMedium, color = OnSurface)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(PrimaryContainer, RoundedCornerShape(12.dp))
                .clickable(role = Role.Button, onClick = onCopyQuestion)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text("Вопрос · нажмите, чтобы скопировать", style = MaterialTheme.typography.labelMedium, color = OnPrimaryContainer)
            Text(evidence.question, style = MaterialTheme.typography.bodyMedium, color = OnSurface)
        }
        OutlinedPillButton("Открыть на GitHub", onClick = onOpenGitHub, icon = R.drawable.ic_github)
    }
}

@Preview(widthDp = 412, heightDp = 915)
@Composable
private fun SkillsPreview() {
    AICodeScreeningTheme { SkillsScreen(SampleData.completed, {}, {}) }
}

@Preview(widthDp = 412, heightDp = 915)
@Composable
private fun SkillDetailPreview() {
    AICodeScreeningTheme { SkillDetailScreen(SampleData.completed, SampleData.skills.first(), {}, {}) }
}
