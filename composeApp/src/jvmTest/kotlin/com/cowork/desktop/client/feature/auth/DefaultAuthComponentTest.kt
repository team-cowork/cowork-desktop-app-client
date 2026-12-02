package com.cowork.desktop.client.feature.auth

import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.cowork.desktop.client.data.network.FakeAuthRepository
import com.cowork.desktop.client.data.repository.AuthRepository
import com.cowork.desktop.client.domain.model.AuthTokens
import com.cowork.desktop.client.feature.auth.component.DefaultAuthComponent
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import javax.swing.SwingUtilities
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class DefaultAuthComponentTest {
    @Test
    fun `a saved session authenticates when the app starts from a deeplink`() = runBlocking {
        withAuthComponent(restoreSession = true) { _, authenticated, _ ->
            withTimeout(5_000) { authenticated.await() }
        }
    }

    @Test
    fun `consent reauthentication waits for an explicit login`() = runBlocking {
        withAuthComponent(restoreSession = false) { component, authenticated, calls ->
            SwingUtilities.invokeAndWait { assertFalse(authenticated.isCompleted) }
            assertEquals(emptyList(), calls)

            SwingUtilities.invokeAndWait { component.onLoginClick() }
            withTimeout(5_000) { authenticated.await() }
            assertEquals(listOf("login", "save"), calls)
        }
    }

    private suspend fun withAuthComponent(
        restoreSession: Boolean,
        test: suspend (DefaultAuthComponent, CompletableDeferred<Unit>, List<String>) -> Unit,
    ) {
        val calls = mutableListOf<String>()
        val tokens = AuthTokens("access", "refresh")
        val auth = object : AuthRepository by FakeAuthRepository(tokens) {
            override suspend fun getStoredTokens(): AuthTokens {
                calls += "restore"
                return tokens
            }

            override suspend fun signIn(launcher: OAuthLauncher, provider: String): AuthTokens {
                calls += "login"
                return tokens
            }

            override suspend fun saveTokens(tokens: AuthTokens) {
                calls += "save"
            }
        }
        val lifecycle = LifecycleRegistry()
        val authenticated = CompletableDeferred<Unit>()
        lateinit var component: DefaultAuthComponent
        SwingUtilities.invokeAndWait {
            component = DefaultAuthComponent(
                componentContext = DefaultComponentContext(lifecycle),
                storeFactory = DefaultStoreFactory(),
                authRepository = auth,
                oAuthLauncher = object : OAuthLauncher {
                    override val redirectUri = "http://localhost/callback"
                    override suspend fun launch(authorizationUrl: String): OAuthCallback =
                        error("Fake repository owns sign-in")
                },
                onAuthenticated = { authenticated.complete(Unit) },
                restoreSession = restoreSession,
            )
        }
        try {
            test(component, authenticated, calls)
        } finally {
            SwingUtilities.invokeAndWait { lifecycle.destroy() }
        }
    }
}
