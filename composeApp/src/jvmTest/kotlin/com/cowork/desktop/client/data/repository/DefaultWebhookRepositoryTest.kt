package com.cowork.desktop.client.data.repository

import com.cowork.desktop.client.data.network.FakeAuthRepository
import com.cowork.desktop.client.data.network.FakeHttpEngine
import com.cowork.desktop.client.data.network.FakeResponse
import com.cowork.desktop.client.data.network.createHttpClient
import com.cowork.desktop.client.data.remote.WebhookApi
import com.cowork.desktop.client.data.remote.WebhookCooldownException
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull

private const val BASE = "https://gw.test/api/channel"

// cowork-preference Webhook.response() + executionPath
private const val WEBHOOK_JSON = """{"id":5,"executionId":"0b6f2c1e-1c1a-4a8e-9d55-2a1f0c3b9e11","channelId":9,"name":"CI",
"avatarUrl":null,"isSecure":true,"token":"tok","isActive":true,"createdBy":1,"createdAt":"2026-11-29T10:00:00Z",
"updatedAt":"2026-11-29T10:00:00Z","executionPath":"/chat/webhooks/0b6f/sig/messages"}"""

class DefaultWebhookRepositoryTest {

    private fun repository(engine: FakeHttpEngine) =
        DefaultWebhookRepository(FakeAuthRepository(), WebhookApi(createHttpClient(engine), BASE))

    @Test
    fun createSendsIdempotencyKeyAndParsesNewFields() = runBlocking<Unit> {
        val engine = FakeHttpEngine { FakeResponse(HttpStatusCode.Created, WEBHOOK_JSON) }

        val webhook = repository(engine).createWebhook(9, "CI", null, isSecure = true)

        assertNotNull(engine.requests.single().headers["Idempotency-Key"])
        assertEquals("0b6f2c1e-1c1a-4a8e-9d55-2a1f0c3b9e11", webhook.executionId)
        assertEquals("/chat/webhooks/0b6f/sig/messages", webhook.executionPath)
        assertEquals("2026-11-29T10:00:00Z", webhook.updatedAt)
    }

    @Test
    fun patchNeverSendsIsSecure() = runBlocking<Unit> {
        val engine = FakeHttpEngine { FakeResponse(HttpStatusCode.OK, WEBHOOK_JSON) }

        repository(engine).updateWebhook(9, 5, name = "CI", avatarUrl = null)

        assertEquals("""{"name":"CI"}""", engine.requests.single().body)
    }

    @Test
    fun securityModeUsesDedicatedEndpointWithIdempotencyKey() = runBlocking<Unit> {
        val engine = FakeHttpEngine { FakeResponse(HttpStatusCode.OK, WEBHOOK_JSON) }

        assertEquals("tok", repository(engine).changeSecurityMode(9, 5, isSecure = true).token)

        val request = engine.requests.single()
        assertEquals("$BASE/channels/9/webhooks/5/security-mode", request.url)
        assertEquals("""{"isSecure":true}""", request.body)
        assertNotNull(request.headers["Idempotency-Key"])
    }

    @Test
    fun securityModeCooldownBecomesReadableError() = runBlocking<Unit> {
        val engine = FakeHttpEngine {
            FakeResponse(
                HttpStatusCode.TooManyRequests,
                """{"code":429,"status":"429 TOO_MANY_REQUESTS","message":"웹훅 보안 모드는 변경 후 30초가 지나야 다시 변경할 수 있습니다.",
                "data":{"reason":"MODE_CHANGE_COOLDOWN","retryAfterSeconds":12,"nextAllowedAt":"2026-11-29T10:00:30Z"}}""",
            )
        }

        val error = assertFailsWith<WebhookCooldownException> { repository(engine).changeSecurityMode(9, 5, isSecure = false) }
        assertEquals(12L, error.retryAfterSeconds)
        assertEquals("웹훅 보안 모드는 변경 후 30초가 지나야 다시 변경할 수 있습니다.", error.message)
    }
}
