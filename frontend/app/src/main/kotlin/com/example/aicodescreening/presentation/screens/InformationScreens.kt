package com.example.aicodescreening.presentation.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.aicodescreening.BuildConfig
import com.example.aicodescreening.R
import com.example.aicodescreening.model.ThemeMode
import com.example.aicodescreening.presentation.components.AppTopBar
import com.example.aicodescreening.presentation.components.OutlinedPillButton
import com.example.aicodescreening.presentation.components.SectionHeading
import com.example.aicodescreening.presentation.components.elevatedCard
import com.example.aicodescreening.presentation.theme.Background
import com.example.aicodescreening.presentation.theme.OnSurface
import com.example.aicodescreening.presentation.theme.OnSurfaceVariant

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AboutScreen(
    themeMode: ThemeMode,
    onThemeChange: (ThemeMode) -> Unit,
    onPrivacy: () -> Unit,
    onBack: () -> Unit
) {
    InformationPage("О приложении", onBack) {
        SectionHeading("AI Code Screening", "Версия ${BuildConfig.VERSION_NAME}")
        Column(
            modifier = Modifier.fillMaxWidth().elevatedCard().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Тема оформления", style = MaterialTheme.typography.titleMedium, color = OnSurface)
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
        OutlinedPillButton("Политика конфиденциальности", onClick = onPrivacy, icon = R.drawable.ic_file_text)
    }
}

@Composable
fun PrivacyScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val blocks = remember(context) {
        context.assets.open("privacy_policy_ru.md").bufferedReader(Charsets.UTF_8).use { it.readText() }
            .split("\n\n")
            .map(String::trim)
            .filter { it.isNotEmpty() && !it.startsWith("# ") }
    }
    InformationPage("Конфиденциальность", onBack) {
        for (block in blocks) {
            if (block.startsWith("## ")) {
                PolicyHeading(block.removePrefix("## "))
            } else {
                PolicyText(block)
            }
        }
        if (BuildConfig.BACKEND_URL.isNotBlank()) {
            PolicyHeading("Серверный анализ")
            PolicyText(
                "Когда вы включаете серверный анализ, настроенный сервер получает ссылку на репозиторий, " +
                    "роль, уровень и параметры проверки. Приложение получает от сервера отчёт. " +
                    "Порядок хранения и удаления данных на сервере уточняется у оператора сборки."
            )
        }
        if (BuildConfig.LLM_API_KEY.isNotBlank()) {
            PolicyHeading("Дополнение отчёта через Anthropic")
            PolicyText(
                "Если в сборке включено дополнение отчёта, Anthropic получает имя публичного репозитория, " +
                    "роль и уровень, найденные технологии, черновое резюме, выбранные фрагменты кода " +
                    "и выдержку из README, если выбран его анализ."
            )
        }
        PolicyHeading("Разработчик и контакты")
        if (BuildConfig.PRIVACY_OPERATOR.isNotBlank()) PolicyText(BuildConfig.PRIVACY_OPERATOR)
        if (BuildConfig.PRIVACY_CONTACT.isNotBlank()) {
            SelectionContainer { PolicyText(BuildConfig.PRIVACY_CONTACT) }
        } else {
            PolicyText("Контакт ответственного за обработку данных будет указан перед публикацией.")
        }
        if (BuildConfig.PRIVACY_POLICY_URL.isNotBlank()) {
            OutlinedPillButton(
                "Открыть в браузере",
                onClick = { uriHandler.openUri(BuildConfig.PRIVACY_POLICY_URL) },
                icon = R.drawable.ic_file_text
            )
        }
    }
}

@Composable
private fun InformationPage(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().background(Background).navigationBarsPadding()) {
        AppTopBar(title, onBack = onBack)
        Column(
            modifier = Modifier.fillMaxWidth().weight(1f)
                .verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            content()
        }
    }
}

@Composable
private fun PolicyHeading(text: String) {
    Text(text, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium, color = OnSurface)
}

@Composable
private fun PolicyText(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = OnSurfaceVariant)
}
