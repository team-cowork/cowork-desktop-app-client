package com.cowork.desktop.client.feature.main.ui

import com.cowork.desktop.client.data.network.FakeHttpEngine
import com.cowork.desktop.client.data.network.FakeResponse
import com.cowork.desktop.client.data.network.createHttpClient
import com.cowork.desktop.client.data.remote.ChatApi
import io.ktor.client.plugins.ClientRequestException
import io.ktor.http.HttpStatusCode
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class DirectMessageFirstPageTest {
    private val forbidden = FakeResponse(HttpStatusCode.Forbidden, """{"code":403,"message":"채널 메시지 읽기 권한이 없습니다"}""")

    @Test
    fun opensAnEmptyConversationAfterMembershipReachesChat() = runBlocking {
        var requests = 0
        val engine = FakeHttpEngine {
            if (++requests == 1) forbidden else FakeResponse(HttpStatusCode.OK, """{"data":[]}""")
        }
        createHttpClient(engine).use { client ->
            val api = ChatApi(client, "https://gw.test/api/chat/chat")
            assertTrue(fetchFirstDmPage { api.getMessages("token", 10) }.isEmpty())
            assertEquals(2, requests)
        }
    }

    @Test
    fun stopsAfterThreeRetriesIfMembershipStaysForbidden() = runBlocking {
        val engine = FakeHttpEngine { forbidden }
        createHttpClient(engine).use { client ->
            val api = ChatApi(client, "https://gw.test/api/chat/chat")
            val denied = assertFailsWith<ClientRequestException> {
                fetchFirstDmPage { api.getMessages("token", 10) }
            }
            assertEquals(HttpStatusCode.Forbidden, denied.response.status)
            assertEquals(4, engine.requests.size)
        }
    }

    @Test
    fun propagatesOtherClientErrorsOnTheFirstAttempt() = runBlocking {
        val engine = FakeHttpEngine { FakeResponse(HttpStatusCode.NotFound, "") }
        createHttpClient(engine).use { client ->
            val api = ChatApi(client, "https://gw.test/api/chat/chat")
            val missing = assertFailsWith<ClientRequestException> {
                fetchFirstDmPage { api.getMessages("token", 10) }
            }
            assertEquals(HttpStatusCode.NotFound, missing.response.status)
            assertEquals(1, engine.requests.size)
        }
    }

    @Test
    fun opensAfterATemporaryServerFailure() = runBlocking {
        var requests = 0
        val engine = FakeHttpEngine {
            if (++requests == 1) FakeResponse(HttpStatusCode.ServiceUnavailable, "")
            else FakeResponse(HttpStatusCode.OK, """{"data":[]}""")
        }
        createHttpClient(engine).use { client ->
            val api = ChatApi(client, "https://gw.test/api/chat/chat")
            assertTrue(fetchFirstDmPage { api.getMessages("token", 10) }.isEmpty())
            assertEquals(2, requests)
        }
    }

    @Test
    fun stopsRetryingAPersistentNetworkError() = runBlocking {
        var requests = 0
        assertFailsWith<IOException> {
            fetchFirstDmPage {
                requests++
                throw IOException("offline")
            }
        }
        assertEquals(4, requests)
    }

    @Test
    fun cancellationStopsTheFirstReadImmediately() = runBlocking {
        var requests = 0
        assertFailsWith<CancellationException> {
            fetchFirstDmPage {
                requests++
                throw CancellationException()
            }
        }
        assertEquals(1, requests)
    }
}
