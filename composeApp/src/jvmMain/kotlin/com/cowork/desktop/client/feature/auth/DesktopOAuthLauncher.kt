package com.cowork.desktop.client.feature.auth

import com.cowork.desktop.client.config.AppConfig
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import java.awt.Desktop
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.URI
import java.net.URLDecoder

private const val CALLBACK_PORT = 19420
private const val TIMEOUT_MS = 5L * 60 * 1000
private const val REDIRECT_URI_PROPERTY = "cowork.oauth.redirectUri"
private const val REDIRECT_URI_ENV = "COWORK_OAUTH_REDIRECT_URI"

class DesktopOAuthLauncher(
    private val openBrowser: (String) -> Unit = ::openSystemBrowser,
    override val redirectUri: String = resolveRedirectUri(),
) : OAuthLauncher {

    override suspend fun launch(authorizationUrl: String): OAuthCallback {
        // 서버 쿠키가 state에 묶여 있어 서버도 검증하지만, 다른 로그인 시도의 callback이 섞이지 않게 여기서도 확인한다.
        val expectedState = parseParams(URI(authorizationUrl).rawQuery)["state"]
            ?: throw OAuthLaunchException("authorization URL에 state가 없습니다.")
        val callbackUri = if (redirectUri.startsWith("${AppConfig.DESKTOP_OAUTH_SCHEME}://")) {
            awaitCustomSchemeCallback(authorizationUrl)
        } else {
            awaitLoopbackCallback(authorizationUrl, expectedState)
        }
        return parseCallback(callbackUri.rawQuery, expectedState)
    }

    private suspend fun awaitCustomSchemeCallback(authorizationUrl: String): URI {
        val callback = DesktopOAuthCallbackRegistry.prepareForCallback()
        try {
            openBrowser(authorizationUrl)
            return withTimeoutOrNull(TIMEOUT_MS) { callback.await() } ?: throw timeout()
        } finally {
            DesktopOAuthCallbackRegistry.cancel(callback)
        }
    }

    private suspend fun awaitLoopbackCallback(authorizationUrl: String, expectedState: String): URI {
        val received = CompletableDeferred<URI>()
        val port = URI(redirectUri).port.takeIf { it > 0 } ?: CALLBACK_PORT
        val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), port), 0)
        try {
            server.createContext(AppConfig.DESKTOP_OAUTH_CALLBACK_PATH) { exchange ->
                val params = parseParams(exchange.requestURI.rawQuery)
                // state가 다른 요청(이전 시도, 사전 요청 등)은 응답만 하고 올바른 callback을 계속 기다린다.
                val matched = params["state"] == expectedState
                val html = if (matched && params["code"] != null && params["error"] == null) SUCCESS_HTML else ERROR_HTML
                val bytes = html.toByteArray(Charsets.UTF_8)
                exchange.responseHeaders.add("Content-Type", "text/html; charset=utf-8")
                exchange.sendResponseHeaders(200, bytes.size.toLong())
                exchange.responseBody.use { it.write(bytes) }
                if (matched) received.complete(exchange.requestURI)
            }
            server.executor = null
            server.start()
            openBrowser(authorizationUrl)
            return withTimeoutOrNull(TIMEOUT_MS) { received.await() } ?: throw timeout()
        } finally {
            server.stop(0)
        }
    }

    private fun timeout() = OAuthLaunchException("OAuth callback 대기 시간이 초과되었습니다.")

    private companion object {
        const val SUCCESS_HTML = """<!DOCTYPE html><html><body style="font-family:sans-serif;text-align:center;padding:40px">
<h2>인증 완료</h2><p>cowork 앱으로 돌아가세요. 이 탭을 닫아도 됩니다.</p>
</body></html>"""
        const val ERROR_HTML = """<!DOCTYPE html><html><body style="font-family:sans-serif;text-align:center;padding:40px">
<h2>로그인 실패</h2><p>다시 시도해주세요.</p>
</body></html>"""
    }
}

internal fun parseCallback(rawQuery: String?, expectedState: String): OAuthCallback {
    val params = parseParams(rawQuery)
    val state = params["state"]
    val code = params["code"]
    val error = params["error"]
    return when {
        state != expectedState -> throw OAuthLaunchException("OAuth state 검증 실패")
        code == null && error == null -> throw OAuthLaunchException(
            "OAuth callback에 authorization code가 없습니다. params=${params.keys}"
        )
        // error도 서버에 넘겨 일회용 로그인 시도를 정리하게 한다.
        else -> OAuthCallback(state = state, code = code, error = error)
    }
}

internal fun openSystemBrowser(url: String) {
    val opened = runCatching {
        if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
            Desktop.getDesktop().browse(URI(url))
            true
        } else {
            false
        }
    }.getOrDefault(false)
    if (!opened) throw OAuthLaunchException("시스템 브라우저를 열 수 없습니다.")
}

private fun resolveRedirectUri(): String =
    System.getProperty(REDIRECT_URI_PROPERTY)
        ?: System.getenv(REDIRECT_URI_ENV)
        ?: defaultRedirectUri()

private fun defaultRedirectUri(): String {
    val customSchemeUri =
        "${AppConfig.DESKTOP_OAUTH_SCHEME}://${AppConfig.DESKTOP_OAUTH_CALLBACK_HOST}${AppConfig.DESKTOP_OAUTH_CALLBACK_PATH}"
    // 서버 DATAGSM_REDIRECT_URIS에 등록된 값과 정확히 같아야 한다.
    val localCallbackUri = "http://localhost:$CALLBACK_PORT${AppConfig.DESKTOP_OAUTH_CALLBACK_PATH}"
    return if (isPackagedMacApplication()) customSchemeUri else localCallbackUri
}

private fun isPackagedMacApplication(): Boolean {
    val osName = System.getProperty("os.name").lowercase()
    if (!osName.contains("mac")) return false
    val javaHome = System.getProperty("java.home") ?: return false
    return "runtime/Contents/Home" in javaHome
}

private fun parseParams(rawQuery: String?): Map<String, String> {
    if (rawQuery.isNullOrBlank()) return emptyMap()
    return rawQuery
        .split("&")
        .filter { it.isNotBlank() && "=" in it }
        .associate {
            val parts = it.split("=", limit = 2)
            URLDecoder.decode(parts[0], "UTF-8") to URLDecoder.decode(parts[1], "UTF-8")
        }
}
