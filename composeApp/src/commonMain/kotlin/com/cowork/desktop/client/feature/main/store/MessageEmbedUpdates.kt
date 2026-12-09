package com.cowork.desktop.client.feature.main.store

import com.cowork.desktop.client.data.remote.ChatSocketEvent.MessageEmbedsUpdated
import com.cowork.desktop.client.domain.model.ChatEmbed
import com.cowork.desktop.client.domain.model.ChatMessage

internal fun List<ChatMessage>.withEmbedUpdate(update: MessageEmbedsUpdated): List<ChatMessage> {
    val index = indexOfFirst { it.id == update.messageId }
    if (index < 0) return this
    return toMutableList().apply { this[index] = this[index].copy(embeds = update.embeds) }
}

/** 조회가 끝나기 전에 받은 소켓 갱신만 해당 응답에 덧씌운다. 호출은 모두 UI 스레드에서 이뤄진다. */
internal class MessageEmbedUpdates {
    private val pendingLoads = mutableListOf<MutableMap<String, List<ChatEmbed>>>()

    fun record(update: MessageEmbedsUpdated) {
        pendingLoads.forEach { it[update.messageId] = update.embeds }
    }

    suspend fun load(fetch: suspend () -> List<ChatMessage>): List<ChatMessage> {
        val updates = mutableMapOf<String, List<ChatEmbed>>()
        pendingLoads.add(updates)
        try {
            val messages = fetch()
            if (updates.isEmpty()) return messages
            return messages.map { message ->
                updates[message.id]?.let { message.copy(embeds = it) } ?: message
            }
        } finally {
            pendingLoads.removeAll { it === updates }
        }
    }
}
