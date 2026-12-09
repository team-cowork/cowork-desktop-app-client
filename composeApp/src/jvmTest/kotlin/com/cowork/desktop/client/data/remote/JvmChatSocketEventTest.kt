package com.cowork.desktop.client.data.remote

import com.cowork.desktop.client.domain.model.MessageType
import com.cowork.desktop.client.domain.model.ChatEmbed
import com.cowork.desktop.client.domain.model.WebhookAuthor
import org.json.JSONObject
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class JvmChatSocketEventTest {
    private val socket = JvmChatSocket()

    @AfterTest
    fun tearDown() = socket.disconnect()

    private fun handle(name: String, json: String) = socket.handleServerEvent(name, JSONObject(json))

    @Test
    fun messageAndSubsequentUpdatesCarryTheWholeEmbedList() {
        val embeds = """[{"url":"https://a.test","title":"제목","siteName":"A","description":"설명","color":"#336699","imageUrl":"https://a.test/i"},{"url":"https://b.test","title":null}]"""
        val expected = listOf(ChatEmbed("https://a.test", "A", "제목", "설명", "https://a.test/i", "#336699"), ChatEmbed("https://b.test"))
        val message = handle("message", """{"id":"m1","channelId":10,"content":"링크","embeds":$embeds}""")
        assertEquals(expected, assertIs<ChatSocketEvent.MessageReceived>(message).message.embeds)

        val name = "message:embeds:updated"
        assertEquals(ChatSocketEvent.MessageEmbedsUpdated("m1", expected), handle(name, """{"messageId":"m1","embeds":$embeds}"""))
        assertEquals(ChatSocketEvent.MessageEmbedsUpdated("m1", emptyList()), handle(name, """{"messageId":"m1","embeds":[]}"""))
        assertNull(handle(name, """{"messageId":"m1"}"""))
        assertNull(handle(name, """{"embeds":[]}"""))
    }

    @Test
    fun webhookMessageIsDeliveredWithThreadIdAndSpoiler() {
        val event = handle(
            "message",
            """{"_id":"m1","channelId":10,"authorId":null,"webhook":{"id":5,"name":"CI 봇","avatarUrl":"https://a.test/x.png"},
            "content":"빌드 성공","type":"file","threadId":7,"parentMessageId":null,
            "attachments":[{"name":"a.png","size":3,"mimeType":"image/png","spoiler":true}],
            "mentionedMessage":{"_id":"m0","authorId":null,"content":"원본","type":"FUTURE_TYPE"}}""",
        )

        val message = assertIs<ChatSocketEvent.MessageReceived>(event).message
        assertEquals(MessageType.File, message.type)
        assertEquals(emptyList(), message.embeds)
        assertEquals(MessageType.Unknown, message.mentionedMessage?.type)
        assertNull(message.authorId)
        assertEquals(WebhookAuthor(5, "CI 봇", "https://a.test/x.png"), message.webhook)
        assertEquals(7L, message.threadId)
        assertNull(message.parentMessageId)
        assertTrue(message.attachments.single().spoiler)
        assertEquals("m0", message.mentionedMessage?.id)
    }

    @Test
    fun threadEventsAreParsed() {
        val thread = """{"id":7,"channelId":10,"name":"논의","parentMessageId":"m1","isArchived":true,"createdBy":2}"""
        val expected = ChatSocketThread(7, 10, "논의", "m1", isArchived = true, createdBy = 2)

        assertEquals(ChatSocketEvent.ThreadCreated(expected), handle("thread:created", thread))
        assertEquals(ChatSocketEvent.ThreadUpdated(expected), handle("thread:updated", thread))
        assertEquals(
            ChatSocketEvent.ThreadRejected(threadId = 7, channelId = 10, parentMessageId = "m1"),
            handle("thread:rejected", """{"id":7,"channelId":10,"parentMessageId":"m1"}"""),
        )
    }

    @Test
    fun accessRevokedRoomsAreNotRejoined() {
        socket.joinChannel(10)
        socket.joinChannel(11)
        socket.joinTeam(1)

        assertEquals(ChatSocketEvent.ChannelAccessRevoked(10), handle("channel:access:revoked", """{"channelId":10}"""))
        assertEquals(ChatSocketEvent.TeamAccessRevoked(1), handle("team:access:revoked", """{"teamId":1}"""))

        assertEquals(setOf(11L), socket.joinedChannelIds.toSet())
        assertFalse(1L in socket.joinedTeamIds)
    }

    @Test
    fun channelAndProjectEventsCarryNewFields() {
        val channel = assertIs<ChatSocketEvent.ChannelCreated>(
            handle(
                "channel:created",
                """{"channelId":10,"teamId":1,"projectId":3,"name":"dev","type":"TEXT","viewType":"TEXT",
                "description":null,"isPrivate":false,"position":4,"archived":true}""",
            ),
        ).channel
        assertEquals(3L, channel.projectId)
        assertEquals(4, channel.position)
        assertTrue(channel.archived)

        val project = assertIs<ChatSocketEvent.ProjectUpdated>(
            handle(
                "project:updated",
                """{"projectId":3,"teamId":1,"createdBy":2,"name":"p","description":null,"status":"ACTIVE","position":1}""",
            ),
        ).project
        assertEquals(2L, project.createdBy)
        assertEquals(1, project.position)
    }
}
