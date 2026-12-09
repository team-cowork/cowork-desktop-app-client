package com.cowork.desktop.client.feature.main.ui

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.use
import com.cowork.desktop.client.data.network.FakeHttpEngine
import com.cowork.desktop.client.data.network.FakeResponse
import com.cowork.desktop.client.data.network.createHttpClient
import dev.snipme.highlights.model.SyntaxLanguage
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MessageCodeTest {
    @OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
    @Test
    fun messageCodeFenceNumbersLinesFromOne() {
        ImageComposeScene(320, 160) {
            MessageContent("```\nfirst\nsecond\n```")
        }.use { scene ->
            scene.render().close()
            val texts = scene.semanticsOwners.single().getAllSemanticsNodes(mergingEnabled = false)
                .flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }
                .map { it.text }
            assertContains(texts, "1\n2")
        }
    }

    @Test
    fun snippetEnforcesByteLimitWithoutContentLength() = runBlocking {
        val link = githubCodeLinks("https://github.com/a/b/blob/main/x.kt#L1").single()
        val prefix = "한글\n"
        val atLimit = prefix + "x".repeat(1_000_000 - prefix.encodeToByteArray().size)
        var response = FakeResponse(HttpStatusCode.OK, atLimit)
        createHttpClient(FakeHttpEngine { response }).use { client ->
            assertEquals("한글", client.fetchGithubSnippet(link))
            response = response.copy(body = atLimit + "x")
            assertNull(client.fetchGithubSnippet(link))
            response = FakeResponse(HttpStatusCode.NotFound, "Not Found")
            assertNull(client.fetchGithubSnippet(link))
        }
    }

    @Test
    fun findsOnlyGithubFileLinksWithLines() {
        val content = """
            보세요 https://github.com/team-cowork/cowork-server/blob/main/cowork-chat/src/app.ts#L10-L20
            [링크](https://github.com/a/b.c/blob/feature/x/README.md?plain=1#L5)
            줄 없음 https://github.com/a/b/blob/main/x.kt
            저장소 https://github.com/a/b
        """.trimIndent()

        val links = githubCodeLinks(content)

        assertEquals(2, links.size)
        assertEquals("team-cowork/cowork-server", links[0].repository)
        assertEquals("https://raw.githubusercontent.com/team-cowork/cowork-server/main/cowork-chat/src/app.ts", links[0].rawUrl)
        assertEquals("app.ts", links[0].fileName)
        assertEquals("L10-L20", links[0].lineLabel)
        assertEquals("https://raw.githubusercontent.com/a/b.c/feature/x/README.md", links[1].rawUrl)
        assertEquals(5, links[1].endLine)
        assertEquals("L5", links[1].lineLabel)
    }

    @Test
    fun reversedRangeShowsStartLineOnly() {
        assertEquals(7, githubCodeLinks("https://github.com/a/b/blob/main/x.kt#L7-L3").single().endLine)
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
