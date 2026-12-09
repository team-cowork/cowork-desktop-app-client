package com.cowork.desktop.client.domain.model

import kotlinx.serialization.Serializable

data class ChatMessage(
    val id: String,
    val teamId: Long?,
    val projectId: Long?,
    val channelId: Long,
    val authorId: Long?,
    val content: String,
    val parentMessageId: String?,
    val type: MessageType,
    val fileUrl: String?,
    val fileName: String?,
    val fileSize: Long?,
    val createdAt: String?,
    val attachments: List<ChatAttachment> = emptyList(),
    val reactions: List<ChatReaction> = emptyList(),
    val isEdited: Boolean = false,
    val isPinned: Boolean = false,
    val clientMessageId: String? = null,
    val mentions: List<Long> = emptyList(),
    val mentionedMessage: MentionedChatMessage? = null,
    val updatedAt: String? = null,
    val webhook: WebhookAuthor? = null,
    /** 스레드 메시지면 스레드 ID. parentMessageId는 인라인 답장 대상이다. */
    val threadId: Long? = null,
    val embeds: List<ChatEmbed> = emptyList(),
) {
    internal val isOptimistic: Boolean get() = id.startsWith("optimistic-")

    internal fun confirms(optimistic: ChatMessage): Boolean =
        if (clientMessageId != null) clientMessageId == optimistic.clientMessageId
        else channelId == optimistic.channelId && threadId == optimistic.threadId &&
            parentMessageId == optimistic.parentMessageId && type == optimistic.type &&
            authorId == optimistic.authorId && content == optimistic.content
}

/** 목록은 최신순이다. 키가 없는 새 메시지는 대기 중인 전송과 하나씩 대응한다. */
internal fun List<ChatMessage>.withoutConfirmedSends(received: List<ChatMessage>): List<ChatMessage> {
    val pending = filter(ChatMessage::isOptimistic).toMutableList()
    if (pending.isEmpty()) return this

    val knownIds = mapTo(hashSetOf(), ChatMessage::id)
    val oldestKnownId = lastOrNull { !it.isOptimistic }?.id
    val keyed = received.filter { it.clientMessageId != null }
    val newUnkeyed = received.takeWhile { it.id != oldestKnownId }
        .filter { it.clientMessageId == null && it.id !in knownIds }
    val confirmed = mutableSetOf<String>()
    for (saved in (keyed + newUnkeyed).distinctBy(ChatMessage::id)) {
        val index = pending.indexOfLast(saved::confirms)
        if (index >= 0) confirmed += pending.removeAt(index).id
    }
    return if (confirmed.isEmpty()) this else filterNot { it.id in confirmed }
}

@Serializable
data class ChatEmbed(
    val url: String,
    val siteName: String? = null,
    val title: String? = null,
    val description: String? = null,
    val imageUrl: String? = null,
    val color: String? = null,
)

enum class MessageType {
    Text,
    File,
    System,
    Unknown,
}
