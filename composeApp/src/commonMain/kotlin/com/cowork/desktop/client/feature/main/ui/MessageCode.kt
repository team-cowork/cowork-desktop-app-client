package com.cowork.desktop.client.feature.main.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.cowork.desktop.client.util.RemoteImageCache
import dev.snipme.highlights.Highlights
import dev.snipme.highlights.model.BoldHighlight
import dev.snipme.highlights.model.ColorHighlight
import dev.snipme.highlights.model.SyntaxLanguage
import dev.snipme.highlights.model.SyntaxThemes
import io.ktor.client.HttpClient
import io.ktor.client.plugins.expectSuccess
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.charset
import io.ktor.http.contentLength
import io.ktor.http.isSuccess
import io.ktor.utils.io.charsets.Charsets
import io.ktor.utils.io.charsets.decode
import io.ktor.utils.io.readBuffer
import org.koin.compose.koinInject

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

/** 코드 블록의 줄 번호는 [firstLine]부터 표시한다. */
@Composable
internal fun CodeBlock(code: String, language: String?, firstLine: Int = 1) {
    val darkMode = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val highlighted = remember(code, language, darkMode) { highlightCode(code, syntaxLanguage(language), darkMode) }
    val style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
    Surface(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.06f),
    ) {
        Row(Modifier.padding(10.dp)) {
            DisableSelection {
                Text(
                    text = (firstLine until firstLine + code.lines().size).joinToString("\n"),
                    modifier = Modifier.padding(end = 12.dp),
                    style = style,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End,
                )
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

/** GitHub 파일 링크 중 줄 번호(#L10 또는 #L10-L20)까지 가리키는 것. */
internal data class GithubCodeLink(
    val url: String,
    val repository: String,
    val refAndPath: String,
    val startLine: Int,
    val endLine: Int,
) {
    // 브랜치 이름에 /가 들어가도 raw 주소는 blob 뒤 경로를 그대로 이어 붙이면 된다.
    val rawUrl get() = "https://raw.githubusercontent.com/$repository/$refAndPath"
    val fileName get() = refAndPath.substringAfterLast('/')
    val lineLabel get() = if (startLine == endLine) "L$startLine" else "L$startLine-L$endLine"
}

private val githubCodeLinkPattern =
    Regex("""https://github\.com/([\w.-]+/[\w.-]+)/blob/([^\s?#)>]+)(?:\?[^\s#)>]*)?#L(\d+)(?:-L(\d+))?""")

internal fun githubCodeLinks(content: String): List<GithubCodeLink> =
    githubCodeLinkPattern.findAll(content).mapNotNull { match ->
        val (repository, refAndPath, start, end) = match.destructured
        val startLine = start.toIntOrNull()?.takeIf { it > 0 } ?: return@mapNotNull null
        val endLine = end.toIntOrNull()?.coerceAtLeast(startLine) ?: startLine
        GithubCodeLink(match.value, repository, refAndPath, startLine, endLine)
    }.distinct().toList()

private const val MaxEmbedLines = 30
private const val MaxGithubFileBytes = 1_000_000

// 공개 저장소 파일만 가져온다. 비공개 저장소는 404라 임베드 없이 링크만 남는다.
private val githubSnippetCache = RemoteImageCache<String>(maxEntries = 64)

internal suspend fun HttpClient.fetchGithubSnippet(link: GithubCodeLink): String? =
    prepareGet(link.rawUrl) {
        // 오류 응답 본문도 Ktor가 예외에 담기 위해 전부 읽지 않도록 한다.
        expectSuccess = false
    }.execute { response ->
        if (!response.status.isSuccess() || (response.contentLength() ?: 0L) > MaxGithubFileBytes) return@execute null
        val channel = response.bodyAsChannel()
        val body = channel.readBuffer(MaxGithubFileBytes + 1)
        channel.closedCause?.let { throw it }
        if (body.size > MaxGithubFileBytes) return@execute null
        val charset = response.charset() ?: Charsets.UTF_8
        charset.newDecoder().decode(body).lineSequence()
            .drop(link.startLine - 1)
            .take(minOf(link.endLine - link.startLine + 1, MaxEmbedLines))
            .toList()
            .takeIf { it.isNotEmpty() }
            ?.joinToString("\n")
    }

@Composable
private fun rememberGithubSnippet(link: GithubCodeLink): String? {
    val httpClient = koinInject<HttpClient>()
    return produceState(initialValue = githubSnippetCache.peek(link.url), link.url) {
        if (value != null) return@produceState
        value = githubSnippetCache.get(link.url) { httpClient.fetchGithubSnippet(link) }
    }.value
}

/** 메시지에 들어 있는 GitHub 코드 링크를 GitHub 퍼머링크처럼 코드 미리보기로 보여 준다. */
@Composable
internal fun GithubCodeEmbed(link: GithubCodeLink) {
    val snippet = rememberGithubSnippet(link) ?: return
    val uriHandler = LocalUriHandler.current
    Surface(
        modifier = Modifier.widthIn(max = 640.dp).padding(top = 6.dp),
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            DisableSelection {
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { uriHandler.openUri(link.url) },
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        link.fileName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(link.lineLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        link.repository,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.End,
                    )
                }
            }
            CodeBlock(snippet, language = link.fileName.substringAfterLast('.', ""), firstLine = link.startLine)
            if (link.endLine - link.startLine + 1 > MaxEmbedLines) {
                Text(
                    "${MaxEmbedLines}줄까지만 표시합니다",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
