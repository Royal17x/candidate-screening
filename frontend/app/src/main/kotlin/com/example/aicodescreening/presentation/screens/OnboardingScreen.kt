package com.example.aicodescreening.presentation.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.aicodescreening.R
import com.example.aicodescreening.presentation.components.DrawableIcon
import com.example.aicodescreening.presentation.components.IconTile
import com.example.aicodescreening.presentation.components.PrimaryButton
import com.example.aicodescreening.presentation.components.TitleWithCaption
import com.example.aicodescreening.presentation.theme.AICodeScreeningTheme
import com.example.aicodescreening.presentation.theme.Accent
import com.example.aicodescreening.presentation.theme.Background
import com.example.aicodescreening.presentation.theme.HeroGradientCenter
import com.example.aicodescreening.presentation.theme.HeroGradientEdge
import com.example.aicodescreening.presentation.theme.OnSurface
import com.example.aicodescreening.presentation.theme.OnSurfaceVariant
import com.example.aicodescreening.presentation.theme.Primary
import com.example.aicodescreening.presentation.theme.PrimaryContainer
import com.example.aicodescreening.presentation.theme.Surface
import com.example.aicodescreening.presentation.theme.SurfaceContainerLow

@Composable
fun OnboardingScreen(onStart: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Background)
            .safeDrawingPadding()
            .padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                IconTile(R.drawable.ic_wand_sparkles, Primary, size = 44.dp, iconSize = 26.dp, corner = 14.dp)
                Text("AI Code Screening", style = MaterialTheme.typography.titleMedium, color = OnSurface)
            }

            HeroIllustration()

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "AI Code Screening",
                    style = MaterialTheme.typography.headlineLarge,
                    color = OnSurface,
                    textAlign = TextAlign.Center
                )
                Text(
                    "Из репозитория — к точному техническому интервью за несколько минут",
                    style = MaterialTheme.typography.bodyLarge,
                    color = OnSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(max = 340.dp)
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfaceContainerLow, RoundedCornerShape(16.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                ValuePoint(R.drawable.ic_target, "Фокус на конкретной роли", "Оцениваем код в контексте вакансии")
                ValuePoint(R.drawable.ic_messages_square, "Готовые предметные вопросы", "По решениям из кода кандидата")
                ValuePoint(R.drawable.ic_timer, "Экономия времени интервьюера", "Результат обычно готов за 3–5 минут")
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PrimaryButton("Начать", R.drawable.ic_play, onStart)
            Text(
                "Код используется только для анализа",
                style = MaterialTheme.typography.bodySmall,
                color = OnSurfaceVariant
            )
        }
    }
}

@Composable
private fun HeroIllustration() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(244.dp)
            .background(
                Brush.radialGradient(listOf(HeroGradientCenter, HeroGradientEdge), radius = 520f),
                RoundedCornerShape(28.dp)
            ),
        contentAlignment = Alignment.Center
    ) {
        DrawableIcon(R.drawable.ic_orbit, 184.dp)
        Box(
            modifier = Modifier
                .size(112.dp)
                .background(Primary, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            DrawableIcon(R.drawable.ic_logo, 78.dp, tint = null)
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 26.dp, bottom = 22.dp)
                .size(width = 92.dp, height = 44.dp)
                .background(Surface, RoundedCornerShape(22.dp)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                "</> code",
                color = Accent,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
            )
        }
    }
}

@Composable
private fun ValuePoint(icon: Int, title: String, caption: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        IconTile(icon, PrimaryContainer)
        TitleWithCaption(title, caption)
    }
}

@Preview(widthDp = 412, heightDp = 915)
@Composable
private fun OnboardingPreview() {
    AICodeScreeningTheme { OnboardingScreen(onStart = {}) }
}

