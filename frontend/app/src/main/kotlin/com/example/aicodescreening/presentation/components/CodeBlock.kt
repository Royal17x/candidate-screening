package com.example.aicodescreening.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.aicodescreening.R
import com.example.aicodescreening.model.CodeLine
import com.example.aicodescreening.presentation.theme.CodeBackground
import com.example.aicodescreening.presentation.theme.CodeHighlight
import com.example.aicodescreening.presentation.theme.CodeKeyword
import com.example.aicodescreening.presentation.theme.CodeMuted
import com.example.aicodescreening.presentation.theme.CodeText
import com.example.aicodescreening.presentation.theme.MonoSmall

private val keywordPattern = Regex(
    "^\\s*(export|const|let|val|var|fun|function|def|return|class|import|async|await|public|private|override|suspend|interface|type)\\b"
)

/** Блок кода с номерами строк и подсветкой строк-свидетельств. */
@Composable
fun CodeBlock(code: List<CodeLine>, language: String, modifier: Modifier = Modifier, onCopy: () -> Unit) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(CodeBackground, RoundedCornerShape(16.dp))
            .padding(start = 10.dp, end = 12.dp, top = 4.dp, bottom = 14.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            DrawableIcon(R.drawable.ic_file_code_2, 16.dp)
            Text(
                language.uppercase(),
                style = MonoSmall,
                color = CodeMuted,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 7.dp)
            )
            IconButton(onClick = onCopy) {
                Icon(painterResource(R.drawable.ic_copy), contentDescription = "Копировать код", tint = Color.Unspecified, modifier = Modifier.size(18.dp))
            }
        }
        val horizontal = rememberScrollState()
        Column(Modifier.horizontalScroll(horizontal)) {
            code.forEach { line ->
                Row(
                    modifier = Modifier
                        .heightIn(min = 20.dp)
                        .background(if (line.highlighted) CodeHighlight else Color.Transparent),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        line.number.toString(),
                        style = MonoSmall.copy(lineHeight = 20.sp),
                        color = CodeMuted,
                        textAlign = TextAlign.End,
                        modifier = Modifier.width(32.dp)
                    )
                    Text(
                        line.text.ifEmpty { " " },
                        style = MonoSmall.copy(lineHeight = 20.sp),
                        color = if (!line.highlighted && keywordPattern.containsMatchIn(line.text)) CodeKeyword else CodeText,
                        softWrap = false
                    )
                }
            }
        }
    }
}
