package com.cowork.desktop.client.config

private val gatewayOrigin = System.getProperty("cowork.gateway.origin", "https://cowork.https.gsmsv.site")

internal actual fun resolveCoworkApiBaseUrl(): String =
    System.getenv("COWORK_API_BASE_URL") ?: "$gatewayOrigin/api"

internal actual fun resolveCoworkChatWsBaseUrl(): String =
    System.getenv("COWORK_CHAT_WS_BASE_URL") ?: gatewayOrigin
