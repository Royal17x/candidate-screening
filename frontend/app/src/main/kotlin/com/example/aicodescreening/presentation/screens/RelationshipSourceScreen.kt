package com.example.aicodescreening.presentation.screens

import android.content.ClipData
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.example.aicodescreening.R
import com.example.aicodescreening.model.CodeFragment
import com.example.aicodescreening.model.RepositoryInfo
import com.example.aicodescreening.presentation.components.AppTopBar
import com.example.aicodescreening.presentation.components.CodeBlock
import com.example.aicodescreening.presentation.components.OutlinedPillButton
import com.example.aicodescreening.presentation.theme.Background
import com.example.aicodescreening.presentation.theme.MonoSmall
import com.example.aicodescreening.presentation.theme.OnSurfaceVariant
import com.example.aicodescreening.presentation.theme.Primary
import kotlinx.coroutines.launch

@Composable
internal fun RelationshipSourceScreen(
    repository: RepositoryInfo,
    fragment: CodeFragment,
    target: Boolean,
    onBack: () -> Unit,
    onCopied: (String) -> Unit
) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current
    Column(Modifier.fillMaxSize().background(Background).navigationBarsPadding()) {
        AppTopBar(title = if (target) "Связанный файл" else "Исходный файл", onBack = onBack)
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(fragment.path, style = MonoSmall, color = Primary)
            val lines = if (fragment.startLine == fragment.endLine) "Строка ${fragment.startLine}"
                else "Строки ${fragment.startLine}–${fragment.endLine}"
            Text(lines, style = MaterialTheme.typography.bodyMedium, color = OnSurfaceVariant)
            CodeBlock(fragment.code, fragment.language) {
                scope.launch {
                    val code = fragment.code.joinToString("\n") { it.text }
                    clipboard.setClipEntry(ClipEntry(ClipData.newPlainText(fragment.path, code)))
                    onCopied("Код скопирован")
                }
            }
            OutlinedPillButton(
                "Открыть файл на GitHub",
                onClick = { uriHandler.openUri(repository.fileUrl(fragment.path, fragment.startLine, fragment.endLine)) },
                icon = R.drawable.ic_github
            )
        }
    }
}
