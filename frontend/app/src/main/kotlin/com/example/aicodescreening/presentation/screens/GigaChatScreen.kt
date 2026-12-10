package com.example.aicodescreening.presentation.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.aicodescreening.R
import com.example.aicodescreening.presentation.components.AppSwitch
import com.example.aicodescreening.presentation.components.AppTopBar
import com.example.aicodescreening.presentation.components.IconTile
import com.example.aicodescreening.presentation.components.PrimaryButton
import com.example.aicodescreening.presentation.components.SectionHeading
import com.example.aicodescreening.presentation.components.TitleWithCaption
import com.example.aicodescreening.presentation.theme.Background
import com.example.aicodescreening.presentation.theme.OnSurfaceVariant
import com.example.aicodescreening.presentation.theme.SecondaryContainer
import com.example.aicodescreening.presentation.theme.SurfaceContainerLow

@Composable
internal fun GigaChatScreen(
    status: String,
    checking: Boolean,
    enabled: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    onCheck: () -> Unit,
    onBack: () -> Unit
) {
    Column(Modifier.fillMaxSize().background(Background).navigationBarsPadding()) {
        AppTopBar(title = "GigaChat", onBack = onBack)
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SectionHeading("Подключение")
            Row(
                Modifier.fillMaxWidth().background(SurfaceContainerLow, RoundedCornerShape(16.dp)).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                IconTile(R.drawable.ic_sparkles, SecondaryContainer, iconSize = 20.dp)
                TitleWithCaption("GigaChat на сервере", status)
            }
            PrimaryButton(
                if (checking) "Проверяем подключение" else "Проверить подключение",
                R.drawable.ic_check, onCheck, large = false, loading = checking
            )
            SectionHeading("Вопросы для интервью")
            Column(
                Modifier.fillMaxWidth().background(SurfaceContainerLow, RoundedCornerShape(16.dp)).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AppSwitch(enabled, onEnabledChange)
                    TitleWithCaption("Дополнять вопросы с ИИ", "При серверном анализе Kotlin")
                }
                Text(
                    "При включении сервер передаёт GigaChat выбранные фрагменты кода публичного " +
                        "репозитория, роль и уровень кандидата. Если модель недоступна, отчёт " +
                        "сохранит вопросы по встроенным правилам.",
                    style = MaterialTheme.typography.bodySmall,
                    color = OnSurfaceVariant
                )
            }
        }
    }
}
