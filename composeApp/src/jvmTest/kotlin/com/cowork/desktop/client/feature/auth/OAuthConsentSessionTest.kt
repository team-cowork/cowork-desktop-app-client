package com.cowork.desktop.client.feature.auth

import com.cowork.desktop.client.config.GatewayService
import com.cowork.desktop.client.data.network.FakeAuthRepository
import com.cowork.desktop.client.data.network.FakeHttpEngine
import com.cowork.desktop.client.data.network.FakeResponse
import com.cowork.desktop.client.data.network.RecordedRequest
import com.cowork.desktop.client.data.network.createHttpClient
import com.cowork.desktop.client.data.remote.OAuthConsentApi
import com.cowork.desktop.client.data.remote.OAuthConsentDecision
import com.cowork.desktop.client.data.repository.AuthRepository
import com.cowork.desktop.client.domain.model.AuthTokens
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.io.IOException
import java.net.URI
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class OAuthConsentSessionTest {
    @Test
    fun `reads gateway details and sends an authenticated approval or denial`() = runBlocking {
        for (decision in OAuthConsentDecision.entries) {
            val redirect = if (decision == OAuthConsentDecision.Approve) {
                "https://client.example/callback?code=success&state=client"
            } else {
                "http://127.0.0.1:5210/callback?error=access_denied&state=client"
            }
            val opened = mutableListOf<URI>()
            scenario(
                handler = { req -> success(if (req.method == HttpMethod.Get) details else redirectBody(redirect)) },
                browse = { opened += it },
            ) { session, engine ->
                session.load()
                val ready = assertIs<ConsentState.Ready>(session.state.value)
                assertEquals("Claude Code", ready.details.clientName)
                assertEquals(listOf("workspace:read", "chat:read", "chat:write"), ready.details.scopes)
                assertEquals("client.example", ready.details.redirectUriHost)
                assertEquals("account@example.test", ready.email)
                assertEquals(12L, ready.accountId)

                session.decide(decision)
                assertEquals(ConsentState.BrowserOpened(decision), session.state.value)
                assertEquals(listOf(URI(redirect)), opened)
                assertEquals(listOf(HttpMethod.Get, HttpMethod.Post), engine.requests.map { it.method })
                assertEquals(listOf(endpoint, "$endpoint/${decision.endpoint}"), engine.requests.map { it.url })
                engine.requests.forEach { assertEquals("Bearer ${tokens.accessToken}", it.headers[HttpHeaders.Authorization]) }
            }
        }
    }

    @Test
    fun `a request held through sign-in loads the same id with the new session`() = runBlocking {
        var signedIn = false
        val auth = object : AuthRepository by FakeAuthRepository(tokens) {
            override suspend fun getStoredTokens() = tokens.takeIf { signedIn }
        }
        scenario(auth = auth, handler = { FakeResponse(HttpStatusCode.OK, details) }) { before, engine ->
            before.load()
            assertEquals(ConsentState.SignInRequired, before.state.value)
            assertTrue(engine.requests.isEmpty())

            signedIn = true
            scenario(auth = auth, handler = { FakeResponse(HttpStatusCode.OK, details) }) { after, resumed ->
                after.load()
                val ready = assertIs<ConsentState.Ready>(after.state.value)
                assertEquals(id, ready.details.requestId)
                assertEquals(endpoint, resumed.requests.single().url)
            }
        }
    }

    @Test
    fun `expired processed and forbidden statuses work for lookup and decision`() = runBlocking {
        val cases = mapOf(
            HttpStatusCode.NotFound to ConsentState.Expired,
            HttpStatusCode.Conflict to ConsentState.AlreadyProcessed,
            HttpStatusCode.Forbidden to ConsentState.Forbidden,
        )
        for ((status, expected) in cases) {
            val error = FakeResponse(status, """{"code":${status.value},"message":"server error"}""")
            scenario(handler = { error }) { session, _ ->
                session.load()
                assertEquals(expected, session.state.value)
            }
            scenario(handler = { if (it.method == HttpMethod.Get) success(details) else error }) { session, _ ->
                session.load()
                session.decide(OAuthConsentDecision.Approve)
                assertEquals(expected, session.state.value)
            }
        }
    }

    @Test
    fun `rejects a malformed response and never follows an HTTP redirect from the API`() = runBlocking {
        scenario(handler = { success(details.replace(id, "different-id")) }) { session, _ ->
            session.load()
            assertEquals(ConsentState.LoadFailed, session.state.value)
        }
        scenario(handler = { req ->
            if (req.method == HttpMethod.Get) success(details) else FakeResponse(
                HttpStatusCode.Found,
                "",
                headersOf(HttpHeaders.Location, "https://external.example/callback"),
            )
        }) { session, engine ->
            session.load()
            session.decide(OAuthConsentDecision.Approve)
            assertEquals(ConsentState.SubmitFailed, session.state.value)
            assertEquals(2, engine.requests.size)
        }
        scenario(handler = { req ->
            success(if (req.method == HttpMethod.Get) details else redirectBody("http://other.example/callback"))
        }) { session, _ ->
            session.load()
            session.decide(OAuthConsentDecision.Approve)
            assertEquals(ConsentState.InvalidRedirect, session.state.value)
        }
    }

    @Test
    fun `browser failure retains the decision and retry does not submit again`() = runBlocking {
        val redirect = "http://localhost:4010/callback?error=access_denied"
        var openAttempts = 0
        scenario(
            handler = { req -> success(if (req.method == HttpMethod.Get) details else redirectBody(redirect)) },
            browse = { if (++openAttempts == 1) throw IOException("browser unavailable") },
        ) { session, engine ->
            session.load()
            session.decide(OAuthConsentDecision.Deny)
            assertEquals(ConsentState.BrowserFailed(URI(redirect), OAuthConsentDecision.Deny), session.state.value)
            session.retryBrowser()
            assertEquals(ConsentState.BrowserOpened(OAuthConsentDecision.Deny), session.state.value)
            assertEquals(2, openAttempts)
            assertEquals(2, engine.requests.size)
        }
    }

    @Test
    fun `a decision in flight blocks a competing decision`() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val allowResponse = CompletableDeferred<Unit>()
        scenario(
            handler = { req ->
                if (req.method == HttpMethod.Get) {
                    success(details)
                } else {
                    started.complete(Unit)
                    allowResponse.await()
                    success(redirectBody("https://client.example/callback?code=success"))
                }
            },
            browse = {},
        ) { session, engine ->
            session.load()
            val decision = launch { session.decide(OAuthConsentDecision.Approve) }
            started.await()
            try {
                assertEquals(ConsentState.Submitting, session.state.value)
                session.decide(OAuthConsentDecision.Deny)
            } finally {
                allowResponse.complete(Unit)
            }
            decision.join()
            assertEquals(ConsentState.BrowserOpened(OAuthConsentDecision.Approve), session.state.value)
            assertEquals(1, engine.requests.count { it.method == HttpMethod.Post })
        }
    }

    @Test
    fun `requires sign-in when credentials are unavailable or rejected after refresh`() = runBlocking {
        val signedOut = object : AuthRepository by FakeAuthRepository() {
            override suspend fun getStoredTokens(): AuthTokens? = null
        }
        scenario(auth = signedOut, handler = { error("Unexpected HTTP call") }) { session, engine ->
            session.load()
            assertEquals(ConsentState.SignInRequired, session.state.value)
            assertTrue(engine.requests.isEmpty())
        }
        scenario(handler = { FakeResponse(HttpStatusCode.Unauthorized, """{"code":401,"message":"Unauthorized"}""") }) { session, engine ->
            session.load()
            assertEquals(ConsentState.SignInRequired, session.state.value)
            assertEquals(2, engine.requests.size)
        }
    }

    @Test
    fun `an account switch after review prevents the approval request`() = runBlocking {
        var currentTokens = tokens
        val auth = object : AuthRepository by FakeAuthRepository() {
            override suspend fun getStoredTokens() = currentTokens
        }
        scenario(auth = auth, handler = { success(details) }) { session, engine ->
            session.load()
            currentTokens = authTokens(13)
            session.decide(OAuthConsentDecision.Approve)
            assertEquals(ConsentState.AccountChanged, session.state.value)
            assertEquals(1, engine.requests.size)
        }
    }

    private suspend fun scenario(
        auth: AuthRepository = FakeAuthRepository(tokens),
        handler: suspend (RecordedRequest) -> FakeResponse,
        browse: suspend (URI) -> Unit = { error("Unexpected browser open") },
        block: suspend (OAuthConsentSession, FakeHttpEngine) -> Unit,
    ) {
        val engine = FakeHttpEngine(handler)
        createHttpClient(engine).use { client ->
            OAuthConsentApi(client, GatewayService.Authorization.baseUrl(apiBase)).use { api ->
                block(OAuthConsentSession(id, auth, api, browse), engine)
            }
        }
    }

    private fun success(payload: String) =
        FakeResponse(HttpStatusCode.OK, """{"code":200,"message":"OK","data":$payload}""")

    private fun redirectBody(url: String) = """{"redirect_url":"$url"}"""

    private companion object {
        const val apiBase = "https://api.example/api"
        val id = "a1".repeat(32)
        val endpoint = "$apiBase/authorization/oauth/consent-requests/$id"
        val details = """
            {"request_id":"$id","client_name":"Claude Code","client_id":"https://client.example/metadata",
             "scopes":["workspace:read","chat:read","chat:write"],"redirect_uri_host":"client.example",
             "resource":"https://mcp.example/mcp","expires_at":"2026-12-02T00:00:00Z"}
        """.trimIndent()
        val tokens = authTokens(12)

        fun authTokens(accountId: Long): AuthTokens {
            val payload = """{"sub":"$accountId","email":"account@example.test"}"""
            val encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(payload.toByteArray())
            return AuthTokens("header.$encoded.signature", "refresh")
        }
    }
}
