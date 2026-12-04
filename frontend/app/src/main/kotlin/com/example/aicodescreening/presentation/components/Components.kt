package com.example.aicodescreening.presentation.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.aicodescreening.R
import com.example.aicodescreening.model.Complexity
import com.example.aicodescreening.model.Level
import com.example.aicodescreening.model.Tone
import com.example.aicodescreening.presentation.Tab
import com.example.aicodescreening.presentation.theme.Accent
import com.example.aicodescreening.presentation.theme.AccentContainer
import com.example.aicodescreening.presentation.theme.CardShadow
import com.example.aicodescreening.presentation.theme.OnPrimary
import com.example.aicodescreening.presentation.theme.OnPrimaryContainer
import com.example.aicodescreening.presentation.theme.OnSecondaryContainer
import com.example.aicodescreening.presentation.theme.OnSuccessContainer
import com.example.aicodescreening.presentation.theme.OnSurface
import com.example.aicodescreening.presentation.theme.OnSurfaceVariant
import com.example.aicodescreening.presentation.theme.OnWarningContainer
import com.example.aicodescreening.presentation.theme.Outline
import com.example.aicodescreening.presentation.theme.OutlineVariant
import com.example.aicodescreening.presentation.theme.Primary
import com.example.aicodescreening.presentation.theme.PrimaryContainer
import com.example.aicodescreening.presentation.theme.SecondaryContainer
import com.example.aicodescreening.presentation.theme.SuccessContainer
import com.example.aicodescreening.presentation.theme.Surface
import com.example.aicodescreening.presentation.theme.SurfaceContainer
import com.example.aicodescreening.presentation.theme.SurfaceContainerHighest
import com.example.aicodescreening.presentation.theme.WarningContainer

val CardShape = RoundedCornerShape(16.dp)

/** Карточка с мягкой тенью из макета (0 6 18 rgba(44,32,80,0.07)). */
fun Modifier.elevatedCard(shape: Shape = CardShape): Modifier =
    this
        .shadow(elevation = 6.dp, shape = shape, ambientColor = CardShadow, spotColor = CardShadow)
        .background(Surface, shape)

@Composable
fun DrawableIcon(@DrawableRes id: Int, size: Dp, modifier: Modifier = Modifier, tint: Color? = null) {
    if (tint == null) {
        Image(painter = painterResource(id), contentDescription = null, modifier = modifier.size(size))
    } else {
        Icon(painter = painterResource(id), contentDescription = null, tint = tint, modifier = modifier.size(size))
    }
}

/** Small top app bar: стрелка «назад», заголовок, действие справа. */
@Composable
fun AppTopBar(
    title: String,
    onBack: (() -> Unit)? = null,
    actionIcon: Int? = null,
    actionDescription: String? = null,
    onAction: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .height(64.dp)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack) {
                Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = "Назад", tint = OnSurface)
            }
        } else {
            Spacer(Modifier.width(12.dp))
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = OnSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(start = 4.dp)
        )
        if (actionIcon != null && onAction != null) {
            IconButton(onClick = onAction) {
                Icon(painterResource(actionIcon), contentDescription = actionDescription, tint = OnSurface)
            }
        }
    }
}

