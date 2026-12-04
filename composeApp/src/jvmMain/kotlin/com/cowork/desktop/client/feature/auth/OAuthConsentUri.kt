package com.cowork.desktop.client.feature.auth

import com.cowork.desktop.client.config.AppConfig
import java.net.URI

// 인가 서버가 동의 요청 ID를 32바이트의 소문자 16진수로 발급한다.
internal val consentRequestIdPattern = Regex("[a-f0-9]{64}")

internal fun parseConsentRequestId(uri: URI): String? {
    if (uri.scheme != AppConfig.DESKTOP_OAUTH_SCHEME ||
        uri.rawAuthority != "oauth" ||
        uri.rawPath != "/consent" ||
        uri.rawFragment != null
    ) return null

    val query = uri.rawQuery ?: return null
    if (!query.startsWith("request=")) return null
    return query.removePrefix("request=").takeIf(consentRequestIdPattern::matches)
}

internal fun consentBrowserRedirect(raw: String): URI? {
    val uri = runCatching { URI(raw) }.getOrNull() ?: return null
    val host = uri.host?.lowercase() ?: return null
    if (uri.rawUserInfo != null || uri.rawFragment != null ||
        uri.rawAuthority.endsWith(":") || (uri.port != -1 && uri.port !in 1..65535)
    ) return null

    return when (uri.scheme?.lowercase()) {
        "https" -> uri
        "http" -> uri.takeIf { host == "127.0.0.1" || host == "localhost" || host == "[::1]" }
        else -> null
    }
}
