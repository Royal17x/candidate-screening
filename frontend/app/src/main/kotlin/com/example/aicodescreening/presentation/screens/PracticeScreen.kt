package com.example.aicodescreening.presentation.screens

import android.content.ClipData
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.unit.dp
import com.example.aicodescreening.model.AnalysisResult
import com.example.aicodescreening.model.Hotspot
import com.example.aicodescreening.model.PracticeCard
import com.example.aicodescreening.model.practiceCards
import com.example.aicodescreening.presentation.components.AppTopBar
import com.example.aicodescreening.presentation.components.CodeBlock
import com.example.aicodescreening.presentation.components.OutlinedPillButton
import com.example.aicodescreening.presentation.components.elevatedCard
import com.example.aicodescreening.presentation.theme.Background
import com.example.aicodescreening.presentation.theme.MonoSmall
import com.example.aicodescreening.presentation.theme.OnSurface
import com.example.aicodescreening.presentation.theme.OnSurfaceVariant
import com.example.aicodescreening.presentation.theme.Primary
import com.example.aicodescreening.presentation.theme.PrimaryContainer
import kotlinx.coroutines.launch

@Composable
internal fun PracticeScreen(
    result: AnalysisResult,
    onBack: () -> Unit,
    onOpenSource: (Hotspot) -> Unit
) {
    val cards = remember(result) { result.practiceCards() }
    Column(Modifier.fillMaxSize().background(Background)) {
        AppTopBar(title = "Тренировка по репозиторию", onBack = onBack)
        if (cards.isEmpty()) {
            Text(
                "В этом отчёте нет фрагментов кода для тренировки.",
                modifier = Modifier.padding(16.dp),
                color = OnSurfaceVariant
            )
            return@Column
        }

        val pager = rememberPagerState { cards.size }
        val scope = rememberCoroutineScope()
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Карточка ${pager.currentPage + 1} из ${cards.size}", color = OnSurfaceVariant)
            LinearProgressIndicator(
                progress = { (pager.currentPage + 1).toFloat() / cards.size },
                modifier = Modifier.fillMaxWidth(),
                color = Primary,
                trackColor = PrimaryContainer
            )
        }
        HorizontalPager(
            state = pager,
            key = { cards[it].hotspot.id },
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp),
            pageSpacing = 12.dp,
            verticalAlignment = Alignment.Top
        ) { page ->
            val card = cards[page]
            PracticeCardContent(card, onOpenSource = { onOpenSource(card.hotspot) })
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            TextButton(
                onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } },
                enabled = pager.currentPage > 0
            ) { Text("Предыдущая") }
            TextButton(
                onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } },
                enabled = pager.currentPage < cards.lastIndex
            ) { Text("Следующая") }
        }
    }
}

@Composable
private fun PracticeCardContent(card: PracticeCard, onOpenSource: () -> Unit) {
    val hotspot = card.hotspot
    val preview = remember(hotspot) {
        val firstHighlight = hotspot.code.indexOfFirst { it.highlighted }
        hotspot.code.drop((firstHighlight - 2).coerceIn(0, (hotspot.code.size - 7).coerceAtLeast(0))).take(7)
    }
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var showExplanation by rememberSaveable { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 4.dp)
            .elevatedCard().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(hotspot.title, style = MaterialTheme.typography.titleLarge, color = OnSurface)
        Text(
            "${hotspot.path} · строки ${preview.first().number}–${preview.last().number}",
            style = MonoSmall,
            color = OnSurfaceVariant
        )
        Text(card.task, style = MaterialTheme.typography.bodyLarge, color = OnSurface)
        CodeBlock(preview, hotspot.language) {
            scope.launch {
                clipboard.setClipEntry(ClipEntry(ClipData.newPlainText(hotspot.path, preview.joinToString("\n") { it.text })))
            }
        }
        OutlinedPillButton(
            text = if (showExplanation) "Скрыть разбор" else "Показать разбор",
            onClick = { showExplanation = !showExplanation }
        )
        if (showExplanation) {
            Text("Что разобрать", style = MaterialTheme.typography.titleMedium, color = OnSurface)
            val context = listOf(hotspot.description, hotspot.whyImportant).filter(String::isNotBlank).distinct()
            context.forEach { Text(it, color = OnSurfaceVariant) }
            Text(
                "Сверьте ответ с кодом. Назовите условие, от которого зависит поведение, и ожидаемый результат проверки.",
                color = OnSurfaceVariant
            )
        }
        TextButton(onClick = onOpenSource) { Text("Открыть строки кода") }
    }
}
