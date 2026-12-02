package com.cowork.desktop.client.data.remote

import com.cowork.desktop.client.config.GatewayService
import io.ktor.client.HttpClient
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.request
import io.ktor.client.request.url
import io.ktor.client.statement.HttpResponse
import io.ktor.http.HttpMethod
import io.ktor.http.appendPathSegments
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

internal class OAuthConsentApi(
    client: HttpClient,
    private val baseUrl: String = GatewayService.Authorization.baseUrl(),
) : AutoCloseable {
    // 동의 결과는 JSON으로만 받는다. HTTP 리다이렉트는 클라이언트가 따라가지 않는다.
    private val client = client.config { followRedirects = false }

    suspend fun get(accessToken: String, requestId: String): OAuthConsentDetails =
        request(accessToken, requestId).bodyPayload()

    suspend fun decide(accessToken: String, requestId: String, decision: OAuthConsentDecision): String =
        request(accessToken, requestId, decision).bodyPayload<DecisionResponse>().redirectUrl

    private suspend fun request(
        accessToken: String,
        requestId: String,
        decision: OAuthConsentDecision? = null,
    ): HttpResponse = client.request {
        method = if (decision == null) HttpMethod.Get else HttpMethod.Post
        url("$baseUrl/oauth/consent-requests")
        url {
            appendPathSegments(requestId, encodeSlash = true)
            decision?.let { appendPathSegments(it.endpoint) }
        }
        bearerAuth(accessToken)
    }

    override fun close() = client.close()

    @Serializable
    private data class DecisionResponse(@SerialName("redirect_url") val redirectUrl: String)
}

@Serializable
internal data class OAuthConsentDetails(
    @SerialName("request_id") val requestId: String,
    @SerialName("client_name") val clientName: String,
    val scopes: List<String>,
    @SerialName("redirect_uri_host") val redirectUriHost: String,
)

internal enum class OAuthConsentDecision(val endpoint: String) {
    Approve("approve"),
    Deny("deny"),
}
