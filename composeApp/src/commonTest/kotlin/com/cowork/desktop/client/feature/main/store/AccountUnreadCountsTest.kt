package com.cowork.desktop.client.feature.main.store

import kotlin.test.Test
import kotlin.test.assertEquals

class AccountUnreadCountsTest {
    @Test
    fun accountTotalDeduplicatesChannelsAndKeepsSocketChangesAcrossWorkspaceSwitches() {
        val counts = AccountUnreadCounts().reconcile(
            current = mapOf(9L to 50),
            snapshots = mapOf(null to mapOf(1L to 2), 10L to mapOf(2L to 4), 20L to mapOf(2L to 4, 3L to 7)),
            socketUpdates = mapOf(1L to 0, 3L to 2),
        )
        val state = MainStore.State(unreadCounts = counts)
        assertEquals(6, state.taskbarUnreadCount)
        assertEquals(6, state.clearTeamContent().taskbarUnreadCount)
    }

    @Test
    fun refreshRetainsFailedSourcesAndDropsRemovedTeamsAndHiddenDms() {
        val unread = AccountUnreadCounts()
        val initial = unread.reconcile(
            current = emptyMap(),
            snapshots = mapOf(null to mapOf(1L to 3, 2L to 4), 10L to mapOf(2L to 4), 20L to mapOf(3L to 9)),
            socketUpdates = emptyMap(),
        )
        val refreshed = unread.reconcile(
            current = initial,
            snapshots = mapOf(null to emptyMap(), 10L to null),
            socketUpdates = emptyMap(),
        )
        assertEquals(mapOf(2L to 4), refreshed)
        assertEquals(emptyMap(), unread.reconcile(refreshed, mapOf(10L to emptyMap()), emptyMap()))
    }
}
