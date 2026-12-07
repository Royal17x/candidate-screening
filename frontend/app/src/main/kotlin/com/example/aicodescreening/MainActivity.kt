package com.example.aicodescreening

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.aicodescreening.presentation.navigation.AppRoot
import com.example.aicodescreening.presentation.theme.AICodeScreeningTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AICodeScreeningTheme {
                AppRoot()
            }
        }
    }
}
