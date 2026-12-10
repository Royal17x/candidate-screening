package com.example.aicodescreening.presentation.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.aicodescreening.R
import com.example.aicodescreening.model.Analysis
import com.example.aicodescreening.model.Stage
import com.example.aicodescreening.model.StageState
import com.example.aicodescreening.presentation.components.AppTopBar
import com.example.aicodescreening.presentation.components.DrawableIcon
import com.example.aicodescreening.presentation.components.IconTile
import com.example.aicodescreening.presentation.components.MetadataChip
import com.example.aicodescreening.presentation.components.OutlinedPillButton
import com.example.aicodescreening.presentation.roleDirection
import com.example.aicodescreening.presentation.theme.AICodeScreeningTheme
import com.example.aicodescreening.presentation.theme.Accent
import com.example.aicodescreening.presentation.theme.AccentContainer
import com.example.aicodescreening.presentation.theme.Background
import com.example.aicodescreening.presentation.theme.NumberLarge
import com.example.aicodescreening.presentation.theme.OnPrimaryContainer
import com.example.aicodescreening.presentation.theme.OnPrimary
import com.example.aicodescreening.presentation.theme.OnSuccessContainer
import com.example.aicodescreening.presentation.theme.OnSurface
import com.example.aicodescreening.presentation.theme.OnSurfaceVariant
import com.example.aicodescreening.presentation.theme.Primary
import com.example.aicodescreening.presentation.theme.PrimaryContainer
import com.example.aicodescreening.presentation.theme.SecondaryContainer
import com.example.aicodescreening.presentation.theme.SuccessContainer
import com.example.aicodescreening.presentation.theme.SurfaceContainerHigh
import com.example.aicodescreening.preview.SampleData
import kotlin.math.PI
import kotlin.math.sin
import kotlin.time.TimeMark
import kotlinx.coroutines.delay

@Composable
fun ProgressScreen(analysis: Analysis, onBack: () -> Unit, onCancel: () -> Unit, startedAt: TimeMark? = null) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Background)
            .navigationBarsPadding()
    ) {
        AppTopBar(title = "Анализ репозитория", onBack = onBack)
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            OverallProgress(analysis, startedAt)

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                analysis.stages.forEach { StageRow(it) }
            }

            analysis.liveInsight?.let { insight ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(AccentContainer, RoundedCornerShape(16.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DrawableIcon(R.drawable.ic_sparkles, 20.dp)
                        Text("Уже нашли важное", style = MaterialTheme.typography.titleMedium, color = Accent)
                    }
                    Text(insight, style = MaterialTheme.typography.bodyMedium, color = OnSurface)
                }
            }

            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                OutlinedPillButton("Отменить анализ", onClick = onCancel)
            }
        }
    }
}

@Composable
private fun OverallProgress(analysis: Analysis, startedAt: TimeMark?) {
    val progress by animateFloatAsState(analysis.progress / 100f, label = "progress")
    val elapsedSeconds by produceState(analysis.elapsedSeconds, startedAt) {
        if (startedAt == null) return@produceState
        while (true) {
            value = startedAt.elapsedNow().inWholeSeconds
            delay(1_000)
        }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(PrimaryContainer, RoundedCornerShape(16.dp))
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconTile(R.drawable.ic_github, Primary, size = 48.dp, iconSize = 26.dp, corner = 16.dp, tint = OnPrimary)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    analysis.repository.name,
                    style = MaterialTheme.typography.titleLarge,
                    color = OnPrimaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    "${roleDirection(analysis.role)} · ${analysis.level.title}",
                    style = MaterialTheme.typography.bodySmall,
                    color = OnSurfaceVariant
                )
            }
            Text("${analysis.progress}%", style = NumberLarge, color = Primary)
        }
        WavyProgress(progress)
        val elapsed = formatElapsed(elapsedSeconds)
        val caption = if (analysis.filesTotal > 0) {
            "Исследовано ${analysis.filesProcessed} из ${analysis.filesTotal} файлов · $elapsed"
        } else {
            "Прошло $elapsed"
        }
        Text(
            caption,
            style = MaterialTheme.typography.bodySmall,
            color = OnPrimaryContainer
        )
    }
}

/** Волнистый линейный индикатор M3 (как в макете): волна — пройденная часть, справа трек и точка. */
@Composable
private fun WavyProgress(progress: Float) {
    val activeColor = Primary
    val trackColor = SecondaryContainer
    val phase by rememberInfiniteTransition(label = "wave").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1600, easing = LinearEasing), RepeatMode.Restart),
        label = "phase"
    )
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(16.dp)
    ) {
        val thickness = 8.dp.toPx()
        val amplitude = 3.dp.toPx()
        val wavelength = 40.dp.toPx()
        val gap = 6.dp.toPx()
        val centerY = size.height / 2
        val activeEnd = (size.width * progress.coerceIn(0f, 1f))

        if (activeEnd > thickness) {
            val path = Path()
            var x = thickness / 2
            path.moveTo(x, centerY)
            while (x <= activeEnd - thickness / 2) {
                val y = centerY + amplitude * sin((x / wavelength + phase) * 2 * PI).toFloat()
                path.lineTo(x, y)
                x += 2f
            }
            drawPath(path, activeColor, style = Stroke(width = thickness, cap = StrokeCap.Round))
        }
        val trackStart = (activeEnd + gap + thickness / 2).coerceAtMost(size.width - thickness / 2)
        if (trackStart < size.width - thickness / 2) {
            drawLine(
                color = trackColor,
                start = Offset(trackStart, centerY),
                end = Offset(size.width - thickness / 2, centerY),
                strokeWidth = thickness,
                cap = StrokeCap.Round
            )
        }
        drawCircle(activeColor, radius = 2.dp.toPx(), center = Offset(size.width - thickness / 2, centerY))
    }
}

@Composable
private fun StageRow(stage: Stage) {
    val (container, chip) = when (stage.state) {
        StageState.DONE -> SuccessContainer to "Готово"
        StageState.ACTIVE -> PrimaryContainer to "Сейчас"
        StageState.PENDING -> SurfaceContainerHigh to null
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 62.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .background(container, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            when (stage.state) {
                StageState.DONE -> DrawableIcon(R.drawable.ic_completed, 22.dp, tint = OnSuccessContainer)
                StageState.ACTIVE -> CircularProgressIndicator(
                    color = Primary,
                    trackColor = OnPrimaryContainer.copy(alpha = 0.24f),
                    strokeWidth = 4.dp,
                    modifier = Modifier.size(28.dp)
                )
                StageState.PENDING -> DrawableIcon(R.drawable.ic_circle_dot_dashed, 21.dp)
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                stage.title,
                style = MaterialTheme.typography.titleMedium,
                color = if (stage.state == StageState.PENDING) OnSurfaceVariant else OnSurface,
                fontWeight = if (stage.state == StageState.PENDING) FontWeight.Normal else FontWeight.Medium
            )
            Text(stage.description, style = MaterialTheme.typography.bodySmall, color = OnSurfaceVariant)
        }
        if (chip != null) {
            MetadataChip(
                chip,
                container,
                if (stage.state == StageState.DONE) OnSuccessContainer else OnPrimaryContainer
            )
        }
    }
}

internal fun formatElapsed(seconds: Long): String = "%02d:%02d".format(seconds / 60, seconds % 60)

@Preview(widthDp = 412, heightDp = 915)
@Composable
private fun ProgressPreview() {
    AICodeScreeningTheme { ProgressScreen(SampleData.inProgress, onBack = {}, onCancel = {}) }
}
