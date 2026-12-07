package com.example.aicodescreening.presentation.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.aicodescreening.R
import com.example.aicodescreening.model.Analysis
import com.example.aicodescreening.model.Complexity
import com.example.aicodescreening.model.Hotspot
import com.example.aicodescreening.presentation.components.AppTopBar
import com.example.aicodescreening.presentation.components.DrawableIcon
import com.example.aicodescreening.presentation.components.EmptyState
import com.example.aicodescreening.presentation.components.IconTile
import com.example.aicodescreening.presentation.components.MetadataChip
import com.example.aicodescreening.presentation.components.RoleChip
import com.example.aicodescreening.presentation.components.appTextFieldColors
import com.example.aicodescreening.presentation.components.complexityColors
import com.example.aicodescreening.presentation.components.elevatedCard
import com.example.aicodescreening.presentation.placesWord
import com.example.aicodescreening.presentation.roleDirection
import com.example.aicodescreening.presentation.theme.AICodeScreeningTheme
import com.example.aicodescreening.presentation.theme.Background
import com.example.aicodescreening.presentation.theme.MonoSmall
import com.example.aicodescreening.presentation.theme.OnSecondaryContainer
import com.example.aicodescreening.presentation.theme.OnSurface
import com.example.aicodescreening.presentation.theme.OnSurfaceVariant
import com.example.aicodescreening.presentation.theme.OutlineVariant
import com.example.aicodescreening.presentation.theme.PrimaryContainer
import com.example.aicodescreening.presentation.theme.SecondaryContainer
import com.example.aicodescreening.presentation.theme.SurfaceContainer
import com.example.aicodescreening.preview.SampleData

enum class PlacesFilter(val title: String) { ALL("Все"), ROLE("По роли"), COMPLEX("Сложные") }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlacesScreen(
    analysis: Analysis,
    initialFilter: PlacesFilter,
    startWithSearch: Boolean,
    onBack: () -> Unit,
    onOpen: (Hotspot) -> Unit
) {
    val result = analysis.result ?: return
    var filter by rememberSaveable { mutableStateOf(initialFilter) }
    var searchVisible by rememberSaveable { mutableStateOf(startWithSearch) }
    var query by rememberSaveable { mutableStateOf("") }

    val visible = visibleHotspots(result.hotspots, filter, query)

    Column(Modifier.fillMaxSize().background(Background)) {
        AppTopBar(
            title = "Ключевые места",
            onBack = onBack,
            actionIcon = R.drawable.ic_search,
            actionDescription = "Поиск",
            onAction = { searchVisible = !searchVisible }
        )
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            "${result.hotspots.size} ${placesWord(result.hotspots.size)} кода",
                            style = MaterialTheme.typography.titleLarge,
                            color = OnSurface
                        )
                        Text(
                            "${roleDirection(analysis.role)} · ${analysis.level.title}",
                            style = MaterialTheme.typography.bodySmall,
                            color = OnSurfaceVariant
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(SurfaceContainer)
                            .clickable(role = Role.Button) { searchVisible = !searchVisible },
                        contentAlignment = Alignment.Center
                    ) {
                        DrawableIcon(R.drawable.ic_search, 24.dp)
                    }
                }
            }
            if (searchVisible) {
                item {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("Название, файл или тема") },
                        singleLine = true,
                        leadingIcon = { DrawableIcon(R.drawable.ic_search, 24.dp, tint = OnSurfaceVariant) },
                        colors = appTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PlacesFilter.entries.forEach { item ->
                        FilterChip(item.title, selected = item == filter) { filter = item }
                    }
                }
            }
            if (visible.isEmpty()) {
                item { EmptyState(if (filter == PlacesFilter.COMPLEX) "Участков высокой сложности нет" else "Ничего не найдено") }
            }
            items(visible, key = { it.id }) { hotspot ->
                HotspotCard(hotspot) { onOpen(hotspot) }
            }
        }
    }
}

@Composable
private fun FilterChip(text: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    Row(
        modifier = Modifier
            .height(32.dp)
            .clip(shape)
            .then(if (selected) Modifier.background(SecondaryContainer) else Modifier.border(1.dp, OutlineVariant, shape))
            .clickable(role = Role.Checkbox, onClick = onClick)
            .padding(start = if (selected) 8.dp else 16.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (selected) DrawableIcon(R.drawable.ic_selected_check, 18.dp)
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) OnSecondaryContainer else OnSurfaceVariant
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HotspotCard(hotspot: Hotspot, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .elevatedCard()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            IconTile(R.drawable.ic_braces, PrimaryContainer, iconSize = 21.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(hotspot.title, style = MaterialTheme.typography.titleMedium, color = OnSurface)
                Text(
                    hotspot.path,
                    style = MonoSmall,
                    color = OnSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            DrawableIcon(R.drawable.ic_chevron_open, 24.dp)
        }
        Text(
            hotspot.description,
            style = MaterialTheme.typography.bodySmall,
            color = OnSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val (container, content) = complexityColors(hotspot.complexity)
            MetadataChip("Сложность: ${hotspot.complexity.title}", container, content)
            RoleChip("По роли: ${hotspot.roleRelevance}%")
        }
    }
}

private fun visibleHotspots(hotspots: List<Hotspot>, filter: PlacesFilter, query: String): List<Hotspot> {
    val matches = hotspots.filter { hotspot ->
        val matchesFilter = when (filter) {
            PlacesFilter.ALL -> true
            PlacesFilter.ROLE -> hotspot.roleRelevance >= 80
            PlacesFilter.COMPLEX -> hotspot.complexity == Complexity.HIGH
        }
        val matchesSearch = query.isBlank() ||
            hotspot.title.contains(query, ignoreCase = true) ||
            hotspot.path.contains(query, ignoreCase = true) ||
            hotspot.description.contains(query, ignoreCase = true)
        matchesFilter && matchesSearch
    }
    return if (filter == PlacesFilter.ROLE) {
        matches.sortedByDescending { it.roleRelevance }
    } else {
        matches
    }
}

@Preview(widthDp = 412, heightDp = 915)
@Composable
private fun PlacesPreview() {
    AICodeScreeningTheme {
        PlacesScreen(
            analysis = SampleData.completed,
            initialFilter = PlacesFilter.ALL,
            startWithSearch = false,
            onBack = {},
            onOpen = {}
        )
    }
}
