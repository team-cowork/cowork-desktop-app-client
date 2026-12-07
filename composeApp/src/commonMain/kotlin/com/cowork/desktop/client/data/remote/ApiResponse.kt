package com.cowork.desktop.client.data.remote

import io.ktor.client.call.body
import io.ktor.client.statement.HttpResponse
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

@Serializable
data class ApiResponse<T>(
    val status: String,
    val code: Int,
    val message: String,
    val data: T? = null,
)

/**
 * Decodes gateway responses wrapped in `{ code, message, data }`
 * and raw service responses. Some environments bypass the gateway response
 * advice for larger project/channel payloads.
 */
internal suspend inline fun <reified T> HttpResponse.bodyPayload(): T {
    val response = body<JsonElement>()
    val wrapper = (response as? JsonObject)?.takeIf {
        it.containsKey("code") &&
            it.containsKey("message") &&
            it.containsKey("data")
    }
    val payload = wrapper?.get("data") ?: response
    return responsePayloadJson.decodeFromJsonElement(payload)
}

/** Chat and user services can wrap a payload in a single data field. */
internal suspend inline fun <reified T> HttpResponse.bodyDataOrSelf(): T {
    val response = body<JsonElement>()
    val payload = (response as? JsonObject)?.get("data")?.takeUnless { it is JsonNull } ?: response
    return responsePayloadJson.decodeFromJsonElement(payload)
}

@PublishedApi
internal val responsePayloadJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
}

internal const val IDEMPOTENCY_KEY_HEADER = "Idempotency-Key"

/** 서버가 필수로 요구하는 Idempotency-Key. 사용자 동작 한 번마다 새 UUID를 만든다. */
@OptIn(ExperimentalUuidApi::class)
internal fun newIdempotencyKey(): String = Uuid.random().toString()
