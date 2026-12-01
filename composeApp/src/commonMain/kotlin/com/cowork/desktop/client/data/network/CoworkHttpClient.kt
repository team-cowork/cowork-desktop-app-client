package com.cowork.desktop.client.data.network

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.cookies.AcceptAllCookiesStorage
import io.ktor.client.plugins.cookies.HttpCookies
import io.ktor.client.plugins.logging.DEFAULT
import io.ktor.client.plugins.logging.LogLevel
import io.ktor.client.plugins.logging.Logger
import io.ktor.client.plugins.logging.Logging
import io.ktor.http.HttpHeaders
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

fun createHttpClient(engine: HttpClientEngine): HttpClient = HttpClient(engine) {
    expectSuccess = true
    // OAuth authorize→callback 사이의 일회용 __Host- 세션 쿠키 보관용. 메모리에만 두고 앱 종료 시 버린다.
    install(HttpCookies) {
        storage = AcceptAllCookiesStorage()
    }
    install(ContentNegotiation) {
        json(Json {
            ignoreUnknownKeys = true
            isLenient = true
            explicitNulls = false
        })
    }
    if (isHttpLoggingEnabled()) {
        install(Logging) {
            logger = Logger.DEFAULT
            level = LogLevel.HEADERS
            // cowork_ws_token 쿠키에 액세스 토큰이 들어가므로 쿠키 헤더도 가린다.
            sanitizeHeader { header ->
                listOf(HttpHeaders.Authorization, HttpHeaders.Cookie, HttpHeaders.SetCookie)
                    .any { header.equals(it, ignoreCase = true) }
            }
            filter { request -> request.url.parameters["X-Amz-Signature"] == null }
        }
    }
}
