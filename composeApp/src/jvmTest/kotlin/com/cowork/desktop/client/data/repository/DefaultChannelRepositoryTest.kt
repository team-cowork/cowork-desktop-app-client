package com.cowork.desktop.client.data.repository

import com.cowork.desktop.client.data.network.FakeAuthRepository
import com.cowork.desktop.client.data.network.FakeHttpEngine
import com.cowork.desktop.client.data.network.FakeResponse
import com.cowork.desktop.client.data.network.createHttpClient
import com.cowork.desktop.client.data.remote.ChannelApi
import com.cowork.desktop.client.data.remote.MeetingNoteApi
import com.cowork.desktop.client.domain.model.ChannelMember
import com.cowork.desktop.client.domain.model.ChannelType
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val BASE = "https://gw.test/api/channel"

class DefaultChannelRepositoryTest {

    private fun engine(body: String) = FakeHttpEngine { FakeResponse(HttpStatusCode.OK, body) }

    private fun channelRepository(engine: FakeHttpEngine) =
        DefaultChannelRepository(FakeAuthRepository(), ChannelApi(createHttpClient(engine), BASE))

    @Test
    fun decodesChannelAccessUsersWithoutIdOrJoinedAt() = runBlocking {
        val engine = engine("""[{"channelId":9,"userId":42}]""")

        assertEquals(listOf(ChannelMember(9, 42)), channelRepository(engine).getMembers(9))
    }

    @Test
    fun dmChannelIsMarkedAndArchiveFieldsAreParsed() = runBlocking {
        val engine = engine(
            """{"id":9,"teamId":null,"projectId":null,"name":"dm","type":"DM","viewType":"TEXT","description":null,
            "isPrivate":true,"position":0,"createdBy":1,"createdAt":"2026-11-29T10:00:00","updatedAt":"2026-11-29T10:00:00",
            "archived":true,"archivedAt":"2026-11-29T11:00:00","archivedBy":1}""",
        )

        val channel = channelRepository(engine).getChannel(9)

        assertTrue(channel.isDm)
        assertEquals(ChannelType.Text, channel.type)
        assertTrue(channel.archived)
        assertEquals("2026-11-29T11:00:00", channel.archivedAt)
        assertEquals(1L, channel.archivedBy)
    }

    @Test
    fun updateSharedAccountOmitsNullFields() = runBlocking {
        val engine = engine(
            """{"id":3,"channelId":9,"provider":"GITHUB","connectedViaOAuth":true,"createdBy":1}""",
        )

        channelRepository(engine).updateSharedAccount(9, 3, credential = "new-secret")

        assertEquals("""{"credential":"new-secret"}""", engine.requests.single().body)
    }

    @Test
    fun meetingNoteWithoutTemplateRoundTrips() = runBlocking {
        val engine = engine(
            """{"id":1,"channelId":9,"templateId":null,"title":"회의","content":"내용","createdBy":1,
            "createdAt":"2026-11-29T10:00:00","updatedAt":"2026-11-29T10:00:00","attachments":[]}""",
        )
        val repository = DefaultMeetingNoteRepository(FakeAuthRepository(), MeetingNoteApi(createHttpClient(engine), BASE))

        val note = repository.createNote(9, templateId = null, title = "회의", content = "내용")

        assertNull(note.templateId)
        assertEquals("""{"title":"회의","content":"내용"}""", engine.requests.single().body)
    }
}
