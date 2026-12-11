package com.example.aicodescreening.presentation.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.aicodescreening.R
import com.example.aicodescreening.model.AnalysisFactors
import com.example.aicodescreening.model.AnalysisSettings
import com.example.aicodescreening.model.Roles
import com.example.aicodescreening.model.ThemeMode
import com.example.aicodescreening.presentation.components.AppSwitch
import com.example.aicodescreening.presentation.components.AppTopBar
import com.example.aicodescreening.presentation.components.LevelSelector
import com.example.aicodescreening.presentation.components.OutlinedPillButton
import com.example.aicodescreening.presentation.components.PrimaryButton
import com.example.aicodescreening.presentation.components.RoleDropdown
import com.example.aicodescreening.presentation.components.SectionHeading
import com.example.aicodescreening.presentation.components.TitleWithCaption
import com.example.aicodescreening.presentation.theme.AICodeScreeningTheme
import com.example.aicodescreening.presentation.theme.Background
import com.example.aicodescreening.presentation.theme.OnPrimary
import com.example.aicodescreening.presentation.theme.OnSurface
import com.example.aicodescreening.presentation.theme.OnSurfaceVariant
import com.example.aicodescreening.presentation.theme.Primary
import com.example.aicodescreening.presentation.theme.Surface
import com.example.aicodescreening.presentation.theme.SurfaceContainerLow

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: AnalysisSettings,
    onSettingsChange: (AnalysisSettings) -> Unit,
    themeMode: ThemeMode,
    onThemeChange: (ThemeMode) -> Unit,
    onBack: (() -> Unit)?,
    onSave: () -> Unit,
    onGigaChat: (() -> Unit)? = null
) {
    Column(
        Modifier
            .fillMaxSize()
            .background(Background)
            .imePadding()
    ) {
        AppTopBar(title = "Настройки анализа", onBack = onBack)
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SectionHeading("Тема оформления")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (mode in ThemeMode.entries) {
                        FilterChip(
                            selected = mode == themeMode,
                            onClick = { onThemeChange(mode) },
                            label = { Text(mode.title) }
                        )
                    }
                }
            }

            RoleDropdown(
                role = settings.role,
                roles = Roles.all,
                onRoleChange = { onSettingsChange(settings.copy(role = it)) }
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Уровень", style = MaterialTheme.typography.titleMedium, color = OnSurface)
                LevelSelector(
                    level = settings.level,
                    onChange = { level -> onSettingsChange(settings.copy(level = level)) },
                    height = 44.dp
                )
            }

            SectionHeading("Факторы анализа", "Выберите, что учитывать в отчёте")
            AnalysisFactorsCard(settings.factors) { factors ->
                onSettingsChange(settings.copy(factors = factors))
            }

            SectionHeading("Источник и доступ")
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfaceContainerLow, RoundedCornerShape(16.dp))
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                SwitchRow("Анализировать README", "Учитывать описание и решения", settings.analyzeReadme) {
                    onSettingsChange(settings.copy(analyzeReadme = it))
                }
            }

            onGigaChat?.let {
                SectionHeading("Искусственный интеллект")
                OutlinedPillButton("GigaChat", it, icon = R.drawable.ic_sparkles)
            }

            Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                PrimaryButton("Сохранить настройки", R.drawable.ic_check, onSave, large = false)
                Text(
                    "Применится к следующему анализу",
                    style = MaterialTheme.typography.bodySmall,
                    color = OnSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun AnalysisFactorsCard(factors: AnalysisFactors, onChange: (AnalysisFactors) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Surface, RoundedCornerShape(16.dp))
            .padding(8.dp)
    ) {
        FactorRow(
            title = "Структура проекта",
            caption = "Модули, слои и связи",
            checked = factors.structure,
            onChange = { checked -> onChange(factors.copy(structure = checked)) }
        )
        FactorRow(
            title = "Технологии и зависимости",
            caption = "Стек, версии и риски",
            checked = factors.technologies,
            onChange = { checked -> onChange(factors.copy(technologies = checked)) }
        )
        FactorRow(
            title = "Ключевые участки по роли",
            caption = "Релевантность вакансии",
            checked = factors.roleHotspots,
            onChange = { checked -> onChange(factors.copy(roleHotspots = checked)) }
        )
    }
}

@Composable
private fun FactorRow(title: String, caption: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = onChange,
            colors = CheckboxDefaults.colors(checkedColor = Primary, checkmarkColor = OnPrimary)
        )
        TitleWithCaption(title, caption)
    }
}

@Composable
private fun SwitchRow(title: String, caption: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        AppSwitch(checked, onChange)
        TitleWithCaption(title, caption)
    }
}

@Preview(widthDp = 412, heightDp = 915)
@Composable
private fun SettingsPreview() {
    AICodeScreeningTheme {
        SettingsScreen(
            settings = AnalysisSettings(),
            onSettingsChange = {},
            themeMode = ThemeMode.SYSTEM,
            onThemeChange = {},
            onBack = {},
            onSave = {}
        )
    }
}
