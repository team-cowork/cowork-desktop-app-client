package com.cowork.desktop.client.domain.model

data class TeamSettings(
    val tagSpamBlock: Boolean? = null,
    val nicknameFormatEnforced: Boolean? = null,
    val nicknameFormatExample: String? = null,
)

/**
 * The preference service currently has no supported project-setting fields.
 * GET and PUT therefore use an empty JSON object until that server schema is extended.
 */
data object ProjectSettings

data class VoiceChannelSettings(
    val bitrate: Int? = null,
    val maxParticipants: Int? = null,
)

/** 웹훅 설정은 웹훅 관리 API로 옮겨졌고 텍스트 채널 설정은 슬로우 모드만 남았다. */
data class TextChannelSettings(
    val slowmodeSeconds: Int? = null,
)

/** 0~21600초, 0이면 슬로우 모드 해제. */
data class TextChannelSettingsUpdate(
    val slowmodeSeconds: Int,
)

enum class NotificationLevel {
    All,
    Mentions,
    None,

    /** 계정·팀 기본 알림 수준을 따른다. */
    Default,
}

/** PUT은 전체 교체라 mutedUntil도 함께 보내야 기존 음소거가 유지된다. */
data class ChannelNotificationSettings(
    val level: NotificationLevel = NotificationLevel.Default,
    val mutedUntil: String? = null,
) {
    val isEnabled: Boolean get() = level != NotificationLevel.None
}
