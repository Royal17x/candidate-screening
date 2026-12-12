package com.example.aicodescreening.presentation.screens

import android.content.ClipboardManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.example.aicodescreening.R
import com.example.aicodescreening.presentation.AccountState
import com.example.aicodescreening.presentation.components.IconTile
import com.example.aicodescreening.presentation.components.OutlinedPillButton
import com.example.aicodescreening.presentation.components.PrimaryButton
import com.example.aicodescreening.presentation.components.SectionHeading
import com.example.aicodescreening.presentation.components.TitleWithCaption
import com.example.aicodescreening.presentation.theme.ErrorColor
import com.example.aicodescreening.presentation.theme.OnPrimaryContainer
import com.example.aicodescreening.presentation.theme.OutlineVariant
import com.example.aicodescreening.presentation.theme.PrimaryContainer
import com.example.aicodescreening.presentation.theme.SurfaceContainer

private val accessTypes = linkedMapOf(
    "GIGACHAT_API_PERS" to ("Физлицо" to null),
    "GIGACHAT_API_B2B" to ("ИП или организация" to "Предоплата"),
    "GIGACHAT_API_CORP" to ("ИП или организация" to "Постоплата")
)

@Composable
internal fun PersonalGigaChatScreen(state: AccountState, onBack: () -> Unit, onConsent: () -> Unit) {
    val configuration = state.gigaChat
    val connected = configuration?.scope != null
    var editing by remember(configuration?.scope) { mutableStateOf(false) }
    var key by remember { mutableStateOf("") }
    var clipboardMessage by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    var scope by remember(configuration?.scope) { mutableStateOf(configuration?.scope ?: accessTypes.keys.first()) }

    AccountPage("Личный ключ GigaChat", onBack) {
        AccountCard(container = SurfaceContainer) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                IconTile(R.drawable.ic_sparkles, PrimaryContainer, tint = OnPrimaryContainer, size = 48.dp)
                TitleWithCaption(
                    if (connected) "Ключ подключён" else "Подключите свой ключ",
                    if (connected) {
                        val type = accessTypes[configuration.scope]
                        listOfNotNull(type?.first, type?.second).joinToString(" · ")
                    } else "GigaChat сможет уточнять вопросы для интервью"
                )
            }
        }

        if (connected && !editing) {
            PrimaryButton("Использовать в анализе", R.drawable.ic_sparkles, onConsent)
            GigaChatUsageCards(configuration, state)
            AccountCard {
                AccountActionRow(R.drawable.ic_settings_2, "Заменить ключ", "Изменить ключ или тип доступа", { editing = true })
                HorizontalDivider(color = OutlineVariant)
                AccountActionRow(
                    R.drawable.ic_cancel, "Отключить ключ", "Удалить ключ из аккаунта", state::disconnectGigaChat,
                    titleColor = ErrorColor, enabled = !state.busy
                )
            }
        } else if (configuration?.available == true) {
            AccountCard {
                SectionHeading("Данные подключения")
                PasswordField(key, { key = it; clipboardMessage = null }, "Ключ авторизации", supporting = "Возьмите Authorization Key в Сбер Studio.")
                OutlinedPillButton("Вставить ключ", {
                    val clip = context.getSystemService(ClipboardManager::class.java)?.primaryClip
                    val pasted = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()?.trim().orEmpty()
                    clipboardMessage = when {
                        pasted.isEmpty() -> "В буфере Android нет текста. Скопируйте ключ ещё раз."
                        pasted.length > 512 -> "Скопируйте только ключ авторизации."
                        else -> {
                            key = pasted
                            null
                        }
                    }
                }, icon = R.drawable.ic_copy, height = 48.dp)
                clipboardMessage?.let { AccountCaption(it) }
                Text("Тип доступа", style = MaterialTheme.typography.titleSmall)
                Column(Modifier.fillMaxWidth().selectableGroup()) {
                    accessTypes.entries.forEachIndexed { index, (id, description) ->
                        if (index > 0) HorizontalDivider(color = OutlineVariant)
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                .selectable(scope == id, role = Role.RadioButton) { scope = id }.padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            RadioButton(selected = scope == id, onClick = null)
                            Column {
                                Text(description.first, style = MaterialTheme.typography.bodyMedium)
                                description.second?.let { AccountCaption(it) }
                            }
                        }
                    }
                }
            }
            PrimaryButton(
                if (state.busy) "Проверяем ключ" else "Проверить и сохранить",
                R.drawable.ic_check,
                { state.connectGigaChat(key, scope) { key = ""; editing = false } },
                loading = state.busy,
                enabled = key.isNotBlank() || state.busy
            )
            if (connected) TextButton(onClick = { editing = false; key = "" }) { Text("Отмена") }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconTile(R.drawable.ic_lock_keyhole, SurfaceContainer, size = 28.dp, iconSize = 14.dp)
                AccountCaption("Ключ хранится на сервере в зашифрованном виде.")
            }
        } else if (state.busy) {
            CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
        } else {
            AccountCaption(state.message ?: "Сервер пока не принимает личные ключи.")
            TextButton(onClick = state::loadGigaChat) { Text("Обновить") }
        }
        if (configuration != null) state.message?.let { AccountCaption(it) }
    }
}
