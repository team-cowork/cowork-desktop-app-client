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
    internal fun confirms(optimistic: ChatMessage): Boolean =
        if (clientMessageId != null) clientMessageId == optimistic.clientMessageId
        else authorId == optimistic.authorId && content == optimistic.content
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
