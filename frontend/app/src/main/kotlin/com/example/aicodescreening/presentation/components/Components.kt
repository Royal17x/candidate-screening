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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.aicodescreening.model.Complexity
import com.example.aicodescreening.model.Tone
import com.example.aicodescreening.presentation.theme.CardShadow
import com.example.aicodescreening.presentation.theme.DefaultIconTint
import com.example.aicodescreening.presentation.theme.OnPrimary
import com.example.aicodescreening.presentation.theme.OnPrimaryContainer
import com.example.aicodescreening.presentation.theme.OnSuccessContainer
import com.example.aicodescreening.presentation.theme.OnSurface
import com.example.aicodescreening.presentation.theme.OnSurfaceVariant
import com.example.aicodescreening.presentation.theme.OnWarningContainer
import com.example.aicodescreening.presentation.theme.OutlineVariant
import com.example.aicodescreening.presentation.theme.Primary
import com.example.aicodescreening.presentation.theme.PrimaryContainer
import com.example.aicodescreening.presentation.theme.SuccessContainer
import com.example.aicodescreening.presentation.theme.Surface
import com.example.aicodescreening.presentation.theme.SurfaceContainer
import com.example.aicodescreening.presentation.theme.WarningContainer

val CardShape = RoundedCornerShape(16.dp)

/** Карточка с мягкой тенью из макета (0 6 18 rgba(44,32,80,0.07)). */
@Composable
fun Modifier.elevatedCard(shape: Shape = CardShape): Modifier =
    this
        .shadow(elevation = 6.dp, shape = shape, ambientColor = CardShadow, spotColor = CardShadow)
        .background(Surface, shape)

@Composable
fun DrawableIcon(@DrawableRes id: Int, size: Dp, modifier: Modifier = Modifier, tint: Color? = DefaultIconTint) {
    if (tint == null) {
        Image(painter = painterResource(id), contentDescription = null, modifier = modifier.size(size))
    } else {
        Icon(painter = painterResource(id), contentDescription = null, tint = tint, modifier = modifier.size(size))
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

@Composable
fun toneColors(tone: Tone): Pair<Color, Color> = when (tone) {
    Tone.POSITIVE -> SuccessContainer to OnSuccessContainer
    Tone.WARNING -> WarningContainer to OnWarningContainer
    Tone.NEUTRAL -> SurfaceContainer to OnSurfaceVariant
}

@Composable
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
    tint: Color? = DefaultIconTint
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
