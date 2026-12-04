package com.example.aicodescreening.presentation.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.aicodescreening.R
import com.example.aicodescreening.model.AnalysisSettings
import com.example.aicodescreening.model.Roles
import com.example.aicodescreening.presentation.StartProblem
import com.example.aicodescreening.presentation.components.AppSwitch
import com.example.aicodescreening.presentation.components.AppTopBar
import com.example.aicodescreening.presentation.components.DrawableIcon
import com.example.aicodescreening.presentation.components.IconTile
import com.example.aicodescreening.presentation.components.LevelSelector
import com.example.aicodescreening.presentation.components.PrimaryButton
import com.example.aicodescreening.presentation.components.RoleDropdown
import com.example.aicodescreening.presentation.components.TitleWithCaption
import com.example.aicodescreening.presentation.theme.AICodeScreeningTheme
import com.example.aicodescreening.presentation.theme.Background
import com.example.aicodescreening.presentation.theme.ErrorColor
import com.example.aicodescreening.presentation.theme.OnSurface
import com.example.aicodescreening.presentation.theme.OnSurfaceVariant
import com.example.aicodescreening.presentation.theme.Outline
import com.example.aicodescreening.presentation.theme.OutlineVariant
import com.example.aicodescreening.presentation.theme.Primary
import com.example.aicodescreening.presentation.theme.SecondaryContainer
import com.example.aicodescreening.presentation.theme.SurfaceContainerLow

@Composable
fun NewAnalysisScreen(
    repositoryUrl: String,
    onRepositoryUrlChange: (String) -> Unit,
    settings: AnalysisSettings,
    onSettingsChange: (AnalysisSettings) -> Unit,
    problem: StartProblem?,
    onBack: (() -> Unit)?,
    onHistory: () -> Unit,
    onStart: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Background)
            .imePadding()
            .navigationBarsPadding()
    ) {
        AppTopBar(
            title = "Новый анализ",
            onBack = onBack,
            actionIcon = R.drawable.ic_history,
            actionDescription = "История анализов",
            onAction = onHistory
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Настройте контекст", style = MaterialTheme.typography.headlineSmall, color = OnSurface)
                Text(
                    "Роль и уровень задают рубрику навыков, по которой проверяется код.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = OnSurfaceVariant
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val urlError = problem != null && problem.message.isNotBlank()
                OutlinedTextField(
                    value = repositoryUrl,
                    onValueChange = onRepositoryUrlChange,
                    label = { Text("GitHub repository URL") },
                    placeholder = { Text("github.com/owner/repository") },
                    leadingIcon = { DrawableIcon(R.drawable.ic_search, 24.dp, tint = OnSurfaceVariant) },
                    singleLine = true,
                    isError = urlError,
                    supportingText = {
                        Text(
                            when {
                                urlError && problem?.example != null && !problem.message.contains(problem.example) ->
                                    "${problem.message}. Пример: ${problem.example}"
                                urlError -> problem?.message.orEmpty()
                                else -> "Публичные репозитории GitHub с Kotlin-кодом"
                            }
                        )
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Done,
                        autoCorrectEnabled = false
                    ),
                    colors = fieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                RoleDropdown(
                    role = settings.role,
                    roles = Roles.all,
                    onRoleChange = { onSettingsChange(settings.copy(role = it)) },
                    supportingText = "Направление, на которое проходит отбор"
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Уровень кандидата", style = MaterialTheme.typography.titleMedium, color = OnSurface)
                LevelSelector(settings.level, { onSettingsChange(settings.copy(level = it)) })
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfaceContainerLow, RoundedCornerShape(16.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                SettingRow(
                    icon = R.drawable.ic_file_text,
                    title = "Анализировать README",
                    caption = "Учесть описание и архитектуру",
                    checked = settings.analyzeReadme,
                    onCheckedChange = { onSettingsChange(settings.copy(analyzeReadme = it)) }
                )
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PrimaryButton(
                    text = "Запустить анализ",
                    icon = R.drawable.ic_star_circle,
                    onClick = onStart
                )
                Text(
                    "Обычно занимает 3–5 минут",
                    style = MaterialTheme.typography.bodySmall,
                    color = OnSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun SettingRow(
    icon: Int,
    title: String,
    caption: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        IconTile(icon, SecondaryContainer, iconSize = 20.dp)
        TitleWithCaption(title, caption)
        AppSwitch(checked, onCheckedChange)
    }
}

@Composable
internal fun fieldColors() = OutlinedTextFieldDefaults.colors(
    unfocusedBorderColor = Outline,
    focusedBorderColor = Primary,
    focusedLabelColor = Primary,
    cursorColor = Primary,
    unfocusedContainerColor = Background,
    focusedContainerColor = Background
)

@Preview(widthDp = 412, heightDp = 915)
@Composable
private fun NewAnalysisPreview() {
    AICodeScreeningTheme {
        NewAnalysisScreen(
            repositoryUrl = "github.com/alexdev/shop-android",
            onRepositoryUrlChange = {},
            settings = AnalysisSettings(),
            onSettingsChange = {},
            problem = null,
            onBack = {},
            onHistory = {},
            onStart = {}
        )
    }
}
