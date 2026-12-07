package com.cowork.desktop.client.feature.main.ui

import com.cowork.desktop.client.domain.model.ChatMessage
import com.cowork.desktop.client.domain.model.MessageType
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MessageGroupingTest {
    private fun message(authorId: Long, createdAt: String?) = ChatMessage(
        id = "$authorId-$createdAt",
        teamId = null,
        projectId = null,
        channelId = 1,
        authorId = authorId,
        content = "x",
        parentMessageId = null,
        type = MessageType.Text,
        fileUrl = null,
        fileName = null,
        fileSize = null,
        createdAt = createdAt,
    )

    @Test
    fun groupsOnlySameAuthorWithinSevenMinutes() {
        val first = message(1, "2026-11-23T00:22:00Z")
        assertTrue(first.startsGroupAfter(null))
        assertFalse(message(1, "2026-11-23T00:29:00Z").startsGroupAfter(first))
        assertTrue(message(1, "2026-11-23T00:29:01Z").startsGroupAfter(first))
        assertTrue(message(2, "2026-11-23T00:23:00Z").startsGroupAfter(first))
    }

    @Test
    fun pendingMessageWithoutTimeJoinsRecentGroup() {
        val recent = message(1, OffsetDateTime.now().minusMinutes(1).toString())
        assertFalse(message(1, null).startsGroupAfter(recent))
    }

    @Test
    fun utcTimeIsConvertedAndLocalTimeIsKept() {
        val utc = OffsetDateTime.parse("2026-11-23T00:22:00Z")
        assertEquals(utc.atZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime(), messageDateTime("2026-11-23T00:22:00Z"))
        assertEquals(LocalDateTime.of(2026, 11, 29, 10, 0), messageDateTime("2026-11-29T10:00:00"))
    }

    @Test
    fun labelShowsDateOnlyBeforeToday() {
        val today = LocalDate.of(2026, 11, 29)
        assertEquals("오전 10:00", messageTimeLabel("2026-11-29T10:00:00", today))
        assertEquals("어제 오후 03:05", messageTimeLabel("2026-11-28T15:05:00", today))
        assertEquals("2026. 11. 23. 오전 09:22", messageTimeLabel("2026-11-23T09:22:00", today))
    }
}
