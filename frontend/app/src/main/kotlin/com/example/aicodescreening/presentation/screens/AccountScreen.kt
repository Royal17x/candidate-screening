package com.example.aicodescreening.presentation.screens

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.aicodescreening.R
import com.example.aicodescreening.backend.AccountProfile
import com.example.aicodescreening.presentation.AccountState
import com.example.aicodescreening.presentation.components.CardShape
import com.example.aicodescreening.presentation.components.DrawableIcon
import com.example.aicodescreening.presentation.components.IconTile
import com.example.aicodescreening.presentation.components.OutlinedPillButton
import com.example.aicodescreening.presentation.components.PrimaryButton
import com.example.aicodescreening.presentation.components.SectionHeading
import com.example.aicodescreening.presentation.components.appTextFieldColors
import com.example.aicodescreening.presentation.theme.ErrorColor
import com.example.aicodescreening.presentation.theme.OnPrimaryContainer
import com.example.aicodescreening.presentation.theme.OnSecondaryContainer
import com.example.aicodescreening.presentation.theme.OnSurfaceVariant
import com.example.aicodescreening.presentation.theme.Outline
import com.example.aicodescreening.presentation.theme.OutlineVariant
import com.example.aicodescreening.presentation.theme.Primary
import com.example.aicodescreening.presentation.theme.PrimaryContainer
import com.example.aicodescreening.presentation.theme.SecondaryContainer
import com.example.aicodescreening.presentation.theme.SurfaceContainer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun AccountScreen(
    state: AccountState,
    onBack: () -> Unit,
    onGuest: () -> Unit,
    onTerms: () -> Unit,
    onPrivacy: () -> Unit,
    onGigaChat: () -> Unit
) {
    AccountPage(if (state.profile == null) "Вход в аккаунт" else "Личный кабинет", onBack) {
        val account = state.profile
        if (account == null) {
            AccountForm(state, onGuest, onTerms, onPrivacy)
        } else {
            ProfileContent(account, state, onGigaChat)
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

private enum class ProfileAction(val title: String) {
    Password("Сменить пароль"), Delete("Удалить аккаунт")
}

private val avatarColors = mapOf(
    "violet" to ("Фиолетовый" to Color(0xFF665197)),
    "green" to ("Зелёный" to Color(0xFF287C56)),
    "blue" to ("Синий" to Color(0xFF315BAA)),
    "orange" to ("Оранжевый" to Color(0xFF9C5012))
)

@Composable
private fun ProfileContent(account: AccountProfile, state: AccountState, onGigaChat: () -> Unit) {
    var name by rememberSaveable(account.id) { mutableStateOf(account.name) }
    var avatar by rememberSaveable(account.id) { mutableStateOf(account.avatar) }
    var photo by rememberSaveable(account.id) { mutableStateOf(account.avatarPhoto) }
    var editing by rememberSaveable(account.id) { mutableStateOf(false) }
    var action by remember { mutableStateOf<ProfileAction?>(null) }
    var loadingPhoto by remember { mutableStateOf(false) }
    var photoError by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            loadingPhoto = true
            photoError = null
            scope.launch {
                try {
                    photo = prepareAvatarPhoto(context.contentResolver, uri)
                    avatar = "photo"
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    photoError = "Не удалось открыть фото. Выберите другое изображение."
                } finally {
                    loadingPhoto = false
                }
            }
        }
    }
    val visibleAvatar = if (editing) avatar else account.avatar
    val avatarColor = (avatarColors[visibleAvatar] ?: avatarColors.getValue("violet")).second
    val visiblePhoto = (if (editing) photo else account.avatarPhoto).takeIf { visibleAvatar == "photo" }
    val avatarImage = remember(visiblePhoto) {
        visiblePhoto?.let { encoded ->
            runCatching {
                val bytes = Base64.decode(encoded, Base64.NO_WRAP)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }.getOrNull()
        }
    }

    AccountCard(container = SurfaceContainer) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(56.dp).background(avatarColor, CircleShape), contentAlignment = Alignment.Center) {
                if (avatarImage == null) {
                    Text(
                        name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "•",
                        style = MaterialTheme.typography.headlineSmall, color = Color.White
                    )
                } else {
                    Image(avatarImage, "Фото профиля", Modifier.size(56.dp).clip(CircleShape), contentScale = ContentScale.Crop)
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(account.name, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(account.email, style = MaterialTheme.typography.bodyMedium, color = OnSurfaceVariant, maxLines = 2)
            }
        }
        if (editing) {
            AccountField(name, { name = it }, "Имя")
            AccountCaption("Аватар")
            Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                avatarColors.forEach { (id, option) ->
                    val selected = id == avatar
                    Box(
                        Modifier.size(48.dp).clip(CircleShape)
                            .border(2.dp, if (selected) Primary else Color.Transparent, CircleShape)
                            .semantics { contentDescription = option.first }
                            .selectable(selected, enabled = !loadingPhoto && !state.busy, role = Role.RadioButton) {
                                avatar = id
                                photoError = null
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(Modifier.size(32.dp).background(option.second, CircleShape), contentAlignment = Alignment.Center) {
                            if (selected) DrawableIcon(R.drawable.ic_check_small, 16.dp, tint = Color.White)
                        }
                    }
                }
            }
            if (loadingPhoto) {
                AccountCaption("Подготавливаем фото…")
            } else {
                OutlinedPillButton(
                    if (avatar == "photo") "Заменить фото" else "Выбрать фото",
                    { if (!state.busy) gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    icon = R.drawable.ic_attach_file, height = 48.dp
                )
            }
            photoError?.let { Text(it, color = ErrorColor, style = MaterialTheme.typography.bodySmall) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                PrimaryButton(
                    "Сохранить", R.drawable.ic_check,
                    { state.update(name, avatar, photo.takeIf { avatar == "photo" }) { editing = false } },
                    large = false, enabled = name.isNotBlank() && !loadingPhoto, loading = state.busy
                )
                TextButton(
                    enabled = !loadingPhoto && !state.busy,
                    onClick = {
                        name = account.name
                        avatar = account.avatar
                        photo = account.avatarPhoto
                        photoError = null
                        editing = false
                    }
                ) { Text("Отмена") }
            }
        } else {
            OutlinedPillButton("Редактировать профиль", {
                name = account.name
                avatar = account.avatar
                photo = account.avatarPhoto
                editing = true
            }, icon = R.drawable.ic_settings_2, height = 48.dp)
        }
        state.message?.let { AccountCaption(it) }
    }

    SectionHeading("Анализ")
    AccountCard {
        AccountActionRow(R.drawable.ic_sparkles, "Личный ключ GigaChat", "Подключение и расход токенов", onGigaChat)
    }
    SectionHeading("Безопасность")
    AccountCard {
        AccountActionRow(R.drawable.ic_lock_keyhole, "Сменить пароль", "Обновить пароль для входа", { action = ProfileAction.Password })
        HorizontalDivider(color = OutlineVariant)
        AccountActionRow(R.drawable.ic_arrow_back, "Выйти", "Вернуться к гостевому режиму", state::logout, enabled = !state.busy)
        HorizontalDivider(color = OutlineVariant)
        AccountActionRow(
            R.drawable.ic_cancel, "Удалить аккаунт", "Удалить профиль и облачную историю", { action = ProfileAction.Delete },
            titleColor = ErrorColor, enabled = !state.busy
        )
    }
    action?.let {
        PasswordDialog(it.title, it == ProfileAction.Delete, { action = null }) { current, replacement ->
            if (it == ProfileAction.Delete) state.delete(current) else state.changePassword(current, replacement)
        }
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
    AccountCard(container = SurfaceContainer) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconTile(R.drawable.ic_history, PrimaryContainer, tint = OnPrimaryContainer, size = 48.dp)
            SectionHeading("История и личный ключ", "Отчёты и заметки доступны после входа с другого устройства.", Modifier.weight(1f))
        }
    }
    AccountCard {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            listOf("Вход", "Регистрация").forEachIndexed { index, label ->
                val registrationTab = index == 1
                SegmentedButton(
                    selected = registering == registrationTab,
                    onClick = { registering = registrationTab },
                    shape = SegmentedButtonDefaults.itemShape(index, 2),
                    colors = SegmentedButtonDefaults.colors(
                        activeContainerColor = SecondaryContainer, activeContentColor = OnSecondaryContainer,
                        activeBorderColor = Outline, inactiveContainerColor = Color.Transparent,
                        inactiveContentColor = OnSurfaceVariant, inactiveBorderColor = Outline
                    ),
                    icon = {},
                    modifier = Modifier.height(48.dp)
                ) { Text(label) }
            }
        }
        if (registering) AccountField(name, { name = it }, "Имя")
        AccountField(email, { email = it }, "Email", KeyboardType.Email)
        PasswordField(password, { password = it }, "Пароль", supporting = "От 12 символов".takeIf { registering })
        if (registering) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(accepted, { accepted = it })
                Text("Принимаю пользовательское соглашение.")
            }
        }
        PrimaryButton(
            if (registering) "Создать аккаунт" else "Войти", R.drawable.ic_check,
            onClick = {
                if (registering) state.register(email, password, name) else state.login(email, password)
            },
            loading = state.busy,
            enabled = state.busy || (email.isNotBlank() && password.length >= 12 &&
                (!registering || (accepted && name.isNotBlank())))
        )
        state.message?.let { AccountCaption(it) }
        if (!registering) TextButton(onClick = { recovering = true }) { Text("Восстановить пароль") }
    }
    if (registering) {
        Column {
            TextButton(onClick = onTerms) { Text("Пользовательское соглашение") }
            TextButton(onClick = onPrivacy) { Text("Политика конфиденциальности") }
        }
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedPillButton("Продолжить как гость", onGuest, height = 48.dp)
        AccountCaption("Базовый анализ доступен без аккаунта.")
    }
    if (recovering) {
        var address by remember { mutableStateOf(email) }
        var code by remember { mutableStateOf("") }
        var replacement by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { recovering = false },
            title = { Text("Восстановить пароль") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AccountField(address, { address = it }, "Email", KeyboardType.Email)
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
internal fun PasswordField(text: String, onChange: (String) -> Unit, label: String, supporting: String? = null) {
    OutlinedTextField(
        text, onChange, label = { Text(label) }, modifier = Modifier.fillMaxWidth(), singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        supportingText = supporting?.let { { Text(it) } },
        shape = CardShape,
        colors = appTextFieldColors()
    )
}

@Composable
private fun AccountField(text: String, onChange: (String) -> Unit, label: String, keyboard: KeyboardType = KeyboardType.Text) {
    OutlinedTextField(
        text, onChange, label = { Text(label) }, modifier = Modifier.fillMaxWidth(), singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard), shape = CardShape, colors = appTextFieldColors()
    )
}
