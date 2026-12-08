package com.cowork.desktop.client.feature.main.store

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/** null 소스는 DM 목록이다. 조회 실패 시 해당 소스의 마지막 카운터를 유지한다. */
internal class AccountUnreadCounts {
    private val requestSlots = Semaphore(permits = 4)
    private val channelIdsBySource = mutableMapOf<Long?, Set<Long>>()

    suspend fun loadSnapshots(
        sources: Set<Long?>,
        fetch: suspend (teamId: Long?) -> Map<Long, Int>,
    ): Map<Long?, Map<Long, Int>?> = coroutineScope {
        sources.map { teamId ->
            async {
                val counts = try {
                    requestSlots.withPermit { fetch(teamId) }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
                teamId to counts
            }
        }.awaitAll().toMap()
    }

    fun reconcile(
        current: Map<Long, Int>,
        snapshots: Map<Long?, Map<Long, Int>?>,
        socketUpdates: Map<Long, Int>,
    ): Map<Long, Int> {
        val failedSources = snapshots.filterValues { it == null }.keys
        val retained = failedSources.flatMap { channelIdsBySource[it].orEmpty() }.toSet()
        val counts = if (failedSources.isEmpty()) mutableMapOf() else current.toMutableMap()
        for ((source, ids) in channelIdsBySource) {
            if (source !in failedSources) counts.keys.removeAll(ids - retained)
        }
        channelIdsBySource.keys.retainAll(snapshots.keys)
        for ((source, snapshot) in snapshots) {
            if (snapshot == null) continue
            channelIdsBySource[source] = snapshot.keys
            counts.putAll(snapshot)
        }
        // 요청이 진행되는 동안 수신한 절대 카운터가 과거 REST 응답보다 우선한다.
        counts.putAll(socketUpdates)
        return counts
    }
}
