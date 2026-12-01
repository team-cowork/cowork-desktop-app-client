package com.cowork.desktop.client.data.remote

import com.sun.net.httpserver.HttpServer
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class JvmChatSocketTest {
    private data class Handshake(val path: String, val query: String, val upgrade: String?, val authorization: String?)

    private val handshakes = LinkedBlockingQueue<Handshake>()
    private val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0).apply {
        createContext("/") { exchange ->
            handshakes += Handshake(
                path = exchange.requestURI.path,
                query = exchange.requestURI.rawQuery.orEmpty(),
                upgrade = exchange.requestHeaders.getFirst("Upgrade"),
                authorization = exchange.requestHeaders.getFirst("Authorization"),
            )
            // Gateway가 인증 실패 시 하듯 handshake를 거부한다.
            exchange.sendResponseHeaders(401, -1)
            exchange.close()
        }
        start()
    }
    private val baseUrl = "http://127.0.0.1:${server.address.port}"
    private val socket = JvmChatSocket()

    @AfterTest
    fun tearDown() {
        socket.disconnect()
        server.stop(0)
    }

    private fun nextAuthorization(): String? {
        val handshake = handshakes.poll(10, TimeUnit.SECONDS) ?: error("handshake 요청이 오지 않았습니다")
        assertEquals("/ws/chat/", handshake.path)
        // polling이 아니라 WebSocket Upgrade 요청으로 시작해야 Gateway의 ws:// 라우트를 통과한다.
        assertEquals("websocket", handshake.upgrade?.lowercase())
        assertTrue("transport=websocket" in handshake.query)
        return handshake.authorization
    }

    @Test
    fun handshakeCarriesBearerTokenAndReconnectUsesNewToken() {
        socket.connectWithEvents(baseUrl, "token-1") {}
        assertEquals("Bearer token-1", nextAuthorization())

        socket.connectWithEvents(baseUrl, "token-2") {}
        // 이전 소켓의 재시도 요청이 섞여 있을 수 있으니 새 토큰이 나타날 때까지 본다.
        var authorization: String?
        do authorization = nextAuthorization() while (authorization == "Bearer token-1")
        assertEquals("Bearer token-2", authorization)
    }
}
