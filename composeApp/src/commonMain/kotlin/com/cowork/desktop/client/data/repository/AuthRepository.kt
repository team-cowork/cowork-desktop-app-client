package com.cowork.desktop.client.data.repository

import com.cowork.desktop.client.domain.model.AuthTokens
import com.cowork.desktop.client.feature.auth.OAuthLauncher
import io.ktor.client.plugins.ClientRequestException
import io.ktor.http.HttpStatusCode

interface AuthRepository {
    suspend fun getStoredTokens(): AuthTokens?
    suspend fun saveTokens(tokens: AuthTokens)

    /** 서버 주도 OAuth 로그인. GitHub 뒤 DataGSM 확인(202)이 이어질 수 있다. */
    suspend fun signIn(launcher: OAuthLauncher, provider: String = OAUTH_PROVIDER_GITHUB): AuthTokens

    /**
     * 실패 시 null 반환. 동시 호출은 내부에서 직렬화된다.
     * [failedAccessToken]이 이미 저장된 토큰과 다르면 다른 코루틴이 갱신한 것이므로 refresh 없이 저장된 토큰을 돌려준다.
     */
    suspend fun refreshTokens(failedAccessToken: String? = null): AuthTokens?
    suspend fun signOut()
}

const val OAUTH_PROVIDER_GITHUB = "GITHUB"

class SessionExpiredException : Exception("세션이 만료되었습니다. 다시 로그인해주세요.")

/**
 * 401 응답 시 토큰을 갱신하고 한 번 재시도한다.
 * refresh 자체가 실패하면 [SessionExpiredException]을 던진다.
 */
suspend fun <T> AuthRepository.authorized(block: suspend (accessToken: String) -> T): T {
    val tokens = getStoredTokens() ?: throw SessionExpiredException()
    return try {
        block(tokens.accessToken)
    } catch (e: ClientRequestException) {
        if (e.response.status != HttpStatusCode.Unauthorized) throw e
        val refreshed = refreshTokens(failedAccessToken = tokens.accessToken) ?: throw SessionExpiredException()
        block(refreshed.accessToken)
    }
}
