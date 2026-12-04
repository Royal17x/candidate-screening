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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.aicodescreening.R
import com.example.aicodescreening.model.Analysis
import com.example.aicodescreening.model.Hotspot
import com.example.aicodescreening.presentation.components.AppTopBar
import com.example.aicodescreening.presentation.components.CodeBlock
import com.example.aicodescreening.presentation.components.DrawableIcon
import com.example.aicodescreening.presentation.components.EmptyState
import com.example.aicodescreening.presentation.components.IconTile
import com.example.aicodescreening.presentation.components.MetadataChip
import com.example.aicodescreening.presentation.components.OutlinedPillButton
import com.example.aicodescreening.presentation.components.RoleChip
import com.example.aicodescreening.presentation.components.complexityColors
import com.example.aicodescreening.presentation.components.elevatedCard
import com.example.aicodescreening.presentation.theme.AICodeScreeningTheme
import com.example.aicodescreening.presentation.theme.Background
import com.example.aicodescreening.presentation.theme.MonoSmall
import com.example.aicodescreening.presentation.theme.OnPrimaryContainer
import com.example.aicodescreening.presentation.theme.OnSurface
import com.example.aicodescreening.presentation.theme.OnSurfaceVariant
import com.example.aicodescreening.presentation.theme.OutlineVariant
import com.example.aicodescreening.presentation.theme.Primary
import com.example.aicodescreening.presentation.theme.PrimaryContainer
import com.example.aicodescreening.presentation.theme.SurfaceContainer
import com.example.aicodescreening.preview.SampleData

private val tabs = listOf("Код", "Описание", "Вопросы", "Похожие")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DetailScreen(
    analysis: Analysis,
    hotspot: Hotspot,
    onBack: () -> Unit,
    onOpenHotspot: (Hotspot) -> Unit,
    onCopied: (String) -> Unit
) {
    val result = analysis.result ?: return
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val clipboard = LocalClipboardManager.current
    val uriHandler = LocalUriHandler.current

    Column(Modifier.fillMaxSize().background(Background)) {
        AppTopBar(title = "Детали участка", onBack = onBack)
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(hotspot.title, style = MaterialTheme.typography.headlineSmall, color = OnSurface)
                Text(hotspot.path, style = MonoSmall.copy(fontSize = 12.sp), color = Primary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    MetadataChip("Строки ${hotspot.startLine}–${hotspot.endLine}", SurfaceContainer, OnSurfaceVariant)
                    val (container, content) = complexityColors(hotspot.complexity)
                    MetadataChip("Сложность: ${hotspot.complexity.title.lowercase()}", container, content)
                    RoleChip("Роль: ${hotspot.roleRelevance}%")
                    analysis.repository.shortSha?.let { MetadataChip("Коммит $it", SurfaceContainer, OnSurfaceVariant) }
                }
                OutlinedPillButton(
                    "Открыть на GitHub",
                    onClick = { uriHandler.openUri(analysis.repository.fileUrl(hotspot.path, hotspot.startLine, hotspot.endLine)) },
                    icon = R.drawable.ic_github
                )
            }

            // Вкладки.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                tabs.forEachIndexed { index, title ->
                    val selected = index == tab
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clickable(role = Role.Tab) { tab = index },
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            Text(
                                title,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) Primary else OnSurfaceVariant
                            )
                        }
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(if (selected) 3.dp else 1.dp)
                                .background(if (selected) Primary else OutlineVariant)
                        )
                    }
                }
            }

            when (tab) {
                0 -> CodeBlock(hotspot.code, hotspot.language) {
                    clipboard.setText(AnnotatedString(hotspot.code.joinToString("\n") { it.text }))
                    onCopied("Код скопирован")
                }
                1 -> DescriptionTab(hotspot)
                2 -> QuestionsTab(result.questions.filter { it.hotspotId == hotspot.id }.map { it.text })
                else -> SimilarTab(result.hotspots.filter { it.id != hotspot.id && it.topics.intersect(hotspot.topics.toSet()).isNotEmpty() }, onOpenHotspot)
            }

            // Почему это важно для роли.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(PrimaryContainer, RoundedCornerShape(16.dp))
                    .padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DrawableIcon(R.drawable.ic_lightbulb, 22.dp)
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("Почему это важно для роли", style = MaterialTheme.typography.titleMedium, color = OnPrimaryContainer)
                    Text(hotspot.whyImportant, style = MaterialTheme.typography.bodySmall, color = OnSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun DescriptionTab(hotspot: Hotspot) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .elevatedCard()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(hotspot.description, style = MaterialTheme.typography.bodyMedium, color = OnSurface)
        if (hotspot.topics.isNotEmpty()) {
            Text("Темы: ${hotspot.topics.joinToString(", ")}", style = MaterialTheme.typography.bodySmall, color = OnSurfaceVariant)
        }
        Text("Язык: ${hotspot.language}", style = MaterialTheme.typography.bodySmall, color = OnSurfaceVariant)
    }
}

@Composable
private fun QuestionsTab(questions: List<String>) {
    if (questions.isEmpty()) {
        EmptyState("Для этого участка вопросов нет")
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        questions.forEachIndexed { index, text ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .elevatedCard()
                    .padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("${index + 1}.", style = MaterialTheme.typography.bodyMedium, color = Primary)
                Text(text, style = MaterialTheme.typography.bodyMedium, color = OnSurface)
            }
        }
    }
}

@Composable
private fun SimilarTab(similar: List<Hotspot>, onOpen: (Hotspot) -> Unit) {
    if (similar.isEmpty()) {
        EmptyState("Похожих участков не найдено")
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        similar.forEach { item ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .elevatedCard()
                    .clickable { onOpen(item) }
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                IconTile(R.drawable.ic_braces, PrimaryContainer, iconSize = 21.dp)
                Column(Modifier.weight(1f)) {
                    Text(item.title, style = MaterialTheme.typography.titleMedium, color = OnSurface)
                    Text(item.path, style = MonoSmall, color = OnSurfaceVariant, maxLines = 1)
                }
                DrawableIcon(R.drawable.ic_chevron_open, 24.dp)
            }
        }
    }
}

@Preview(widthDp = 412, heightDp = 915)
@Composable
private fun DetailPreview() {
    AICodeScreeningTheme {
        DetailScreen(SampleData.completed, SampleData.hotspots.first(), {}, {}, {})
    }
}
