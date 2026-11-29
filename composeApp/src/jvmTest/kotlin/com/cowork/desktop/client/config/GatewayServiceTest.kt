package com.cowork.desktop.client.config

import kotlin.test.Test
import kotlin.test.assertEquals

class GatewayServiceTest {
    @Test
    fun eachServiceResolvesToItsGatewayRoute() {
        val expected = mapOf(
            GatewayService.Authorization to "https://gw.test/api/authorization",
            GatewayService.User to "https://gw.test/api/user",
            GatewayService.Team to "https://gw.test/api/team",
            GatewayService.Project to "https://gw.test/api/project",
            GatewayService.Channel to "https://gw.test/api/channel",
            GatewayService.Preference to "https://gw.test/api/preference",
            GatewayService.Chat to "https://gw.test/api/chat/chat",
            GatewayService.Voice to "https://gw.test/api/voice",
        )
        assertEquals(GatewayService.entries.toSet(), expected.keys)
        // 끝의 슬래시가 있어도 이중 슬래시가 생기지 않아야 한다.
        expected.forEach { (service, url) -> assertEquals(url, service.baseUrl("https://gw.test/api/")) }
    }
}
