package com.cowork.desktop.client.feature.main.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.use
import com.cowork.desktop.client.domain.model.ChatEmbed
import com.cowork.desktop.client.domain.model.ChatMessage
import com.cowork.desktop.client.domain.model.MessageType
import dev.snipme.highlights.model.SyntaxLanguage
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MessageCodeTest {
    @OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
    @Test
    fun githubLineLinkShowsTheServerCardAndCodeFenceKeepsItsLineNumbers() {
        val url = "https://github.com/a/b/blob/main/file.kt#L10-L20"
        val message = ChatMessage(
            id = "m1", teamId = null, projectId = null, channelId = 1, authorId = 2,
            content = "```\nfirst\nsecond\n```\n\n$url", parentMessageId = null, type = MessageType.Text,
            fileUrl = null, fileName = null, fileSize = null, createdAt = null,
        )
        val card = ChatEmbed(url, title = "서버에서 받은 제목")
        for (embeds in listOf(emptyList(), listOf(card))) {
            ImageComposeScene(480, 320) {
                Column { MessageContent(message.copy(embeds = embeds)) }
            }.use { scene ->
                scene.render().close()
                val texts = scene.semanticsOwners.single().getAllSemanticsNodes(mergingEnabled = false)
                    .flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }
                    .map { it.text }
                assertContains(texts, "1\n2")
                assertEquals(embeds.size, texts.count { it == card.title })
            }
        }
    }

    @Test
    fun resolvesShortAndFullLanguageNames() {
        assertEquals(SyntaxLanguage.KOTLIN, syntaxLanguage("kt"))
        assertEquals(SyntaxLanguage.KOTLIN, syntaxLanguage("Kotlin"))
        assertEquals(SyntaxLanguage.TYPESCRIPT, syntaxLanguage("ts"))
        assertNull(syntaxLanguage("json"))
        assertNull(syntaxLanguage(""))
        assertNull(syntaxLanguage(null))
    }
}
