package com.cowork.desktop.client.feature.main.store

import com.cowork.desktop.client.data.remote.ChatSocketEvent.MessageEmbedsUpdated
import com.cowork.desktop.client.domain.model.ChatEmbed
import com.cowork.desktop.client.domain.model.ChatMessage
import com.cowork.desktop.client.domain.model.MeetingNoteTemplate
import com.cowork.desktop.client.domain.model.MessageType
import com.cowork.desktop.client.domain.model.TeamRole
import com.cowork.desktop.client.domain.model.TeamSummary
import com.cowork.desktop.client.domain.model.withoutConfirmedSends
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MainStoreReducerLogicTest {

    @Test
    fun channelManagementIsAvailableToTeamAdminsOrChannelCreator() {
        val team = TeamSummary(1L, "팀", null, TeamRole.Member)
        val state = MainStore.State(teams = listOf(team), selectedTeamId = team.id, accountId = 10L)

        assertTrue(state.canManageChannel(createdBy = 10L))
        assertFalse(state.canManageChannel(createdBy = 20L))
        assertFalse(state.copy(accountId = null).canManageChannel(createdBy = null))
        for (role in listOf(TeamRole.Admin, TeamRole.Owner)) {
            assertTrue(state.copy(teams = listOf(team.copy(myRole = role))).canManageChannel(createdBy = 20L))
        }
    }

    @Test
    fun refreshingTeamsKeepsTheDmHomeOrTheUsersSelectedTeam() {
        val teams = listOf(TeamSummary(1L, "팀", null, TeamRole.Member))
        assertNull(MainStore.State().reduceTeamList(teams).selectedTeamId)
        val selected = MainStore.State(selectedTeamId = 1, selectedChannelId = 2)
        assertEquals(2L, selected.reduceTeamList(teams).selectedChannelId)

        val afterRemoval = selected.reduceTeamList(teams.map { it.copy(id = 3) })
        assertNull(afterRemoval.selectedTeamId)
        assertNull(afterRemoval.selectedChannelId)
    }

    @Test
    fun teamHistoryTraversesDmHomeAndDiscardsForwardVisitsWhenBranching() {
        val home = MainStore.State()
        assertFalse(home.canGoBack)
        val team = home.navigateTeam(MainStore.Intent.SelectTeam(1))
        val another = team.navigateTeam(MainStore.Intent.SelectTeam(2))
        val back = another.navigateTeam(MainStore.Intent.GoBack)
        assertEquals(1L, back.selectedTeamId)
        assertNull(back.navigateTeam(MainStore.Intent.GoBack).selectedTeamId)
        assertEquals(2L, back.navigateTeam(MainStore.Intent.GoForward).selectedTeamId)
        assertEquals(back, back.navigateTeam(MainStore.Intent.SelectTeam(1)))
        assertFalse(back.navigateTeam(MainStore.Intent.SelectTeam(3)).canGoForward)
    }

    @Test
    fun teamHistorySkipsRevokedTeamsAndDuplicateStops() {
        val state = MainStore.State()
            .navigateTeam(MainStore.Intent.SelectTeam(1))
            .navigateTeam(MainStore.Intent.SelectTeam(2))
            .navigateTeam(MainStore.Intent.SelectTeam(1))
        val available = listOf(TeamSummary(1L, "팀", null, TeamRole.Member))
        val home = state.reduceTeamList(available).navigateTeam(MainStore.Intent.GoBack)
        assertNull(home.selectedTeamId)
        assertFalse(home.canGoBack)
        assertFalse(home.reduceTeamList(emptyList()).canGoForward)
    }

    @Test
    fun selectingProjectClearsSelectedChannel() {
        val state = MainStore.State(
            selectedChannelId = 11,
            selectedProjectId = 22,
            chatDraft = "다른 채널로 보내면 안 되는 초안",
        )

        val result = state.reduceProjectSelection(projectId = 33)

        assertNull(result.selectedChannelId)
        assertEquals(33, result.selectedProjectId)
        assertEquals("", result.chatDraft)
    }

    @Test
    fun moveItemAppliesRequestedOrderOnce() {
        val result = listOf(1L, 2L, 3L).moveItem(fromIndex = 0, toIndex = 1)

        assertEquals(listOf(2L, 1L, 3L), result)
    }

    @Test
    fun inactiveMeetingTemplateIsNotUsedAsCreationFallback() {
        val state = MainStore.State(
            createNoteTitle = "주간 회의",
            meetingNoteTemplates = listOf(
                MeetingNoteTemplate(
                    id = 1,
                    channelId = 2,
                    name = "비활성 템플릿",
                    isActive = false,
                    createdBy = 3,
                    sections = emptyList(),
                ),
            ),
        )

        assertNull(state.activeTemplate)
        assertFalse(state.canSubmitNote)
    }

    private fun message(id: String, clientMessageId: String? = null, threadId: Long? = null, content: String = "안녕") = ChatMessage(
        id = id,
        teamId = 1,
        projectId = null,
        channelId = 10,
        authorId = 2,
        content = content,
        parentMessageId = null,
        type = MessageType.Text,
        fileUrl = null,
        fileName = null,
        fileSize = null,
        createdAt = null,
        clientMessageId = clientMessageId,
        threadId = threadId,
    )

    @Test
    fun receivedMessageReplacesOptimisticByClientMessageId() {
        val optimistic = message("optimistic-1", clientMessageId = "optimistic-1")
        val state = MainStore.State(selectedChannelId = 10, messages = listOf(optimistic))

        val result = state.reduceReceivedMessage(message("m1", clientMessageId = "optimistic-1"))

        assertEquals(listOf("m1"), result.messages.map { it.id })
    }

    @Test
    fun receivedMessageKeepsAnotherSendWithTheSameContentPending() {
        val first = message("optimistic-1", clientMessageId = "optimistic-1")
        val second = message("optimistic-2", clientMessageId = "optimistic-2")
        val state = MainStore.State(selectedChannelId = 10, messages = listOf(second, first))

        val result = state.reduceReceivedMessage(message("m1", clientMessageId = "optimistic-1"))

        assertEquals(listOf("m1", "optimistic-2"), result.messages.map { it.id })
    }

    @Test
    fun receivedMessageWithoutClientIdConfirmsMatchingAuthorAndContent() {
        val optimistic = message("optimistic-1", clientMessageId = "optimistic-1")
        val received = message("m1")

        assertTrue(received.confirms(optimistic))
        assertFalse(received.copy(authorId = 3).confirms(optimistic))
        assertFalse(received.copy(content = "다음 메시지").confirms(optimistic))
        assertFalse(received.copy(parentMessageId = "다른 답장").confirms(optimistic))
    }

    @Test
    fun receivedMessageIsDeduplicatedById() {
        val state = MainStore.State(selectedChannelId = 10, messages = listOf(message("m1"), message("m0")))

        val result = state.reduceReceivedMessage(message("m1"))

        assertEquals(listOf("m1", "m0"), result.messages.map { it.id })
    }

    @Test
    fun replayedUnkeyedMessageDoesNotAcknowledgeANewIdenticalSend() {
        val first = message("optimistic-1", clientMessageId = "optimistic-1")
        val second = message("optimistic-2", clientMessageId = "optimistic-2")
        val state = MainStore.State(selectedChannelId = 10, messages = listOf(second, first, message("old")))

        val replay = state.reduceReceivedMessage(message("old"))
        assertEquals(state.messages, replay.messages)
        val acknowledged = replay.reduceReceivedMessage(message("new"))
        assertEquals(listOf("new", second.id, "old"), acknowledged.messages.map { it.id })
        assertEquals(acknowledged.messages, acknowledged.reduceReceivedMessage(message("new")).messages)
    }

    @Test
    fun pollingAnOldPageKeepsTheIdenticalSendPending() {
        val pending = message("optimistic-1", clientMessageId = "optimistic-1")
        val old = message("old")
        val rows = listOf(pending, old)
        assertEquals(rows, rows.withoutConfirmedSends(listOf(old, message("older"))))
        assertEquals(listOf(old), rows.withoutConfirmedSends(listOf(message("new"), old)))
    }

    @Test
    fun pageAcknowledgesExactKeysFirstAndUsesEachServerIdOnce() {
        val first = message("optimistic-1", clientMessageId = "optimistic-1")
        val second = message("optimistic-2", clientMessageId = "optimistic-2")
        val third = message("optimistic-3", clientMessageId = "optimistic-3")
        val rows = listOf(third, second, first)
        val unkeyed = message("new")
        val keyed = message("saved-first", clientMessageId = first.clientMessageId)
        assertEquals(listOf(third), rows.withoutConfirmedSends(listOf(unkeyed, keyed, unkeyed)))
    }

    @Test
    fun replayedCreationEventKeepsEditedContentAndPosition() {
        val editedA = message("a", content = "수정됨").copy(isEdited = true)
        val state = MainStore.State(selectedChannelId = 10, messages = listOf(message("b"), editedA))

        val result = state.reduceReceivedMessage(message("a", content = "원본"))

        assertEquals(listOf("b", "a"), result.messages.map { it.id })
        assertEquals("수정됨", result.messages.last().content)
    }

    @Test
    fun clearingTeamContentDropsSelectedChannelAndMessages() {
        val state = MainStore.State(selectedTeamId = 1, selectedChannelId = 10, messages = listOf(message("m1")))

        val cleared = state.clearTeamContent()

        assertNull(cleared.selectedChannelId)
        assertTrue(cleared.messages.isEmpty())
    }

    @Test
    fun threadMessageIsNotAddedToChannelList() {
        val state = MainStore.State(selectedChannelId = 10)

        assertTrue(state.reduceReceivedMessage(message("m1", threadId = 7)).messages.isEmpty())
    }

    @Test
    fun embedUpdateReplacesAndClearsOnlyTheMatchingRowInChannelsAndThreads() {
        val old = listOf(ChatEmbed("https://old.test"), ChatEmbed("https://b.test"))
        val updated = listOf(ChatEmbed("https://new.test"))
        for (threadId in listOf(null, 7L)) {
            val first = message("m1", threadId = threadId).copy(embeds = old, isPinned = true)
            val second = message("m2", threadId = threadId).copy(embeds = old)
            val rows = listOf(first, second)
            val replaced = rows.withEmbedUpdate(MessageEmbedsUpdated("m1", updated))
            assertEquals(listOf(first.copy(embeds = updated), second), replaced)
            assertEquals(listOf(first.copy(embeds = emptyList()), second), replaced.withEmbedUpdate(MessageEmbedsUpdated("m1", emptyList())))
            assertEquals(rows, rows.withEmbedUpdate(MessageEmbedsUpdated("other", updated)))
        }
    }

    @Test
    fun staleFetchUsesLatestSocketUpdateIncludingRemoval() = runBlocking {
        val updates = MessageEmbedUpdates()
        val stale = message("m1").copy(embeds = listOf(ChatEmbed("https://old.test")))
        val fresh = message("m2").copy(embeds = listOf(ChatEmbed("https://new.test")))
        val loaded = updates.load {
            updates.record(MessageEmbedsUpdated("m1", fresh.embeds))
            updates.record(MessageEmbedsUpdated("m1", emptyList()))
            updates.record(MessageEmbedsUpdated("m2", fresh.embeds))
            listOf(stale, message("m2"))
        }
        assertEquals(listOf(stale.copy(embeds = emptyList()), fresh), loaded)
        assertEquals(listOf(stale), updates.load { listOf(stale) })
    }

    @Test
    fun editedMessageIsMarkedEdited() {
        val state = MainStore.State(messages = listOf(message("m1")))

        val edited = state.reduceMessageEdited("m1", "수정").messages.single()

        assertEquals("수정", edited.content)
        assertTrue(edited.isEdited)
    }
}