@Composable
fun BottomNavBar(selected: Tab, onSelect: (Tab) -> Unit) {
    data class Item(val tab: Tab, val label: String, val icon: Int)

    val items = listOf(
        Item(Tab.Analysis, "Анализ", R.drawable.ic_scan_search),
        Item(Tab.Places, "Места", R.drawable.ic_code_2),
        Item(Tab.Questions, "Вопросы", R.drawable.ic_message_square_text),
        Item(Tab.Settings, "Настройки", R.drawable.ic_settings_2)
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(SurfaceContainer)
            .navigationBarsPadding()
            .height(80.dp)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        for (item in items) {
            val active = item.tab == selected
            Column(
                modifier = Modifier
                    .weight(1f)
                    .height(64.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(role = Role.Tab) { onSelect(item.tab) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 64.dp, height = 32.dp)
                        .background(if (active) SecondaryContainer else Color.Transparent, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    DrawableIcon(item.icon, 22.dp, tint = if (active) OnSecondaryContainer else OnSurfaceVariant)
                }
                Text(
                    item.label,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (active) OnSurface else OnSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

/** Небольшой чип-метка высотой 28dp. */
@Composable
fun MetadataChip(text: String, container: Color, content: Color, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .height(28.dp)
            .background(container, CircleShape)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, style = MaterialTheme.typography.bodySmall, color = content, maxLines = 1)
    }
}

fun toneColors(tone: Tone): Pair<Color, Color> = when (tone) {
    Tone.POSITIVE -> SuccessContainer to OnSuccessContainer
    Tone.WARNING -> WarningContainer to OnWarningContainer
    Tone.NEUTRAL -> SurfaceContainer to OnSurfaceVariant
}

fun complexityColors(complexity: Complexity): Pair<Color, Color> = when (complexity) {
    Complexity.HIGH -> WarningContainer to OnWarningContainer
    else -> SurfaceContainer to OnSurfaceVariant
}

@Composable
fun RoleChip(text: String) = MetadataChip(text, PrimaryContainer, OnPrimaryContainer)


/** Залитая кнопка-«пилюля» с иконкой слева. */
@Composable
fun PrimaryButton(
    text: String,
    @DrawableRes icon: Int?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    large: Boolean = true,
    loading: Boolean = false,
    enabled: Boolean = true
) {
    val height = if (large) 56.dp else 40.dp
    Row(
        modifier = modifier
            .height(height)
            .clip(CircleShape)
            .background(if (enabled) Primary else Primary.copy(alpha = 0.38f))
            .clickable(enabled = enabled && !loading, role = Role.Button, onClick = onClick)
            .padding(horizontal = if (large) 24.dp else 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (loading) {
            CircularProgressIndicator(color = OnPrimary, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
        } else if (icon != null) {
            DrawableIcon(icon, if (large) 24.dp else 20.dp, tint = OnPrimary)
        }
        Text(
            text,
            style = if (large) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelLarge,
            color = OnPrimary
        )
    }
}

/** Контурная кнопка-«пилюля». */
@Composable
fun OutlinedPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    height: Dp = 40.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp)
) {
    Row(
        modifier = modifier
            .height(height)
            .clip(CircleShape)
            .border(1.dp, OutlineVariant, CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(contentPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (icon != null) DrawableIcon(icon, 20.dp, tint = OnSurfaceVariant)
        Text(text, style = MaterialTheme.typography.labelLarge, color = OnSurfaceVariant, maxLines = 1)
    }
}

/** Квадратная плашка с иконкой (40×40, скругление 12). */
@Composable
fun IconTile(
    @DrawableRes icon: Int,
    container: Color,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    iconSize: Dp = 22.dp,
    corner: Dp = 12.dp,
    tint: Color? = null
) {
    Box(
        modifier = modifier
            .size(size)
            .background(container, RoundedCornerShape(corner)),
        contentAlignment = Alignment.Center
    ) {
        DrawableIcon(icon, iconSize, tint = tint)
    }
}

/**
 * Выбор уровня Junior / Middle / Senior — стандартные сегментированные кнопки Material 3
 * (https://m3.material.io/components/segmented-buttons/overview).
 */
@Composable
fun LevelSelector(
    level: Level,
    onChange: (Level) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 48.dp
) {
    val levels = Level.entries
    SingleChoiceSegmentedButtonRow(modifier = modifier.fillMaxWidth()) {
        levels.forEachIndexed { index, item ->
            SegmentedButton(
                selected = item == level,
                onClick = { onChange(item) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = levels.size),
                colors = SegmentedButtonDefaults.colors(
                    activeContainerColor = SecondaryContainer,
                    activeContentColor = OnSecondaryContainer,
                    activeBorderColor = Outline,
                    inactiveContainerColor = Color.Transparent,
                    inactiveContentColor = OnSurfaceVariant,
                    inactiveBorderColor = Outline
                ),
                icon = {},
                modifier = Modifier.height(height)
            ) {
                Text(item.title, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/**
 * «Должность» — выпадающий список без клавиатуры (Exposed dropdown menu, Material 3:
 * https://m3.material.io/components/menus/guidelines).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoleDropdown(
    role: String,
    roles: List<String>,
    onRoleChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    supportingText: String? = null
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        modifier = modifier.fillMaxWidth()
    ) {
        OutlinedTextField(
            value = role,
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = { Text("Должность") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            supportingText = supportingText?.let { text -> { Text(text) } },
            colors = OutlinedTextFieldDefaults.colors(
                unfocusedBorderColor = Outline,
                focusedBorderColor = Primary,
                focusedLabelColor = Primary,
                unfocusedContainerColor = Color.Transparent,
                focusedContainerColor = Color.Transparent
            ),
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = Surface
        ) {
            roles.forEach { item ->
                DropdownMenuItem(
                    text = {
                        Text(
                            item,
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (item == role) Primary else OnSurface
                        )
                    },
                    onClick = {
                        onRoleChange(item)
                        expanded = false
                    },
                    contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding
                )
            }
        }
    }
}

@Composable
fun AppSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        colors = SwitchDefaults.colors(
            checkedThumbColor = OnPrimary,
            checkedTrackColor = Primary,
            uncheckedThumbColor = Outline,
            uncheckedTrackColor = SurfaceContainerHighest,
            uncheckedBorderColor = Outline
        )
    )
}

/** Заголовок секции: крупный текст и подпись. */
@Composable
fun SectionHeading(title: String, subtitle: String? = null, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge, color = OnSurface)
        if (subtitle != null) {
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = OnSurfaceVariant)
        }
    }
}

/** Заголовок + подпись для строк списков. */
@Composable
fun RowScope.TitleWithCaption(title: String, caption: String, titleColor: Color = OnSurface, captionColor: Color = OnSurfaceVariant) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = titleColor)
        Text(caption, style = MaterialTheme.typography.bodySmall, color = captionColor)
    }
}

/** Пустое состояние. */
@Composable
fun EmptyState(text: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().heightIn(min = 120.dp), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.bodyMedium, color = OnSurfaceVariant)
    }
}
