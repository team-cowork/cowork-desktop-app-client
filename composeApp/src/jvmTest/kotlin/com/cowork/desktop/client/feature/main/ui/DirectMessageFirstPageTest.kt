package com.cowork.desktop.client.feature.main.ui

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.use
import com.cowork.desktop.client.data.network.FakeAuthRepository
import com.cowork.desktop.client.data.network.FakeHttpEngine
import com.cowork.desktop.client.data.network.FakeResponse
import com.cowork.desktop.client.data.network.createHttpClient
import com.cowork.desktop.client.data.remote.ChannelApi
import com.cowork.desktop.client.data.remote.ChatApi
import com.cowork.desktop.client.data.remote.UserApi
import com.cowork.desktop.client.data.repository.DefaultChannelRepository
import com.cowork.desktop.client.data.repository.DefaultChatRepository
import com.cowork.desktop.client.data.repository.DefaultUserRepository
import io.ktor.client.plugins.ClientRequestException
import io.ktor.http.HttpStatusCode
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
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

    @OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
    @Test
    fun missingConversationWaitsForTheRetryButton() = runBlocking {
        val reads = AtomicInteger()
        val engine = FakeHttpEngine { request ->
            if (request.url.substringBefore('?').endsWith("/channels/10/messages") && reads.incrementAndGet() > 1) {
                FakeResponse(HttpStatusCode.OK, """{"data":[]}""")
            } else {
                FakeResponse(HttpStatusCode.NotFound, "")
            }
        }
        createHttpClient(engine).use { client ->
            val auth = FakeAuthRepository()
            val baseUrl = "https://gw.test"
            val chat = DefaultChatRepository(auth, ChatApi(client, baseUrl))
            val users = DefaultUserRepository(auth, UserApi(client, baseUrl))
            val channels = DefaultChannelRepository(auth, ChannelApi(client, baseUrl))
            ImageComposeScene(480, 360) {
                DirectMessagePane(10, 1, {}, chat, users, channels)
            }.use { scene ->
                fun nodeWithText(text: String) = scene.semanticsOwners.single().getAllSemanticsNodes(true)
                    .firstOrNull { node -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true }
                suspend fun renderUntil(done: () -> Boolean) {
                    do {
                        scene.render().close()
                        delay(80)
                    } while (!done())
                }

                withTimeout(10_000) { renderUntil { nodeWithText("다시 시도") != null } }
                assertNull(withTimeoutOrNull(3_500) { renderUntil { reads.get() > 1 } })
                val button = assertNotNull(nodeWithText("다시 시도"))
                assertTrue(assertNotNull(button.config[SemanticsActions.OnClick].action).invoke())
                withTimeout(10_000) { renderUntil { nodeWithText("아직 메시지가 없습니다") != null } }
                assertEquals(2, reads.get())
            }
        }
    }
}
