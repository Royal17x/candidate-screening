package com.example.aicodescreening.presentation.components

import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import com.example.aicodescreening.presentation.theme.Background
import com.example.aicodescreening.presentation.theme.Outline
import com.example.aicodescreening.presentation.theme.Primary

@Composable
internal fun appTextFieldColors(): TextFieldColors = OutlinedTextFieldDefaults.colors(
    unfocusedBorderColor = Outline,
    focusedBorderColor = Primary,
    focusedLabelColor = Primary,
    cursorColor = Primary,
    unfocusedContainerColor = Background,
    focusedContainerColor = Background
)
