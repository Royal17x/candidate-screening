package com.example.aicodescreening.presentation.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.aicodescreening.backend.PersonalGigaChatResponse
import com.example.aicodescreening.presentation.AccountState
import com.example.aicodescreening.presentation.components.SectionHeading
import com.example.aicodescreening.presentation.components.appTextFieldColors
import com.example.aicodescreening.presentation.theme.NumberMedium
import com.example.aicodescreening.presentation.theme.OnSurfaceVariant
import com.example.aicodescreening.presentation.theme.OutlineVariant
import com.example.aicodescreening.presentation.theme.Primary
import com.example.aicodescreening.presentation.theme.PrimaryContainer
import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

@Composable
internal fun GigaChatUsageCards(configuration: PersonalGigaChatResponse, state: AccountState) {
    val locale = Locale.forLanguageTag("ru-RU")
    val numbers = remember { NumberFormat.getIntegerInstance(locale) }
    val ratio = (configuration.usedTokens.toDouble() / configuration.tokenBudget.coerceAtLeast(1)).coerceAtLeast(0.0)
    var editingBudget by remember { mutableStateOf(false) }
    AccountCard {
        SectionHeading("Расход токенов")
        Text("${numbers.format(configuration.usedTokens)} из ${numbers.format(configuration.tokenBudget)}", style = NumberMedium, color = Primary)
        LinearProgressIndicator(
            progress = { ratio.coerceAtMost(1.0).toFloat() },
            modifier = Modifier.fillMaxWidth(),
            color = Primary,
            trackColor = PrimaryContainer
        )
        val remaining = configuration.tokenBudget - configuration.usedTokens
        val caption = if (remaining >= 0) "До бюджета: ${numbers.format(remaining)} токенов"
            else "Бюджет превышен на ${numbers.format(-remaining)} токенов"
        AccountCaption(caption)
        AccountCaption("Бюджет приложения служит ориентиром для расхода.")
        TextButton(onClick = { editingBudget = true }) { Text("Изменить бюджет") }
    }

    GigaChatActivity(configuration, numbers, locale)

    if (configuration.scope != null) {
        AccountCard {
            SectionHeading("Остаток в GigaChat")
            val balance = state.gigaChatBalance
            if (balance == null) {
                AccountCaption("Доступность остатка зависит от тарифа GigaChat.")
            } else if (balance.isEmpty()) {
                AccountCaption("GigaChat не предоставил данные об остатке.")
            } else {
                balance.forEach { entry ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(entry.model, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Text(numbers.format(entry.tokens), style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
            TextButton(onClick = state::loadGigaChatBalance, enabled = !state.busy) { Text("Проверить остаток") }
        }
    }

    if (editingBudget) {
        BudgetDialog(configuration.tokenBudget, state, onDismiss = { editingBudget = false })
    }
}

@Composable
private fun GigaChatActivity(configuration: PersonalGigaChatResponse, numbers: NumberFormat, locale: Locale) {
    val today = remember(configuration.today) { configuration.today?.let(LocalDate::parse) ?: LocalDate.now(ZoneOffset.UTC) }
    val first = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks(11)
    val useByDate = remember(configuration.dailyUsage) { configuration.dailyUsage.associate { it.date to it.tokens } }
    val dayFormat = remember(locale) { DateTimeFormatter.ofPattern("d MMMM", locale) }
    var selected by remember(today) { mutableStateOf(today) }
    fun dayText(date: LocalDate): String =
        "${date.format(dayFormat)} · ${numbers.format(useByDate[date.toString()] ?: 0L)} токенов"
    val shades = listOf(OutlineVariant.copy(alpha = 0.38f), PrimaryContainer, Primary.copy(alpha = 0.62f), Primary)

    AccountCard {
        SectionHeading("Активность", "Расход по дням за 12 недель · UTC")
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            listOf("Пн", "", "Ср", "", "Пт", "", "Вс").forEachIndexed { day, label ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(label, Modifier.width(22.dp), style = MaterialTheme.typography.labelSmall, color = OnSurfaceVariant)
                    repeat(12) { week ->
                        val date = first.plusDays((week * 7 + day).toLong())
                        val cell = Modifier.weight(1f).aspectRatio(1f)
                        if (date > today) {
                            Spacer(cell)
                        } else {
                            val tokens = useByDate[date.toString()] ?: 0
                            val level = when {
                                tokens == 0L -> 0
                                tokens < 500 -> 1
                                tokens < 2_000 -> 2
                                else -> 3
                            }
                            val shape = RoundedCornerShape(3.dp)
                            Box(
                                cell.clip(shape).background(shades[level])
                                    .border(1.dp, if (date == selected) Primary else Color.Transparent, shape)
                                    .semantics { contentDescription = dayText(date) }
                                    .clickable(role = Role.Button) { selected = date }
                            )
                        }
                    }
                }
            }
        }
        AccountCaption(dayText(selected))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            AccountCaption("Меньше")
            shades.forEach { Box(Modifier.size(12.dp).background(it, RoundedCornerShape(2.dp))) }
            AccountCaption("Больше")
        }
    }
}

@Composable
private fun BudgetDialog(budget: Long, state: AccountState, onDismiss: () -> Unit) {
    var value by remember { mutableStateOf(budget.toString()) }
    val parsed = value.toLongOrNull()?.takeIf { it in 1..1_000_000_000 }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Бюджет токенов") },
        text = {
            OutlinedTextField(
                value = value, onValueChange = { value = it.filter { char -> char in '0'..'9' }.take(10) },
                label = { Text("Токены") }, singleLine = true,
                supportingText = { Text("От 1 до 1 000 000 000 токенов") },
                colors = appTextFieldColors(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
            )
        },
        confirmButton = {
            TextButton(enabled = parsed != null && !state.busy, onClick = {
                parsed?.let { state.updateGigaChatBudget(it, onDismiss) }
            }) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}
