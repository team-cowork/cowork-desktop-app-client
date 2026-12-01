package com.cowork.desktop.client.data.repository

import com.cowork.desktop.client.config.GatewayService
import com.cowork.desktop.client.data.local.TokenStorage
import com.cowork.desktop.client.data.network.FakeHttpEngine
import com.cowork.desktop.client.data.network.FakeResponse
import com.cowork.desktop.client.data.network.createHttpClient
import com.cowork.desktop.client.data.remote.AuthApi
import com.cowork.desktop.client.domain.model.AuthTokens
import com.cowork.desktop.client.feature.auth.OAuthCallback
import com.cowork.desktop.client.feature.auth.OAuthLauncher
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val REDIRECT = "http://localhost:19420/callback"
private val BASE = GatewayService.Authorization.baseUrl("https://gw.test/api")

class DefaultAuthRepositoryTest {

    private class MemoryTokenStorage(var access: String? = null, var refresh: String? = null) : TokenStorage {
        override suspend fun getAccessToken() = access
        override suspend fun getRefreshToken() = refresh
        override suspend fun saveTokens(accessToken: String, refreshToken: String) {
            access = accessToken
            refresh = refreshToken
        }
        override suspend fun clearTokens() {
            access = null
            refresh = null
        }
    }

    /** 브라우저 대신 authorization URL의 state를 그대로 돌려준다. */
    private class FakeLauncher : OAuthLauncher {
        val opened = mutableListOf<String>()
        override val redirectUri = REDIRECT
        override suspend fun launch(authorizationUrl: String): OAuthCallback {
            opened += authorizationUrl
            val state = authorizationUrl.substringAfter("state=")
            return OAuthCallback(state = state, code = "code-$state", error = null)
        }
    }

    private fun json(status: HttpStatusCode, body: String, vararg cookies: String) = FakeResponse(
        status,
        body,
        headersOf(HttpHeaders.ContentType to listOf("application/json"), HttpHeaders.SetCookie to cookies.toList()),
    )

    private fun loginCookie(name: String, value: String, maxAge: Int = 600) =
        "__Host-cowork_oauth_$name=$value; Path=/; Max-Age=$maxAge; HttpOnly; Secure; SameSite=None"

    @Test
    fun githubOnlyLoginReturnsTokensFromFirstCallback() = runBlocking {
        val engine = FakeHttpEngine { req ->
            if (req.url.endsWith("/auth/authorize")) {
                json(HttpStatusCode.OK, """{"authorization_url":"https://github.test/login?state=s1"}""", loginCookie("h1", "sess1"))
            } else {
                json(HttpStatusCode.OK, """{"access_token":"a","refresh_token":"r","token_type":"Bearer","expires_in":900}""")
            }
        }
        val repo = DefaultAuthRepository(MemoryTokenStorage(), AuthApi(createHttpClient(engine), BASE))
        val launcher = FakeLauncher()

        assertEquals(AuthTokens("a", "r"), repo.signIn(launcher))

        val (authorize, callback) = engine.requests
        assertEquals("https://gw.test/api/authorization/auth/authorize", authorize.url)
        assertEquals("""{"redirect_uri":"$REDIRECT","provider":"GITHUB"}""", authorize.body)
        assertEquals("https://gw.test/api/authorization/auth/callback", callback.url)
        assertEquals(
            """{"state":"s1","code":"code-s1","datagsm_redirect_uri":"$REDIRECT"}""",
            callback.body,
        )
        // authorize가 내린 일회용 __Host- 쿠키가 callback에 되돌아가야 서버가 로그인 시도를 찾는다.
        assertTrue(callback.headers[HttpHeaders.Cookie].orEmpty().contains("__Host-cowork_oauth_h1=sess1"))
        assertEquals(listOf("https://github.test/login?state=s1"), launcher.opened)
    }

    @Test
    fun acceptedCallbackOpensDataGsmStepThenReturnsTokens() = runBlocking {
        val callbacks = AtomicInteger()
        val engine = FakeHttpEngine { req ->
            when {
                req.url.endsWith("/auth/authorize") ->
                    json(HttpStatusCode.OK, """{"authorization_url":"https://github.test/login?state=s1"}""", loginCookie("h1", "sess1"))
                callbacks.incrementAndGet() == 1 -> json(
                    HttpStatusCode.Accepted,
                    // Gateway CommonApiResponse로 감싼 응답도 풀어야 한다.
                    """{"status":"ACCEPTED","code":202,"message":"ok","data":{"authorization_url":"https://datagsm.test/authorize?state=s2"}}""",
                    loginCookie("h1", "", maxAge = 0),
                    loginCookie("h2", "sess2"),
                )
                else -> json(HttpStatusCode.OK, """{"access_token":"a2","refresh_token":"r2"}""")
            }
        }
        val repo = DefaultAuthRepository(MemoryTokenStorage(), AuthApi(createHttpClient(engine), BASE))
        val launcher = FakeLauncher()

        assertEquals(AuthTokens("a2", "r2"), repo.signIn(launcher))

        assertEquals(
            listOf("https://github.test/login?state=s1", "https://datagsm.test/authorize?state=s2"),
            launcher.opened,
        )
        assertEquals(3, engine.requests.size)
        val second = engine.requests[2]
        assertTrue(second.body.contains(""""state":"s2""""))
        assertTrue(second.headers[HttpHeaders.Cookie].orEmpty().contains("__Host-cowork_oauth_h2=sess2"))
    }

    @Test
    fun parallelUnauthorizedCallsRefreshOnlyOnce() = runBlocking {
        val refreshCalls = AtomicInteger()
        val engine = FakeHttpEngine { req ->
            when {
                req.url.endsWith("/auth/refresh") -> {
                    refreshCalls.incrementAndGet()
                    delay(50)
                    json(HttpStatusCode.OK, """{"access_token":"new","refresh_token":"r2"}""")
                }
                req.headers[HttpHeaders.Authorization] == "Bearer new" -> json(HttpStatusCode.OK, "{}")
                else -> json(HttpStatusCode.Unauthorized, """{"error":"expired"}""")
            }
        }
        val client = createHttpClient(engine)
        val storage = MemoryTokenStorage("old", "r1")
        val repo = DefaultAuthRepository(storage, AuthApi(client, BASE))

        val results = List(8) {
            async {
                repo.authorized { token ->
                    client.get("https://gw.test/api/user/users/me") { bearerAuth(token) }
                    token
                }
            }
        }.awaitAll()

        assertEquals(1, refreshCalls.get())
        assertTrue(results.all { it == "new" })
        assertEquals("r2", storage.refresh)
    }
}
