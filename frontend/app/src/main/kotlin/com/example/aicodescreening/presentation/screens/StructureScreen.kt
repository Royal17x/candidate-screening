package com.example.aicodescreening.presentation.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.aicodescreening.R
import com.example.aicodescreening.model.Analysis
import com.example.aicodescreening.model.Entry
import com.example.aicodescreening.model.Hotspot
import com.example.aicodescreening.presentation.components.AppTopBar
import com.example.aicodescreening.presentation.components.DrawableIcon
import com.example.aicodescreening.presentation.components.MetadataChip
import com.example.aicodescreening.presentation.components.elevatedCard
import com.example.aicodescreening.presentation.theme.AICodeScreeningTheme
import com.example.aicodescreening.presentation.theme.Background
import com.example.aicodescreening.presentation.theme.MonoMedium
import com.example.aicodescreening.presentation.theme.OnPrimaryContainer
import com.example.aicodescreening.presentation.theme.OnSurface
import com.example.aicodescreening.presentation.theme.OnSurfaceVariant
import com.example.aicodescreening.presentation.theme.Primary
import com.example.aicodescreening.presentation.theme.PrimaryContainer
import com.example.aicodescreening.presentation.theme.SurfaceContainer
import com.example.aicodescreening.preview.SampleData

private val codeExtensions = setOf(
    "kt", "kts", "java", "ts", "tsx", "js", "jsx", "mjs", "vue", "svelte", "py", "go", "rs", "cs",
    "swift", "dart", "rb", "php", "cpp", "c", "h", "scala", "sql", "sh"
)

private class TreeNode(
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val size: Long
) {
    val children = sortedMapOf<String, TreeNode>()
}

private data class TreeRow(val node: TreeNode, val depth: Int)

private fun buildTree(entries: List<Entry>): TreeNode {
    val root = TreeNode(name = "", path = "", isDirectory = true, size = 0)
    for (entry in entries.sortedBy { it.path }) {
        val parts = entry.path.split('/').filter { it.isNotEmpty() }
        var parent = root
        var nodePath = ""
        for ((index, name) in parts.withIndex()) {
            val isEntry = index == parts.lastIndex
            nodePath = if (nodePath.isEmpty()) name else "$nodePath/$name"
            parent = parent.children.getOrPut(name) {
                TreeNode(
                    name = name,
                    path = nodePath,
                    isDirectory = !isEntry || entry.isDirectory,
                    size = if (isEntry) entry.size else 0
                )
            }
        }
    }
    return root
}

private fun appendVisibleRows(node: TreeNode, expanded: Set<String>, depth: Int, rows: MutableList<TreeRow>) {
    // Сначала папки, затем файлы.
    val ordered = node.children.values.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
    for (child in ordered) {
        rows += TreeRow(child, depth)
        if (child.isDirectory && child.path in expanded) {
            appendVisibleRows(child, expanded, depth + 1, rows)
        }
    }
}

