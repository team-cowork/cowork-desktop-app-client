package com.cowork.desktop.client.feature.main.store

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class AccountUnreadLoadingTest {
    @Test
    fun overlapsUpToFourRequestsAndIsolatesSourceFailures() = runBlocking {
        val sources = setOf(null, 1L, 2L, 3L, 4L, 5L)
        var active = 0
        var peak = 0
        val snapshots = AccountUnreadCounts().loadSnapshots(sources) { teamId ->
            active++
            peak = maxOf(peak, active)
            try {
                yield()
                if (teamId == 2L) error("Team unavailable")
                mapOf((teamId ?: 0L) to 1)
            } finally {
                active--
            }
        }

        assertEquals(4, peak)
        assertEquals(sources.associateWith { if (it == 2L) null else mapOf((it ?: 0L) to 1) }, snapshots)
    }

    @Test
    fun propagatesCancellation(): Unit = runBlocking {
        assertFailsWith<CancellationException> {
            AccountUnreadCounts().loadSnapshots(setOf(null)) { throw CancellationException() }
        }
    }
}
