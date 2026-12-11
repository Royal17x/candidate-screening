package com.example.aicodescreening.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.aicodescreening.R
import com.example.aicodescreening.presentation.navigation.Tab
import com.example.aicodescreening.presentation.theme.OnSecondaryContainer
import com.example.aicodescreening.presentation.theme.OnSurface
import com.example.aicodescreening.presentation.theme.OnSurfaceVariant
import com.example.aicodescreening.presentation.theme.SecondaryContainer
import com.example.aicodescreening.presentation.theme.SurfaceContainer

/** Верхняя панель со стрелкой «Назад» и необязательным действием справа. */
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
        Item(Tab.Repositories, "История", R.drawable.ic_history),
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
