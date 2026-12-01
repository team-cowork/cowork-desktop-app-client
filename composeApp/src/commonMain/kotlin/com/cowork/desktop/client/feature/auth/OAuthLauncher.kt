package com.cowork.desktop.client.feature.auth

interface OAuthLauncher {
    /** 서버 `/auth/authorize`에 넘길 이 앱의 callback URI. */
    val redirectUri: String

    /** 서버가 준 authorization URL을 브라우저로 열고 callback을 기다린다. */
    suspend fun launch(authorizationUrl: String): OAuthCallback
}

data class OAuthCallback(
    val state: String,
    val code: String?,
    val error: String?,
)

class OAuthLaunchException(message: String) : RuntimeException(message)
