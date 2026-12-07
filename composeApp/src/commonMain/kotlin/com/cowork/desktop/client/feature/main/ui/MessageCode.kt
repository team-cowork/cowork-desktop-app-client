package com.cowork.desktop.client.feature.main.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.snipme.highlights.Highlights
import dev.snipme.highlights.model.BoldHighlight
import dev.snipme.highlights.model.ColorHighlight
import dev.snipme.highlights.model.SyntaxLanguage
import dev.snipme.highlights.model.SyntaxThemes

// Discord처럼 ```kt 같은 짧은 이름도 받는다. 전체 이름은 SyntaxLanguage.getByName이 찾는다.
private val languageAliases = mapOf(
    "kt" to SyntaxLanguage.KOTLIN,
    "kts" to SyntaxLanguage.KOTLIN,
    "js" to SyntaxLanguage.JAVASCRIPT,
    "jsx" to SyntaxLanguage.JAVASCRIPT,
    "mjs" to SyntaxLanguage.JAVASCRIPT,
    "ts" to SyntaxLanguage.TYPESCRIPT,
    "tsx" to SyntaxLanguage.TYPESCRIPT,
    "py" to SyntaxLanguage.PYTHON,
    "rb" to SyntaxLanguage.RUBY,
    "rs" to SyntaxLanguage.RUST,
    "sh" to SyntaxLanguage.SHELL,
    "bash" to SyntaxLanguage.SHELL,
    "zsh" to SyntaxLanguage.SHELL,
    "cs" to SyntaxLanguage.CSHARP,
    "h" to SyntaxLanguage.C,
    "cc" to SyntaxLanguage.CPP,
    "hpp" to SyntaxLanguage.CPP,
    "c++" to SyntaxLanguage.CPP,
    "pl" to SyntaxLanguage.PERL,
    "coffee" to SyntaxLanguage.COFFEESCRIPT,
)

internal fun syntaxLanguage(name: String?): SyntaxLanguage? =
    name?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }?.let { languageAliases[it] ?: SyntaxLanguage.getByName(it) }

// 지원하지 않는 언어는 엉뚱한 색이 섞이지 않게 강조 없이 둔다.
private fun highlightCode(code: String, language: SyntaxLanguage?, darkMode: Boolean): AnnotatedString {
    if (language == null) return AnnotatedString(code)
    val highlights = Highlights.Builder(code = code, language = language, theme = SyntaxThemes.default(darkMode))
        .build()
        .getHighlights()
    return buildAnnotatedString {
        append(code)
        highlights.forEach {
            val style = when (it) {
                is ColorHighlight -> SpanStyle(color = Color(it.rgb).copy(alpha = 1f))
                is BoldHighlight -> SpanStyle(fontWeight = FontWeight.Bold)
            }
            addStyle(style, it.location.start, it.location.end)
        }
    }
}

/** 코드 블록을 언어에 맞게 강조해 그린다. [firstLine]을 주면 왼쪽에 줄 번호를 붙인다. */
@Composable
internal fun CodeBlock(code: String, language: String?, firstLine: Int? = null) {
    val darkMode = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val highlighted = remember(code, language, darkMode) { highlightCode(code, syntaxLanguage(language), darkMode) }
    val style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
    Surface(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.06f),
    ) {
        Row(Modifier.padding(10.dp)) {
            if (firstLine != null) {
                DisableSelection {
                    Text(
                        text = (firstLine until firstLine + code.lines().size).joinToString("\n"),
                        modifier = Modifier.padding(end = 12.dp),
                        style = style,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.End,
                    )
                }
            }
            Text(
                text = highlighted,
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                style = style,
                color = MaterialTheme.colorScheme.onBackground,
                softWrap = false,
            )
        }
    }
}
