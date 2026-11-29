package com.cowork.desktop.client.data.remote

import com.cowork.desktop.client.data.network.FakeHttpEngine
import com.cowork.desktop.client.data.network.FakeResponse
import com.cowork.desktop.client.data.network.createHttpClient
import com.cowork.desktop.client.domain.model.ChatMessageSearchQuery
import com.cowork.desktop.client.domain.model.WebhookAuthor
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val BASE = "https://gw.test/api/chat"
private const val WEBHOOK = """{"id":5,"name":"CI 봇","avatarUrl":null}"""

class ChatApiTest {

    private fun api(body: String): Pair<ChatApi, FakeHttpEngine> {
        val engine = FakeHttpEngine { FakeResponse(HttpStatusCode.OK, body) }
        return ChatApi(createHttpClient(engine), BASE) to engine
    }

    @Test
    fun webhookMessageWithNullAuthorIsParsed() = runBlocking {
        val (api, _) = api(
            """{"data":[{"_id":"m1","teamId":1,"channelId":10,"authorId":null,"webhook":$WEBHOOK,
            "content":"빌드 성공","type":"TEXT","threadId":null,
            "attachments":[{"name":"a.png","size":3,"mimeType":"image/png","spoiler":true}],
            "mentionedMessage":{"_id":"m0","authorId":null,"webhook":$WEBHOOK,"content":"원본","type":"TEXT","createdAt":"2026-01-01T00:00:00Z"}}]}""",
        )

        val message = api.getMessages("token", channelId = 10, before = null, limit = 50).single()

        assertNull(message.authorId)
        assertEquals(WebhookAuthor(5, "CI 봇", null), message.webhook)
        assertTrue(message.attachments.single().spoiler)
        assertNull(message.mentionedMessage?.authorId)
        assertEquals("CI 봇", message.mentionedMessage?.webhook?.name)
    }

    @Test
    fun webhookSearchResultAndDmPreviewAreParsed() = runBlocking {
        val (searchApi, _) = api(
            """{"data":{"messages":[{"messageId":"m1","channelId":10,"authorId":null,"webhook":$WEBHOOK,
            "content":"빌드","highlight":[],"type":"TEXT","hasAttachments":true,
            "attachments":[{"name":"log.txt","size":9,"mimeType":"text/plain","spoiler":false}],
            "isPinned":false,"createdAt":"2026-01-01T00:00:00Z"}],"nextCursor":null}}""",
        )
        val item = searchApi.searchTeamMessages("token", teamId = 1, ChatMessageSearchQuery("빌드")).messages.single()
        assertNull(item.authorId)
        assertEquals("CI 봇", item.webhook?.name)
        assertEquals("log.txt", item.attachments.single().name)

        val (dmApi, _) = api(
            """{"data":[{"channelId":3,"otherUserId":null,"unreadCount":0,"lastMessage":{"messageId":"m1",
            "authorId":null,"webhook":$WEBHOOK,"content":"x","type":"TEXT","createdAt":"2026-01-01T00:00:00Z"}}]}""",
        )
        val preview = dmApi.getDms("token").single().lastMessage
        assertNull(preview?.authorId)
        assertEquals(5L, preview?.webhook?.id)
    }
}
