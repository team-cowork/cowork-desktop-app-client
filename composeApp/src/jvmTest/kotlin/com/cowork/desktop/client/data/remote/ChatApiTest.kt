package com.cowork.desktop.client.data.remote

import com.cowork.desktop.client.data.network.FakeHttpEngine
import com.cowork.desktop.client.data.network.FakeResponse
import com.cowork.desktop.client.data.network.createHttpClient
import com.cowork.desktop.client.domain.model.ChatAttachment
import com.cowork.desktop.client.domain.model.ChatEmbed
import com.cowork.desktop.client.domain.model.ChatMessageSearchQuery
import com.cowork.desktop.client.domain.model.ThreadStatus
import com.cowork.desktop.client.domain.model.WebhookAuthor
import io.ktor.http.HttpStatusCode
import io.ktor.http.Url
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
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
    fun messageEmbedsAreReadInOrderAndOlderMessagesDefaultToEmpty() = runBlocking {
        val (api, _) = api(
            """{"data":[{"_id":"a","channelId":10,"content":"링크","embeds":[
                {"url":"https://a.test","siteName":"A","title":"제목","description":"설명","imageUrl":"https://a.test/i","color":"#123abc"},
                {"url":"https://b.test","siteName":null,"title":null,"description":null,"imageUrl":null,"color":null}]},
                {"_id":"b","channelId":10,"content":"이전 메시지"}]}""",
        )
        val (current, legacy) = api.getMessages("token", channelId = 10, before = null)
        assertEquals(listOf(
            ChatEmbed("https://a.test", "A", "제목", "설명", "https://a.test/i", "#123abc"),
            ChatEmbed("https://b.test"),
        ), current.embeds)
        assertEquals(emptyList(), legacy.embeds)
    }

    @Test
    fun webhookMessageWithNullAuthorIsParsed() = runBlocking {
        val (api, _) = api(
            """{"data":[{"_id":"m1","teamId":1,"channelId":10,"authorId":null,"webhook":$WEBHOOK,
            "content":"빌드 성공","type":"TEXT","threadId":null,
            "attachments":[{"name":"a.png","size":3,"mimeType":"image/png","spoiler":true}],
            "mentionedMessage":{"_id":"m0","authorId":null,"webhook":$WEBHOOK,"content":"원본","type":"TEXT","createdAt":"2026-01-01T00:00:00Z"}}]}""",
        )

        val message = api.getMessages("token", channelId = 10, before = null).single()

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

    @Test
    fun threadMessagesAreQueriedAndSentByThreadId() = runBlocking {
        val (api, engine) = api("""{"data":[{"_id":"m1","channelId":10,"authorId":2,"content":"x","type":"TEXT","threadId":7}]}""")

        val message = api.getMessages("token", channelId = 10, before = "b1", threadId = 7).single()
        assertEquals(7L, message.threadId)
        val url = engine.requests.single().url
        assertTrue("threadId=7" in url && "before=b1" in url, url)
        assertFalse("limit=" in url, url)

        api.sendMessage(
            "token", channelId = 10, teamId = 1, content = "답글",
            attachments = listOf(ChatAttachment("a.png", 3, "image/png", objectKey = "k1", spoiler = true)),
            clientMessageId = "c1", threadId = 7,
        )
        val body = engine.requests.last().body
        assertTrue(""""threadId":7""" in body && """"spoiler":true""" in body, body)
        assertFalse("parentMessageId" in body, body)
    }

    @Test
    fun attachmentMessageRequiresClientMessageId() = runBlocking {
        val (api, engine) = api("""{"data":{"queued":true}}""")
        assertFailsWith<IllegalArgumentException> {
            api.sendMessage(
                "token", channelId = 10, teamId = 1, content = "",
                attachments = listOf(ChatAttachment("a.png", 3, "image/png", objectKey = "k1")),
            )
        }
        assertTrue(engine.requests.isEmpty())
    }

    @Test
    fun threadResponseCarriesStatusAndTimestamps() = runBlocking {
        val engine = FakeHttpEngine { request ->
            val page = requireNotNull(Url(request.url).parameters["page"]).toInt()
            require(page in 0..1)
            FakeResponse(
                HttpStatusCode.OK,
                """{"status":"OK","code":200,"message":"OK","data":{"content":[{"id":${7 + page},"channelId":10,"name":"논의","parentMessageId":"m1","isArchived":false,
                "status":"PENDING","createdBy":2,"createdAt":"2026-01-01T00:00:00","updatedAt":"2026-01-01T00:00:01"}],
                "totalPages":2}}""",
            )
        }
        val threads = ThreadApi(createHttpClient(engine), "https://gw.test/api/channel").getThreads("token", 10)
        assertEquals(listOf(7L, 8L), threads.map { it.id })
        val thread = threads.first()
        assertEquals(ThreadStatus.PENDING, thread.status)
        assertEquals("2026-01-01T00:00:00", thread.createdAt)
        assertEquals("2026-01-01T00:00:01", thread.updatedAt)
    }
}
