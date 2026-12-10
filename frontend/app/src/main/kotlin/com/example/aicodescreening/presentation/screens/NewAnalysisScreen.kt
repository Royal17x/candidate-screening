package com.example.aicodescreening.presentation.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.aicodescreening.R
import com.example.aicodescreening.BuildConfig
import com.example.aicodescreening.model.AnalysisSettings
import com.example.aicodescreening.model.Roles
import com.example.aicodescreening.presentation.StartProblem
import com.example.aicodescreening.presentation.components.AppSwitch
import com.example.aicodescreening.presentation.components.AppTopBar
import com.example.aicodescreening.presentation.components.DrawableIcon
import com.example.aicodescreening.presentation.components.IconTile
import com.example.aicodescreening.presentation.components.LevelSelector
import com.example.aicodescreening.presentation.components.OutlinedPillButton
import com.example.aicodescreening.presentation.components.PrimaryButton
import com.example.aicodescreening.presentation.components.RoleDropdown
import com.example.aicodescreening.presentation.components.TitleWithCaption
import com.example.aicodescreening.presentation.components.appTextFieldColors
import com.example.aicodescreening.presentation.theme.AICodeScreeningTheme
import com.example.aicodescreening.presentation.theme.Background
import com.example.aicodescreening.presentation.theme.ErrorColor
import com.example.aicodescreening.presentation.theme.OnSurface
import com.example.aicodescreening.presentation.theme.OnSurfaceVariant
import com.example.aicodescreening.presentation.theme.OnSecondaryContainer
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
    onInformation: () -> Unit,
    onStart: () -> Unit,
    onSettings: (() -> Unit)? = null,
    onAccount: (() -> Unit)? = null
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
                    "Роль и уровень задают рубрику навыков. Языки определяются по файлам репозитория.",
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
                        val serverMode = settings.requestsKotlinServer && BuildConfig.BACKEND_URL.isNotBlank()
                        Text(repositoryLinkHint(problem, serverMode))
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Done,
                        autoCorrectEnabled = false
                    ),
                    colors = appTextFieldColors(),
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
                if (BuildConfig.BACKEND_URL.isNotBlank() && Roles.supportsKotlinServer(settings.role)) {
                    SettingRow(
                        icon = R.drawable.ic_file_text,
                        title = "Серверный анализ Kotlin",
                        caption = "Для Kotlin Backend и Android. Выключите для анализа других языков на устройстве.",
                        checked = settings.useKotlinServer,
                        onCheckedChange = { onSettingsChange(settings.copy(useKotlinServer = it)) }
                    )
                }
            }

            Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PrimaryButton(
                    text = "Запустить анализ",
                    icon = R.drawable.ic_star_circle,
                    onClick = onStart
                )
                if (onSettings != null) {
                    OutlinedPillButton("Настройки анализа", onSettings, icon = R.drawable.ic_settings_2)
                }
                if (onAccount != null) {
                    OutlinedPillButton("Личный кабинет", onAccount)
                }
            }
        }
        IconButton(
            onClick = onInformation,
            modifier = Modifier
                .align(Alignment.End)
                .padding(end = 12.dp, bottom = 8.dp)
                .semantics { contentDescription = "О приложении" }
        ) {
            Box(
                modifier = Modifier.size(32.dp).background(SecondaryContainer, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "i",
                    modifier = Modifier.clearAndSetSemantics {},
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = OnSecondaryContainer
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

private fun repositoryLinkHint(problem: StartProblem?, useKotlinServer: Boolean): String {
    if (problem == null || problem.message.isBlank()) {
        return if (useKotlinServer) {
            "Публичные репозитории GitHub с Kotlin-кодом"
        } else {
            "Публичные репозитории GitHub"
        }
    }
    val example = problem.example
    if (example != null && !problem.message.contains(example)) {
        return "${problem.message}. Пример: $example"
    }
    return problem.message
}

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
            onInformation = {},
            onStart = {}
        )
    }
}
