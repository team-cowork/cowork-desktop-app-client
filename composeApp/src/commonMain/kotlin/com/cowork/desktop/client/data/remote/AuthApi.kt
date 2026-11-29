package com.cowork.desktop.client.data.remote

import com.cowork.desktop.client.domain.model.AuthTokens
import com.cowork.desktop.client.feature.auth.OAuthCallback
import io.ktor.client.HttpClient
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

class AuthApi(
    private val client: HttpClient,
    private val baseUrl: String,
) {
    /** 로그인 시작. 서버가 일회용 `__Host-cowork_oauth_*` 쿠키를 내려주며 HttpCookies가 callback까지 보관한다. */
    suspend fun authorize(redirectUri: String, provider: String): String =
        client.post("$baseUrl/auth/authorize") {
            contentType(ContentType.Application.Json)
            setBody(AuthorizeRequest(redirectUri = redirectUri, provider = provider))
        }.bodyPayload<AuthorizationUrlResponse?>()?.authorizationUrl
            ?: error("로그인 시작 응답에 authorization_url이 없습니다")

    /** 200이면 토큰, 202면 다음 단계(@gsm.hs.kr DataGSM 확인) authorization_url을 돌려준다. */
    suspend fun callback(callback: OAuthCallback, dataGsmRedirectUri: String): OAuthCallbackResult {
        val response = client.post("$baseUrl/auth/callback") {
            contentType(ContentType.Application.Json)
            setBody(
                CallbackRequest(
                    state = callback.state,
                    code = callback.code,
                    error = callback.error,
                    dataGsmRedirectUri = dataGsmRedirectUri,
                )
            )
        }
        if (response.status == HttpStatusCode.Accepted) {
            val next = response.bodyPayload<AuthorizationUrlResponse?>()?.authorizationUrl
                ?: error("로그인 다음 단계 응답에 authorization_url이 없습니다")
            return OAuthCallbackResult.NextStep(next)
        }
        val body = response.bodyPayload<TokenResponse?>() ?: error("로그인 응답에 토큰이 없습니다")
        return OAuthCallbackResult.Tokens(AuthTokens(body.accessToken, body.refreshToken))
    }

    suspend fun refresh(refreshToken: String): AuthTokens {
        val body = client.post("$baseUrl/auth/refresh") {
            contentType(ContentType.Application.Json)
            setBody(RefreshRequest(refreshToken))
        }.bodyPayload<TokenResponse?>() ?: error("토큰 갱신 응답에 data가 없습니다")
        return AuthTokens(body.accessToken, body.refreshToken)
    }

    suspend fun signOut(accessToken: String, refreshToken: String) {
        client.post("$baseUrl/auth/signout") {
            bearerAuth(accessToken)
            contentType(ContentType.Application.Json)
            setBody(RefreshRequest(refreshToken))
        }
    }

    @Serializable
    private data class AuthorizeRequest(
        @SerialName("redirect_uri")
        val redirectUri: String,
        val provider: String,
    )

    @Serializable
    private data class CallbackRequest(
        val state: String,
        val code: String?,
        val error: String?,
        @SerialName("datagsm_redirect_uri")
        val dataGsmRedirectUri: String,
    )

    @Serializable
    private data class AuthorizationUrlResponse(
        @SerialName("authorization_url")
        val authorizationUrl: String,
    )

    @Serializable
    private data class RefreshRequest(
        @SerialName("refresh_token")
        val refreshToken: String,
    )

    @Serializable
    data class TokenResponse(
        @SerialName("access_token")
        val accessToken: String,
        @SerialName("refresh_token")
        val refreshToken: String,
        @SerialName("token_type")
        val tokenType: String? = null,
        @SerialName("expires_in")
        val expiresIn: Int? = null,
    )
}

sealed interface OAuthCallbackResult {
    data class Tokens(val tokens: AuthTokens) : OAuthCallbackResult
    data class NextStep(val authorizationUrl: String) : OAuthCallbackResult
}
