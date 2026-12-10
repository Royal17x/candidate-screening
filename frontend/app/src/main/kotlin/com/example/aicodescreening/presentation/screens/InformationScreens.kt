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
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import com.example.aicodescreening.BuildConfig
import com.example.aicodescreening.model.ThemeMode
import com.example.aicodescreening.presentation.components.AppTopBar
import com.example.aicodescreening.presentation.components.SectionHeading
import com.example.aicodescreening.presentation.components.elevatedCard
import com.example.aicodescreening.presentation.theme.Background
import com.example.aicodescreening.presentation.theme.OnSurface
import com.example.aicodescreening.presentation.theme.OnSurfaceVariant
import com.example.aicodescreening.presentation.theme.Primary

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AboutScreen(
    themeMode: ThemeMode,
    onThemeChange: (ThemeMode) -> Unit,
    onPrivacy: () -> Unit,
    onTerms: () -> Unit,
    onBack: () -> Unit
) {
    InformationPage("О приложении", onBack) {
        SectionHeading("AI Code Screening", "Версия ${BuildConfig.VERSION_NAME}")
        DocumentText("Анализ публичных репозиториев GitHub и подготовка вопросов для технического интервью.")
        Column {
            DocumentLink("Политика конфиденциальности", BuildConfig.PRIVACY_POLICY_URL, onPrivacy)
            DocumentLink("Пользовательское соглашение", BuildConfig.TERMS_URL, onTerms)
        }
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
    }
}

@Composable
private fun DocumentLink(title: String, publicUrl: String, onOpenLocal: () -> Unit) {
    val uriHandler = LocalUriHandler.current
    val link = LinkAnnotation.Clickable(
        tag = title,
        styles = TextLinkStyles(style = SpanStyle(color = Primary, textDecoration = TextDecoration.Underline))
    ) {
        if (publicUrl.isBlank()) {
            onOpenLocal()
        } else {
            try {
                uriHandler.openUri(publicUrl)
            } catch (_: IllegalArgumentException) {
                onOpenLocal()
            }
        }
    }
    Text(
        text = buildAnnotatedString { withLink(link) { append(title) } },
        modifier = Modifier.padding(vertical = 8.dp),
        style = MaterialTheme.typography.bodyLarge
    )
}

@Composable
fun PrivacyScreen(onBack: () -> Unit) {
    DocumentPage("Конфиденциальность", "privacy_policy_ru.md", onBack) {
        if (BuildConfig.BACKEND_URL.isNotBlank()) {
            DocumentHeading("Серверный анализ")
            DocumentText(
                "Когда вы включаете серверный анализ, настроенный сервер получает ссылку на репозиторий, " +
                    "роль, уровень и параметры проверки. Приложение получает от сервера отчёт. " +
                    "Порядок хранения и удаления данных на сервере уточняется у оператора сборки."
            )
        }
        if (BuildConfig.LLM_API_KEY.isNotBlank()) {
            DocumentHeading("Дополнение отчёта через Anthropic")
            DocumentText(
                "Если в сборке включено дополнение отчёта, Anthropic получает имя публичного репозитория, " +
                    "роль и уровень, найденные технологии, черновое резюме, выбранные фрагменты кода " +
                    "и выдержку из README, если выбран его анализ."
            )
        }
    }
}

@Composable
fun TermsScreen(onBack: () -> Unit) {
    DocumentPage("Соглашение", "terms_of_use_ru.md", onBack)
}

@Composable
private fun DocumentPage(
    title: String,
    assetName: String,
    onBack: () -> Unit,
    additionalSections: @Composable () -> Unit = {}
) {
    val context = LocalContext.current
    val blocks = remember(context, assetName) {
        context.assets.open(assetName).bufferedReader(Charsets.UTF_8).use { it.readText() }
            .split("\n\n")
            .map(String::trim)
            .filter { it.isNotEmpty() && !it.startsWith("# ") }
    }
    InformationPage(title, onBack) {
        for (block in blocks) {
            if (block.startsWith("## ")) {
                DocumentHeading(block.removePrefix("## "))
            } else {
                DocumentText(block)
            }
        }
        additionalSections()
        DocumentHeading("Разработчик и контакты")
        if (BuildConfig.PRIVACY_OPERATOR.isNotBlank()) DocumentText(BuildConfig.PRIVACY_OPERATOR)
        if (BuildConfig.PRIVACY_CONTACT.isNotBlank()) {
            SelectionContainer { DocumentText(BuildConfig.PRIVACY_CONTACT) }
        } else {
            DocumentText("Контакт разработчика будет указан перед публикацией.")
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
private fun DocumentHeading(text: String) {
    Text(text, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium, color = OnSurface)
}

@Composable
private fun DocumentText(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = OnSurfaceVariant)
}
