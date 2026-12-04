package com.example.aicodescreening.presentation.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import com.example.aicodescreening.presentation.components.AppSwitch
import com.example.aicodescreening.presentation.components.AppTopBar
import com.example.aicodescreening.presentation.components.LevelSelector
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

@Composable
fun SettingsScreen(
    settings: AnalysisSettings,
    onSettingsChange: (AnalysisSettings) -> Unit,
    onBack: (() -> Unit)?,
    onSave: () -> Unit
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
            RoleDropdown(
                role = settings.role,
                roles = Roles.all,
                onRoleChange = { onSettingsChange(settings.copy(role = it)) }
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Уровень", style = MaterialTheme.typography.titleMedium, color = OnSurface)
                LevelSelector(settings.level, { onSettingsChange(settings.copy(level = it)) }, height = 44.dp)
            }

            SectionHeading("Факторы анализа", "Выберите, что учитывать в отчёте")
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Surface, RoundedCornerShape(16.dp))
                    .padding(8.dp)
            ) {
                val factors = settings.factors
                fun update(value: AnalysisFactors) = onSettingsChange(settings.copy(factors = value))
                FactorRow("Структура проекта", "Модули, слои и связи", factors.structure) { update(factors.copy(structure = it)) }
                FactorRow("Технологии и зависимости", "Стек, версии и риски", factors.technologies) { update(factors.copy(technologies = it)) }
                FactorRow("Ключевые участки по роли", "Релевантность вакансии", factors.roleHotspots) { update(factors.copy(roleHotspots = it)) }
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
        SettingsScreen(AnalysisSettings(), {}, {}, {})
    }
}