@Composable
fun StructureScreen(analysis: Analysis, onBack: () -> Unit, onOpenHotspot: (Hotspot) -> Unit) {
    val result = analysis.result ?: return
    val tree = remember(result.entries) { buildTree(result.entries) }
    val hotspotsByPath = remember(result.hotspots) { result.hotspots.associateBy { it.path } }
    val initiallyExpanded = remember(result) {
        val keyDirs = result.hotspots.flatMap { h ->
            val parts = h.path.split('/')
            (1 until parts.size).map { parts.take(it).joinToString("/") }
        }
        (keyDirs + tree.children.values.filter { it.isDirectory }.take(3).map { it.path }).toSet()
    }
    var expanded by rememberSaveable { mutableStateOf(initiallyExpanded) }
    var selected by rememberSaveable { mutableStateOf(result.hotspots.firstOrNull()?.path) }
    val rows = remember(tree, expanded) {
        val visibleRows = mutableListOf<TreeRow>()
        appendVisibleRows(tree, expanded, depth = 0, rows = visibleRows)
        visibleRows
    }
    val totalSize = formatSize(result.metrics.sizeBytes)

    Column(Modifier.fillMaxSize().background(Background)) {
        AppTopBar(title = "Структура проекта", onBack = onBack)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(analysis.repository.name, style = MaterialTheme.typography.titleLarge, color = OnSurface)
                Text(
                    "${result.metrics.files} файлов · ${result.metrics.directories} папок · $totalSize",
                    style = MaterialTheme.typography.bodySmall,
                    color = OnSurfaceVariant
                )
            }
            analysis.repository.branch?.let { MetadataChip(it, PrimaryContainer, OnPrimaryContainer) }
        }
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 16.dp)
                .elevatedCard(),
            contentPadding = PaddingValues(8.dp)
        ) {
            items(rows, key = { it.node.path }) { row ->
                val node = row.node
                val hotspot = hotspotsByPath[node.path]
                val isSelected = node.path == selected
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(29.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isSelected) PrimaryContainer else androidx.compose.ui.graphics.Color.Transparent)
                        .clickable {
                            if (node.isDirectory) {
                                expanded = if (node.path in expanded) expanded - node.path else expanded + node.path
                            } else {
                                selected = node.path
                            }
                        }
                        .padding(start = 8.dp + (18 * row.depth).dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    if (node.isDirectory) {
                        DrawableIcon(
                            if (node.path in expanded) R.drawable.ic_chevron_down else R.drawable.ic_chevron_right,
                            16.dp
                        )
                        DrawableIcon(R.drawable.ic_folder, 18.dp)
                    } else {
                        Spacer(Modifier.width(16.dp))
                        val ext = node.name.substringAfterLast('.', "").lowercase()
                        DrawableIcon(
                            if (ext in codeExtensions) R.drawable.ic_file_code_2 else R.drawable.ic_attach_file,
                            18.dp,
                            tint = OnSurfaceVariant
                        )
                    }
                    Text(
                        node.name,
                        style = MonoMedium,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) OnPrimaryContainer else OnSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    when {
                        isSelected -> MetadataChip("выбрано", PrimaryContainer, OnPrimaryContainer)
                        hotspot != null -> MetadataChip("${hotspot.roleRelevance}% роли", SurfaceContainer, OnSurfaceVariant)
                    }
                }
            }
        }

        val selectedNode = selected?.let { path -> result.entries.firstOrNull { it.path == path } }
        if (selectedNode != null) {
            val hotspot = hotspotsByPath[selectedNode.path]
            Row(
                modifier = Modifier
                    .padding(16.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(PrimaryContainer)
                    .then(if (hotspot != null) Modifier.clickable { onOpenHotspot(hotspot) } else Modifier)
                    .padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DrawableIcon(R.drawable.ic_file_code_2, 22.dp, tint = Primary)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        selectedNode.path.substringAfterLast('/'),
                        style = MaterialTheme.typography.titleMedium,
                        color = OnPrimaryContainer
                    )
                    Text(
                        hotspot?.let { "${it.title}: ${it.description}" }
                            ?: "${selectedNode.path} · ${formatSize(selectedNode.size)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = OnSurfaceVariant
                    )
                }
                if (hotspot != null) DrawableIcon(R.drawable.ic_chevron_open, 24.dp)
            }
        } else {
            Spacer(Modifier.height(16.dp))
        }
    }
}

internal fun formatSize(bytes: Long): String = when {
    bytes >= 1_000_000 -> "%.1f MB".format(bytes / 1_000_000.0)
    bytes >= 1_000 -> "${bytes / 1_000} KB"
    else -> "$bytes B"
}

@Preview(widthDp = 412, heightDp = 915)
@Composable
private fun StructurePreview() {
    AICodeScreeningTheme { StructureScreen(SampleData.completed, {}, {}) }
}
