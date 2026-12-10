package com.cowork.desktop.client.feature.main.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import com.cowork.desktop.client.domain.model.ChatEmbed
import com.cowork.desktop.client.util.fetchPreviewImage
import io.ktor.client.HttpClient
import org.koin.compose.koinInject
import java.net.URI

internal fun String.asPreviewWebUrl(): String? = takeIf {
    val uri = runCatching { URI(it) }.getOrNull()
    uri != null && !uri.rawAuthority.isNullOrBlank() &&
        (uri.scheme.equals("https", ignoreCase = true) || uri.scheme.equals("http", ignoreCase = true))
}

private val embedColorPattern = Regex("#[0-9a-fA-F]{6}")

@Composable
internal fun MessageEmbedCard(embed: ChatEmbed) {
    val url = remember(embed.url) { embed.url.asPreviewWebUrl() } ?: return
    val colors = MaterialTheme.colorScheme
    val accent = remember(embed.color) {
        embed.color?.takeIf(embedColorPattern::matches)?.let { Color(0xFF000000 or it.drop(1).toLong(16)) }
    } ?: colors.primary
    Column(
        modifier = Modifier.widthIn(max = 400.dp).fillMaxWidth().padding(top = 6.dp)
            .clip(MaterialTheme.shapes.small).background(colors.surfaceContainerHigh)
            .drawBehind { drawRect(accent, size = Size(4.dp.toPx(), size.height)) }
            .padding(start = 16.dp, top = 12.dp, end = 12.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        embed.siteName?.takeIf { it.isNotBlank() }?.let {
            Text(it, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(
            text = buildAnnotatedString {
                val styles = TextLinkStyles(SpanStyle(color = colors.onSecondaryContainer, textDecoration = TextDecoration.Underline))
                withLink(LinkAnnotation.Url(url, styles)) { append(embed.title?.takeIf { it.isNotBlank() } ?: url) }
            },
            style = MaterialTheme.typography.titleSmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        embed.description?.takeIf { it.isNotBlank() }?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = colors.onSurface,
                maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        val imageUrl = remember(embed.imageUrl) { embed.imageUrl?.asPreviewWebUrl() }
        if (imageUrl != null) {
            val httpClient = koinInject<HttpClient>()
            // 같은 URL의 아바타가 캐시에 있어도 카드 이미지의 크기 제한을 적용한다.
            rememberCachedImageBitmap("preview:$imageUrl") { httpClient.fetchPreviewImage(imageUrl) }?.let { image ->
                Image(
                    bitmap = image,
                    contentDescription = null,
                    modifier = Modifier.heightIn(max = 180.dp).clip(MaterialTheme.shapes.small),
                    contentScale = ContentScale.Fit,
                )
            }
        }
    }
}
