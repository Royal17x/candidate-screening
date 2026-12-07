package com.example.aicodescreening.presentation.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.aicodescreening.model.Level
import com.example.aicodescreening.presentation.theme.OnPrimary
import com.example.aicodescreening.presentation.theme.OnSecondaryContainer
import com.example.aicodescreening.presentation.theme.OnSurface
import com.example.aicodescreening.presentation.theme.OnSurfaceVariant
import com.example.aicodescreening.presentation.theme.Outline
import com.example.aicodescreening.presentation.theme.Primary
import com.example.aicodescreening.presentation.theme.SecondaryContainer
import com.example.aicodescreening.presentation.theme.Surface
import com.example.aicodescreening.presentation.theme.SurfaceContainerHighest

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
