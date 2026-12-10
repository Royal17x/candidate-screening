package com.example.aicodescreening.presentation.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.aicodescreening.presentation.AccountState
import com.example.aicodescreening.presentation.components.AppTopBar
import com.example.aicodescreening.presentation.components.OutlinedPillButton
import com.example.aicodescreening.presentation.components.PrimaryButton
import com.example.aicodescreening.presentation.theme.Background

@Composable
internal fun PersonalGigaChatScreen(state: AccountState, onBack: () -> Unit, onConsent: () -> Unit) {
    val configuration = state.gigaChat
    var key by remember { mutableStateOf("") }
    val types = mapOf(
        "GIGACHAT_API_PERS" to "Физлицо",
        "GIGACHAT_API_B2B" to "ИП или организация · предоплата",
        "GIGACHAT_API_CORP" to "ИП или организация · постоплата"
    )
    var scope by remember(configuration?.scope) { mutableStateOf(configuration?.scope ?: types.keys.first()) }
    Column(Modifier.fillMaxSize().background(Background).imePadding()) {
        AppTopBar(title = "Личный ключ GigaChat", onBack = onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (configuration?.scope != null) {
                Text("Подключён · ${types[configuration.scope]}", style = MaterialTheme.typography.titleMedium)
                Text("Токенов использовано в приложении: ${configuration.usedTokens}")
                OutlinedPillButton("Использовать в анализе", onConsent)
                OutlinedPillButton("Отключить ключ", state::disconnectGigaChat)
            }
            if (configuration?.available == true) {
                Text("Ключ авторизации из Сбер Studio", style = MaterialTheme.typography.titleMedium)
                PasswordField(key, { key = it }, "Ключ авторизации")
                types.forEach { (id, label) ->
                    FilterChip(selected = scope == id, onClick = { scope = id }, label = { Text(label) })
                }
                PrimaryButton(
                    "Проверить и сохранить", null,
                    onClick = { state.connectGigaChat(key, scope); key = "" },
                    loading = state.busy,
                    enabled = key.isNotBlank() && !state.busy
                )
            } else if (configuration?.available == false) {
                Text("Сервер пока не принимает личные ключи.")
            }
            state.message?.let { Text(it) }
        }
    }
}
