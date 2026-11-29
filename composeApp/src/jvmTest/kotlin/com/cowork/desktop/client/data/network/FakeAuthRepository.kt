package com.cowork.desktop.client.data.network

import com.cowork.desktop.client.data.repository.AuthRepository
import com.cowork.desktop.client.domain.model.AuthTokens
import com.cowork.desktop.client.feature.auth.OAuthLauncher

/** 항상 같은 토큰을 돌려주는 테스트용 [AuthRepository]. */
class FakeAuthRepository(private val tokens: AuthTokens = AuthTokens("access", "refresh")) : AuthRepository {
    override suspend fun getStoredTokens() = tokens
    override suspend fun saveTokens(tokens: AuthTokens) = Unit
    override suspend fun signIn(launcher: OAuthLauncher, provider: String) = tokens
    override suspend fun refreshTokens(failedAccessToken: String?) = tokens
    override suspend fun signOut() = Unit
}
