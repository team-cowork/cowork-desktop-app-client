package com.cowork.desktop.client.domain.model

import kotlinx.serialization.Serializable

data class Thread(
    val id: Long,
    val channelId: Long,
    val name: String,
    val parentMessageId: String,
    val isArchived: Boolean,
    val createdBy: Long,
    val status: ThreadStatus,
    val createdAt: String,
    val updatedAt: String,
)

/** cowork-channel ThreadStatus. PENDING은 시작 메시지 검증 전이라 아직 메시지를 보낼 수 없다. */
@Serializable
enum class ThreadStatus { PENDING, ACTIVE, REJECTED }
