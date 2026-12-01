package com.cowork.desktop.client.config

/**
 * cowork-gateway 라우트 프리픽스. Gateway가 StripPrefix=2로 `/api/<service>`를 떼고 넘기므로
 * 각 Api는 서비스 내부 경로만 이어 붙인다.
 */
enum class GatewayService(private val prefix: String) {
    Authorization("authorization"),
    User("user"),
    Team("team"),
    Project("project"),
    // Gateway가 /api/channel/channels/*/webhooks/** 는 cowork-preference로 보낸다.
    Channel("channel"),
    Preference("preference"),
    // cowork-chat은 setGlobalPrefix('chat')이라 StripPrefix 뒤에도 /chat이 남아야 한다.
    Chat("chat/chat"),
    Voice("voice"),
    ;

    fun baseUrl(apiBaseUrl: String = AppConfig.COWORK_API_BASE_URL): String =
        "${apiBaseUrl.trimEnd('/')}/$prefix"
}
