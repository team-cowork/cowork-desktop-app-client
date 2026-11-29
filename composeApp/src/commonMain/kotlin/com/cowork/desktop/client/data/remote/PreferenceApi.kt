package com.cowork.desktop.client.data.remote

import com.cowork.desktop.client.domain.model.ChannelNotificationSettings
import com.cowork.desktop.client.domain.model.NotificationLevel
import com.cowork.desktop.client.domain.model.ProjectSettings
import com.cowork.desktop.client.domain.model.TeamSettings
import com.cowork.desktop.client.domain.model.TextChannelSettings
import com.cowork.desktop.client.domain.model.TextChannelSettingsUpdate
import com.cowork.desktop.client.domain.model.VoiceChannelSettings
import io.ktor.client.HttpClient
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

class PreferenceApi(
    private val client: HttpClient,
    private val baseUrl: String,
) {
    suspend fun getAccountSettings(accessToken: String, accountId: Long): AccountSettings =
        client.get("$baseUrl/preferences/account/$accountId") {
            bearerAuth(accessToken)
        }.bodyPayload<AccountSettings?>() ?: AccountSettings()

    suspend fun getTeamSettings(accessToken: String, teamId: Long): TeamSettings =
        client.get("$baseUrl/preferences/team/$teamId") {
            bearerAuth(accessToken)
        }.bodyPayload<TeamSettingsPayload?>()?.toDomain() ?: TeamSettings()

    suspend fun updateTeamSettings(
        accessToken: String,
        teamId: Long,
        settings: TeamSettings,
    ): TeamSettings =
        client.put("$baseUrl/preferences/team/$teamId") {
            bearerAuth(accessToken)
            contentType(ContentType.Application.Json)
            setBody(settings.toPayload())
        }.bodyPayload<TeamSettingsPayload?>()?.toDomain() ?: TeamSettings()

    suspend fun getProjectSettings(accessToken: String, projectId: Long): ProjectSettings {
        client.get("$baseUrl/preferences/project/$projectId") {
            bearerAuth(accessToken)
        }.bodyPayload<ProjectSettingsPayload?>()
        return ProjectSettings
    }

    suspend fun updateProjectSettings(
        accessToken: String,
        projectId: Long,
        settings: ProjectSettings,
    ): ProjectSettings {
        client.put("$baseUrl/preferences/project/$projectId") {
            bearerAuth(accessToken)
            contentType(ContentType.Application.Json)
            setBody(settings.toPayload())
        }.bodyPayload<ProjectSettingsPayload?>()
        return ProjectSettings
    }

    suspend fun getVoiceChannelSettings(accessToken: String, channelId: Long): VoiceChannelSettings =
        client.get("$baseUrl/preferences/voice-channel/$channelId") {
            bearerAuth(accessToken)
        }.bodyPayload<VoiceChannelSettingsPayload?>()?.toDomain() ?: VoiceChannelSettings()

    suspend fun updateVoiceChannelSettings(
        accessToken: String,
        channelId: Long,
        settings: VoiceChannelSettings,
    ): VoiceChannelSettings =
        client.put("$baseUrl/preferences/voice-channel/$channelId") {
            bearerAuth(accessToken)
            contentType(ContentType.Application.Json)
            setBody(settings.toPayload())
        }.bodyPayload<VoiceChannelSettingsPayload?>()?.toDomain() ?: VoiceChannelSettings()

    suspend fun getTextChannelSettings(accessToken: String, channelId: Long): TextChannelSettings =
        client.get("$baseUrl/preferences/text-channel/$channelId") {
            bearerAuth(accessToken)
        }.bodyPayload<TextChannelSettingsPayload?>()?.toDomain() ?: TextChannelSettings()

    suspend fun updateTextChannelSettings(
        accessToken: String,
        channelId: Long,
        settings: TextChannelSettingsUpdate,
    ): TextChannelSettings =
        client.put("$baseUrl/preferences/text-channel/$channelId") {
            bearerAuth(accessToken)
            contentType(ContentType.Application.Json)
            setBody(settings.toPayload())
        }.bodyPayload<TextChannelSettingsPayload?>()?.toDomain() ?: TextChannelSettings()

    suspend fun getChannelNotificationSettings(
        accessToken: String,
        accountId: Long,
        channelId: Long,
    ): ChannelNotificationSettings =
        client.get("$baseUrl/preferences/account/$accountId/channels/$channelId/notification") {
            bearerAuth(accessToken)
        }.bodyPayload<NotificationSettingsResponse?>()?.toDomain()
            ?: ChannelNotificationSettings()

    suspend fun updateChannelNotificationSettings(
        accessToken: String,
        accountId: Long,
        channelId: Long,
        settings: ChannelNotificationSettings,
    ): ChannelNotificationSettings =
        client.put("$baseUrl/preferences/account/$accountId/channels/$channelId/notification") {
            bearerAuth(accessToken)
            contentType(ContentType.Application.Json)
            setBody(NotificationSettingsRequest(settings.level.name.uppercase(), settings.mutedUntil))
        }.bodyPayload<NotificationSettingsResponse?>()?.toDomain()
            ?: settings

    suspend fun updateAccountSettings(
        accessToken: String,
        accountId: Long,
        request: UpdateAccountSettingsRequest,
    ): AccountSettings =
        client.put("$baseUrl/preferences/account/$accountId") {
            bearerAuth(accessToken)
            contentType(ContentType.Application.Json)
            setBody(request)
        }.bodyPayload<AccountSettings?>() ?: AccountSettings()

    /** 전역 Json은 null을 생략하므로, 만료 시각을 지우려면 status_expires_at: null을 직접 넣는다. */
    suspend fun updateAccountStatus(
        accessToken: String,
        accountId: Long,
        status: String,
        statusExpiresAt: String?,
    ): AccountSettings =
        client.put("$baseUrl/preferences/account/$accountId") {
            bearerAuth(accessToken)
            contentType(ContentType.Application.Json)
            setBody(buildJsonObject {
                put("status", JsonPrimitive(status))
                put("status_expires_at", statusExpiresAt?.let(::JsonPrimitive) ?: JsonNull)
            })
        }.bodyPayload<AccountSettings?>() ?: AccountSettings()

    @Serializable
    data class AccountSettings(
        val status: String? = null,
        @SerialName("status_expires_at") val statusExpiresAt: String? = null,
        @SerialName("marketing_email") val marketingEmail: Boolean? = null,
        val theme: String? = null,
        val language: String? = null,
        @SerialName("time_format") val timeFormat: String? = null,
        @SerialName("date_format") val dateFormat: String? = null,
    )

    @Serializable
    data class UpdateAccountSettingsRequest(
        @SerialName("marketing_email") val marketingEmail: Boolean? = null,
        val theme: String? = null,
        val language: String? = null,
        @SerialName("time_format") val timeFormat: String? = null,
        @SerialName("date_format") val dateFormat: String? = null,
    )

    @Serializable
    private data class TeamSettingsPayload(
        @SerialName("tag_spam_block") val tagSpamBlock: Boolean? = null,
        @SerialName("nickname_format_enforced") val nicknameFormatEnforced: Boolean? = null,
        @SerialName("nickname_format_example") val nicknameFormatExample: String? = null,
    ) {
        fun toDomain(): TeamSettings = TeamSettings(
            tagSpamBlock = tagSpamBlock,
            nicknameFormatEnforced = nicknameFormatEnforced,
            nicknameFormatExample = nicknameFormatExample,
        )
    }

    @Serializable
    private class ProjectSettingsPayload

    @Serializable
    private data class VoiceChannelSettingsPayload(
        val bitrate: Int? = null,
        @SerialName("max_participants") val maxParticipants: Int? = null,
    ) {
        fun toDomain(): VoiceChannelSettings = VoiceChannelSettings(
            bitrate = bitrate,
            maxParticipants = maxParticipants,
        )
    }

    @Serializable
    private data class TextChannelSettingsPayload(
        @SerialName("slowmode_seconds") val slowmodeSeconds: Int? = null,
    ) {
        fun toDomain(): TextChannelSettings = TextChannelSettings(slowmodeSeconds = slowmodeSeconds)
    }

    /** `notification`은 서버가 `notification_level`에서 파생한 하위 호환 값이라 level이 없을 때만 쓴다. */
    @Serializable
    private data class NotificationSettingsResponse(
        val notification: Boolean = true,
        @SerialName("notification_level") val notificationLevel: String? = null,
        @SerialName("muted_until") val mutedUntil: String? = null,
    ) {
        fun toDomain(): ChannelNotificationSettings = ChannelNotificationSettings(
            level = NotificationLevel.entries.firstOrNull { it.name.equals(notificationLevel, ignoreCase = true) }
                ?: if (notification) NotificationLevel.All else NotificationLevel.None,
            mutedUntil = mutedUntil,
        )
    }

    @Serializable
    private data class NotificationSettingsRequest(
        @SerialName("notification_level") val notificationLevel: String,
        @SerialName("muted_until") val mutedUntil: String?,
    )

    private fun TeamSettings.toPayload(): TeamSettingsPayload = TeamSettingsPayload(
        tagSpamBlock = tagSpamBlock,
        nicknameFormatEnforced = nicknameFormatEnforced,
        nicknameFormatExample = nicknameFormatExample,
    )

    private fun ProjectSettings.toPayload(): ProjectSettingsPayload = ProjectSettingsPayload()

    private fun VoiceChannelSettings.toPayload(): VoiceChannelSettingsPayload = VoiceChannelSettingsPayload(
        bitrate = bitrate,
        maxParticipants = maxParticipants,
    )

    private fun TextChannelSettingsUpdate.toPayload(): TextChannelSettingsPayload =
        TextChannelSettingsPayload(slowmodeSeconds = slowmodeSeconds)
}
