package com.example.aicodescreening.presentation.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.aicodescreening.R
import com.example.aicodescreening.model.InterviewDecision
import com.example.aicodescreening.model.Level
import com.example.aicodescreening.presentation.components.AppTopBar
import com.example.aicodescreening.presentation.components.EmptyState
import com.example.aicodescreening.presentation.components.IconTile
import com.example.aicodescreening.presentation.components.MetadataChip
import com.example.aicodescreening.presentation.components.elevatedCard
import com.example.aicodescreening.presentation.theme.AICodeScreeningTheme
import com.example.aicodescreening.presentation.theme.Background
import com.example.aicodescreening.presentation.theme.ErrorColor
import com.example.aicodescreening.presentation.theme.OnSuccessContainer
import com.example.aicodescreening.presentation.theme.OnSurface
import com.example.aicodescreening.presentation.theme.OnSurfaceVariant
import com.example.aicodescreening.presentation.theme.Primary
import com.example.aicodescreening.presentation.theme.PrimaryContainer
import com.example.aicodescreening.presentation.theme.SuccessContainer
import com.example.aicodescreening.presentation.theme.SurfaceContainer
import com.example.aicodescreening.storage.HistoryItem
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** История сохранённых отчётов и заметок интервьюера. */
@Composable
fun HistoryScreen(
    items: List<HistoryItem>,
    onBack: () -> Unit,
    onOpen: (HistoryItem) -> Unit,
    onAnswers: (HistoryItem) -> Unit,
    onDelete: (HistoryItem) -> Unit,
    onRepeat: (HistoryItem) -> Unit,
    synced: Boolean = false
) {
    var pendingDelete by rememberSaveable { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().background(Background)) {
        AppTopBar(title = "Репозитории", onBack = onBack)
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                Text(
                    if (synced) "Отчёты и заметки доступны после входа на другом устройстве."
                    else "История гостя хранится на этом устройстве.",
                    style = MaterialTheme.typography.bodySmall,
                    color = OnSurfaceVariant,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }
            if (items.isEmpty()) item { EmptyState("Здесь появятся завершённые анализы") }
            items(items, key = { it.id }) { item ->
                HistoryRow(
                    item,
                    onOpen = { onOpen(item) },
                    onAnswers = { onAnswers(item) },
                    onDelete = { pendingDelete = item.id },
                    onRepeat = { onRepeat(item) }
                )
            }
        }
    }
    val target = items.firstOrNull { it.id == pendingDelete }
    if (target != null) {
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Удалить отчёт?") },
            text = {
                val location = if (synced) "из облачной истории аккаунта" else "с устройства"
                Text("Отчёт ${target.repository} и заметки к нему будут удалены $location.")
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = null
                    onDelete(target)
                }) { Text("Удалить", color = ErrorColor) }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Отмена", color = Primary) } }
        )
    }
}

@Composable
private fun HistoryRow(
    item: HistoryItem,
    onOpen: () -> Unit,
    onAnswers: () -> Unit,
    onDelete: () -> Unit,
    onRepeat: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .elevatedCard()
            .clickable(role = Role.Button, onClick = onOpen)
            .padding(start = 12.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        IconTile(R.drawable.ic_github, PrimaryContainer, iconSize = 21.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                item.repository,
                style = MaterialTheme.typography.titleMedium,
                color = OnSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                listOfNotNull(formatDate(item.createdAt), item.shortSha?.let { "коммит $it" }).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = OnSurfaceVariant
            )
            Text("${item.role} · ${item.level.title}", style = MaterialTheme.typography.bodySmall, color = OnSurfaceVariant)
            if (item.plannedQuestions > 0) {
                Text(
                    "Оценено ${item.assessedAnswers} из ${item.plannedQuestions}",
                    style = MaterialTheme.typography.bodySmall,
                    color = OnSurfaceVariant
                )
            }
            if (item.decision != InterviewDecision.UNDECIDED) {
                Text(item.decision.title, style = MaterialTheme.typography.bodySmall, color = OnSurface)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (item.totalSkills > 0) {
                    MetadataChip("Навыки: ${item.confirmedSkills}/${item.totalSkills}", SuccessContainer, OnSuccessContainer)
                }
                if (item.notesCount > 0) MetadataChip("Заметок: ${item.notesCount}", SurfaceContainer, OnSurfaceVariant)
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            TextButton(onClick = onAnswers) { Text("Ответы", color = Primary) }
            TextButton(onClick = onRepeat) { Text("Повторить", color = Primary) }
            TextButton(onClick = onDelete) { Text("Удалить", color = ErrorColor) }
        }
    }
}

private fun formatDate(iso: String): String? = runCatching {
    DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm").withZone(ZoneId.systemDefault()).format(Instant.parse(iso))
}.getOrNull()

@Preview(widthDp = 412, heightDp = 915)
@Composable
private fun HistoryPreview() {
    AICodeScreeningTheme {
        val report = HistoryItem(
            id = "1",
            repository = "alexdev/shop-android",
            shortSha = "3f9c2ab",
            role = "Android-разработчик",
            level = Level.MIDDLE,
            createdAt = "2026-11-19T10:00:00Z",
            confirmedSkills = 5,
            totalSkills = 8,
            notesCount = 2
        )
        HistoryScreen(
            items = listOf(report),
            onBack = {},
            onOpen = {},
            onAnswers = {},
            onDelete = {},
            onRepeat = {}
        )
    }
}
