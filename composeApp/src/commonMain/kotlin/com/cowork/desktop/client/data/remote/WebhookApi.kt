package com.cowork.desktop.client.data.remote

import com.cowork.desktop.client.domain.model.Webhook
import io.ktor.client.HttpClient
import io.ktor.client.plugins.ClientRequestException
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString

class WebhookApi(
    private val client: HttpClient,
    private val baseUrl: String,
) {
    suspend fun getWebhooks(accessToken: String, channelId: Long): List<Webhook> =
        client.get("$baseUrl/channels/$channelId/webhooks") {
            bearerAuth(accessToken)
        }.bodyPayload<List<WebhookResponse>?>().orEmpty().map(WebhookResponse::toDomain)

    suspend fun createWebhook(
        accessToken: String,
        channelId: Long,
        name: String,
        avatarUrl: String? = null,
        isSecure: Boolean = false,
    ): Webhook =
        client.post("$baseUrl/channels/$channelId/webhooks") {
            bearerAuth(accessToken)
            header(IDEMPOTENCY_KEY_HEADER, newIdempotencyKey())
            contentType(ContentType.Application.Json)
            setBody(CreateWebhookRequest(name = name, avatarUrl = avatarUrl, isSecure = isSecure))
        }.bodyPayload<WebhookResponse?>()?.toDomain()
            ?: error("웹훅 생성 응답에 data가 없습니다")

    suspend fun updateWebhook(
        accessToken: String,
        channelId: Long,
        webhookId: Long,
        name: String? = null,
        avatarUrl: String? = null,
        isActive: Boolean? = null,
    ): Webhook =
        client.patch("$baseUrl/channels/$channelId/webhooks/$webhookId") {
            bearerAuth(accessToken)
            contentType(ContentType.Application.Json)
            setBody(UpdateWebhookRequest(name = name, avatarUrl = avatarUrl, isActive = isActive))
        }.bodyPayload<WebhookResponse?>()?.toDomain()
            ?: error("웹훅 수정 응답에 data가 없습니다")

    /** 보안 모드 전환. 켜면 새 token이 응답에 한 번만 담긴다. 30초 쿨다운 중이면 [WebhookCooldownException]. */
    suspend fun changeSecurityMode(
        accessToken: String,
        channelId: Long,
        webhookId: Long,
        isSecure: Boolean,
    ): Webhook = try {
        client.put("$baseUrl/channels/$channelId/webhooks/$webhookId/security-mode") {
            bearerAuth(accessToken)
            header(IDEMPOTENCY_KEY_HEADER, newIdempotencyKey())
            contentType(ContentType.Application.Json)
            setBody(SecurityModeRequest(isSecure))
        }.bodyPayload<WebhookResponse?>()?.toDomain()
            ?: error("웹훅 보안 모드 변경 응답에 data가 없습니다")
    } catch (e: ClientRequestException) {
        if (e.response.status != HttpStatusCode.TooManyRequests) throw e
        val body = runCatching { responsePayloadJson.decodeFromString<CooldownErrorResponse>(e.response.bodyAsText()) }.getOrNull()
        throw WebhookCooldownException(body?.data?.retryAfterSeconds, body?.message)
    }

    suspend fun deleteWebhook(accessToken: String, channelId: Long, webhookId: Long) {
        client.delete("$baseUrl/channels/$channelId/webhooks/$webhookId") {
            bearerAuth(accessToken)
        }
    }

    @Serializable
    private data class CreateWebhookRequest(
        val name: String,
        @SerialName("avatarUrl") val avatarUrl: String?,
        val isSecure: Boolean,
    )

    @Serializable
    private data class UpdateWebhookRequest(
        val name: String?,
        @SerialName("avatarUrl") val avatarUrl: String?,
        val isActive: Boolean?,
    )

    @Serializable
    private data class SecurityModeRequest(val isSecure: Boolean)

    @Serializable
    private data class CooldownErrorResponse(val message: String? = null, val data: CooldownData? = null)

    @Serializable
    private data class CooldownData(val retryAfterSeconds: Long? = null)

    @Serializable
    internal data class WebhookResponse(
        val id: Long,
        val channelId: Long,
        val name: String,
        val isSecure: Boolean,
        val token: String? = null,
        val avatarUrl: String? = null,
        val createdBy: Long,
        val executionId: String? = null,
        val executionPath: String? = null,
        val isActive: Boolean = true,
        val createdAt: String? = null,
        val updatedAt: String? = null,
    ) {
        fun toDomain(): Webhook = Webhook(
            id = id,
            channelId = channelId,
            name = name,
            isSecure = isSecure,
            token = token,
            avatarUrl = avatarUrl,
            createdBy = createdBy,
            executionId = executionId,
            executionPath = executionPath,
            isActive = isActive,
            createdAt = createdAt,
            updatedAt = updatedAt,
        )
    }
}

/** 서버 안내문은 고정 규칙(30초)이라 남은 초가 있으면 그 값을 우선 안내한다. */
class WebhookCooldownException(val retryAfterSeconds: Long?, serverMessage: String?) : Exception(
    retryAfterSeconds?.let { "웹훅 보안 모드는 ${it}초 뒤에 다시 바꿀 수 있습니다." }
        ?: serverMessage
        ?: "웹훅 보안 모드는 잠시 뒤에 다시 바꿀 수 있습니다.",
)
