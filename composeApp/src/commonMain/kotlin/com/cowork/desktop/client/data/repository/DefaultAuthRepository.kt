package com.cowork.desktop.client.data.repository

import com.cowork.desktop.client.data.local.TokenStorage
import com.cowork.desktop.client.data.remote.AuthApi
import com.cowork.desktop.client.data.remote.OAuthCallbackResult
import com.cowork.desktop.client.domain.model.AuthTokens
import com.cowork.desktop.client.feature.auth.OAuthLaunchException
import com.cowork.desktop.client.feature.auth.OAuthLauncher
import io.ktor.client.plugins.ClientRequestException
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

// GitHub 로그인 → (필요 시) DataGSM 확인. 서버가 그 이상 단계를 요구하면 비정상으로 본다.
private const val MAX_OAUTH_STEPS = 2

class DefaultAuthRepository(
    private val tokenStorage: TokenStorage,
    private val authApi: AuthApi,
) : AuthRepository {

    private val refreshMutex = Mutex()

    override suspend fun getStoredTokens(): AuthTokens? {
        val access = tokenStorage.getAccessToken() ?: return null
        val refresh = tokenStorage.getRefreshToken() ?: return null
        return AuthTokens(access, refresh)
    }

    override suspend fun saveTokens(tokens: AuthTokens) {
        tokenStorage.saveTokens(tokens.accessToken, tokens.refreshToken)
    }

    override suspend fun signIn(launcher: OAuthLauncher, provider: String): AuthTokens {
        val redirectUri = launcher.redirectUri
        var authorizationUrl = authApi.authorize(redirectUri = redirectUri, provider = provider)
        repeat(MAX_OAUTH_STEPS) {
            val callback = launcher.launch(authorizationUrl)
            when (val result = authApi.callback(callback, dataGsmRedirectUri = redirectUri)) {
                is OAuthCallbackResult.Tokens -> return result.tokens
                is OAuthCallbackResult.NextStep -> authorizationUrl = result.authorizationUrl
            }
        }
        throw OAuthLaunchException("로그인 단계가 예상보다 많습니다. 다시 시도해주세요.")
    }

    override suspend fun refreshTokens(failedAccessToken: String?): AuthTokens? = refreshMutex.withLock {
        val stored = getStoredTokens() ?: return@withLock null
        // 병렬 401에서 단일 사용 refresh token을 여러 번 회전시키지 않는다.
        if (failedAccessToken != null && stored.accessToken != failedAccessToken) return@withLock stored
        try {
            val tokens = authApi.refresh(stored.refreshToken)
            tokenStorage.saveTokens(tokens.accessToken, tokens.refreshToken)
            tokens
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (e is ClientRequestException &&
                (e.response.status == HttpStatusCode.Unauthorized ||
                        e.response.status == HttpStatusCode.Forbidden)
            ) {
                tokenStorage.clearTokens()
            }
            null
        }
    }

    override suspend fun signOut() {
        val accessToken = tokenStorage.getAccessToken()
        val refreshToken = tokenStorage.getRefreshToken()
        if (accessToken != null && refreshToken != null) {
            runCatching { authApi.signOut(accessToken, refreshToken) }
        }
        tokenStorage.clearTokens()
    }
}
