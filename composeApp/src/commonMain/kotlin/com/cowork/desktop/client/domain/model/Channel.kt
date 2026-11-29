package com.cowork.desktop.client.domain.model

data class Channel(
    val id: Long,
    val teamId: Long?,
    val projectId: Long?,
    val name: String,
    val type: ChannelType,
    val description: String?,
    val isPrivate: Boolean,
    val position: Int,
    val createdBy: Long? = null,
    val createdAt: String? = null,
    val updatedAt: String? = null,
    // 서버 type=DM. 채팅은 텍스트 채널과 같게 동작하므로 type은 Text로 두고 따로 구분한다.
    val isDm: Boolean = false,
    val archived: Boolean = false,
    val archivedAt: String? = null,
    val archivedBy: Long? = null,
)

/** 채널을 볼 수 있는 사용자. 서버가 팀 역할 정책으로 계산하며 직접 추가·삭제하는 API는 없다. */
data class ChannelMember(
    val channelId: Long,
    val userId: Long,
)

enum class ChannelType {
    Text,
    Voice,
    Webhook,
    MeetingNote,
    AccountShare,
    FileShare,
    Unknown,
}
