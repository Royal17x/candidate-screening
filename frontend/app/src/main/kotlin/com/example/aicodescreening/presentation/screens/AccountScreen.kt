package com.example.aicodescreening.presentation.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.aicodescreening.presentation.AccountState
import com.example.aicodescreening.presentation.components.AppTopBar
import com.example.aicodescreening.presentation.components.OutlinedPillButton
import com.example.aicodescreening.presentation.components.PrimaryButton
import com.example.aicodescreening.presentation.theme.Background

@Composable
internal fun AccountScreen(
    state: AccountState,
    onBack: () -> Unit,
    onTerms: () -> Unit,
    onPrivacy: () -> Unit,
    onGigaChat: () -> Unit
) {
    Column(Modifier.fillMaxSize().background(Background).imePadding()) {
        AppTopBar(title = "Личный кабинет", onBack = onBack)
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val account = state.profile
            if (account == null) {
                AccountForm(state, onBack, onTerms, onPrivacy)
            } else {
                var name by remember(account.id) { mutableStateOf(account.name) }
                var avatar by remember(account.id) { mutableStateOf(account.avatar) }
                var action by remember { mutableStateOf<String?>(null) }
                val avatarColor = when (avatar) {
                    "green" -> androidx.compose.ui.graphics.Color(0xFF287C56)
                    "blue" -> androidx.compose.ui.graphics.Color(0xFF315BAA)
                    "orange" -> androidx.compose.ui.graphics.Color(0xFF9C5012)
                    else -> androidx.compose.ui.graphics.Color(0xFF665197)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        name.firstOrNull()?.uppercaseChar()?.toString() ?: "•",
                        Modifier.background(avatarColor, androidx.compose.foundation.shape.CircleShape).padding(14.dp),
                        style = MaterialTheme.typography.titleLarge,
                        color = androidx.compose.ui.graphics.Color.White
                    )
                    Text(account.email, style = MaterialTheme.typography.titleMedium)
                }
                OutlinedTextField(name, { name = it }, label = { Text("Имя") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("Аватар", style = MaterialTheme.typography.titleSmall)
                mapOf("violet" to "Фиолетовый", "green" to "Зелёный", "blue" to "Синий", "orange" to "Оранжевый")
                    .entries.chunked(2).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { (id, label) -> FilterChip(selected = avatar == id, onClick = { avatar = id }, label = { Text(label) }) }
                        }
                    }
                PrimaryButton("Сохранить профиль", null, { state.update(name, avatar) }, enabled = name.isNotBlank() && !state.busy)
                OutlinedPillButton("Личный ключ GigaChat", onGigaChat)
                OutlinedPillButton("Сменить пароль", { action = "Сменить пароль" })
                OutlinedPillButton("Выйти", state::logout)
                TextButton(onClick = { action = "Удалить аккаунт" }) { Text("Удалить аккаунт", color = MaterialTheme.colorScheme.error) }
                action?.let { title ->
                    PasswordDialog(title, title == "Удалить аккаунт", { action = null }) { current, replacement ->
                        if (title == "Удалить аккаунт") state.delete(current) else state.changePassword(current, replacement)
                    }
                }
            }
            state.message?.let { Text(it, color = MaterialTheme.colorScheme.onSurface) }
        }
    }
    state.recoveryCode?.let { code ->
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Сохраните код восстановления") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Этот код показывается один раз. Он понадобится, если вы забудете пароль.")
                    SelectionContainer { Text(code) }
                }
            },
            confirmButton = { TextButton(onClick = state::dismissRecoveryCode) { Text("Я сохранил код") } }
        )
    }
}

@Composable
private fun AccountForm(state: AccountState, onGuest: () -> Unit, onTerms: () -> Unit, onPrivacy: () -> Unit) {
    var registering by rememberSaveable { mutableStateOf(false) }
    var email by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    var accepted by rememberSaveable { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }
    var recovering by remember { mutableStateOf(false) }
    Text("Войдите или продолжите как гость", style = MaterialTheme.typography.headlineSmall)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(!registering, { registering = false }, { Text("Вход") })
        FilterChip(registering, { registering = true }, { Text("Регистрация") })
    }
    if (registering) {
        OutlinedTextField(name, { name = it }, label = { Text("Имя") }, singleLine = true, modifier = Modifier.fillMaxWidth())
    }
    OutlinedTextField(
        email, { email = it }, label = { Text("Email") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email)
    )
    PasswordField(password, { password = it }, "Пароль")
    if (registering) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(accepted, { accepted = it })
            Text("Принимаю пользовательское соглашение.")
        }
        TextButton(onClick = onTerms) { Text("Пользовательское соглашение") }
        TextButton(onClick = onPrivacy) { Text("Политика конфиденциальности") }
    }
    PrimaryButton(
        if (registering) "Создать аккаунт" else "Войти", null,
        onClick = {
            if (registering) state.register(email, password, name) else state.login(email, password)
        },
        loading = state.busy,
        enabled = !state.busy && email.isNotBlank() && password.length >= 12 &&
            (!registering || (accepted && name.isNotBlank()))
    )
    OutlinedPillButton("Продолжить как гость", onGuest)
    if (!registering) TextButton(onClick = { recovering = true }) { Text("Восстановить пароль") }
    if (recovering) {
        var address by remember { mutableStateOf(email) }
        var code by remember { mutableStateOf("") }
        var replacement by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { recovering = false },
            title = { Text("Восстановить пароль") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(address, { address = it }, label = { Text("Email") }, singleLine = true)
                    PasswordField(code, { code = it }, "Код восстановления")
                    PasswordField(replacement, { replacement = it }, "Новый пароль")
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { state.resetPassword(address, code, replacement); recovering = false },
                    enabled = !state.busy && address.isNotBlank() && code.isNotBlank() && replacement.length >= 12
                ) { Text("Восстановить") }
            },
            dismissButton = { TextButton(onClick = { recovering = false }) { Text("Отмена") } }
        )
    }
}

@Composable
private fun PasswordDialog(title: String, deleting: Boolean, onDismiss: () -> Unit, onConfirm: (String, String) -> Unit) {
    var current by remember { mutableStateOf("") }
    var replacement by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (deleting) Text("Профиль и данные аккаунта будут удалены.")
                PasswordField(current, { current = it }, "Текущий пароль")
                if (!deleting) PasswordField(replacement, { replacement = it }, "Новый пароль")
            }
        },
        confirmButton = {
            TextButton(
                enabled = current.isNotBlank() && (deleting || replacement.length >= 12),
                onClick = { onConfirm(current, replacement); onDismiss() }
            ) { Text(if (deleting) "Удалить" else "Сохранить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}

@Composable
internal fun PasswordField(text: String, onChange: (String) -> Unit, label: String) {
    OutlinedTextField(
        text, onChange, label = { Text(label) }, modifier = Modifier.fillMaxWidth(), singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
    )
}
