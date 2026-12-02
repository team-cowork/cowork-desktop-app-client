package com.cowork.desktop.client.feature.auth

import com.cowork.desktop.client.config.AppConfig
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.net.URI
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OAuthConsentUriTest {
    @Test
    fun `consent requests and login callbacks reach separate receivers`() {
        val callback = DesktopOAuthCallbackRegistry.prepareForCallback()
        try {
            DesktopOAuthCallbackRegistry.acceptLaunchArgs(arrayOf("invalid uri", consentUri))
            assertEquals(id, DesktopOAuthCallbackRegistry.consentRequests.tryReceive().getOrNull())
            assertFalse(callback.isCompleted)

            val callbackUri = URI(
                "cowork://${AppConfig.DESKTOP_OAUTH_CALLBACK_HOST}${AppConfig.DESKTOP_OAUTH_CALLBACK_PATH}?state=s&code=c",
            )
            DesktopOAuthCallbackRegistry.acceptLaunchArgs(arrayOf(callbackUri.toString(), consentUri)) {
                error("The existing login callback must not be forwarded")
            }
            assertEquals(callbackUri, runBlocking { withTimeout(1_000) { callback.await() } })
            assertNull(DesktopOAuthCallbackRegistry.consentRequests.tryReceive().getOrNull())
        } finally {
            DesktopOAuthCallbackRegistry.cancel(callback)
            DesktopOAuthCallbackRegistry.dismissConsent(id)
        }
    }

    @Test
    fun `an open consent is reused until it is dismissed`() {
        try {
            assertTrue(DesktopOAuthCallbackRegistry.offerConsent(id))
            assertEquals(id, DesktopOAuthCallbackRegistry.consentRequests.tryReceive().getOrNull())
            assertTrue(DesktopOAuthCallbackRegistry.offerConsent(id))
            assertNull(DesktopOAuthCallbackRegistry.consentRequests.tryReceive().getOrNull())
            DesktopOAuthCallbackRegistry.dismissConsent(id)
            assertTrue(DesktopOAuthCallbackRegistry.offerConsent(id))
            assertEquals(id, DesktopOAuthCallbackRegistry.consentRequests.tryReceive().getOrNull())
        } finally {
            DesktopOAuthCallbackRegistry.dismissConsent(id)
        }
    }

    @Test
    fun `only the server consent deeplink form parses`() {
        assertEquals(id, parseConsentRequestId(URI(consentUri)))
        listOf(
            "HTTPS://oauth/consent?request=$id",
            "cowork://oauth/consent",
            "cowork://oauth/consent?request=",
            "cowork://oauth/consent?request=..%2F123",
            "cowork://oauth/consent?request=$id&request=$id",
            "cowork://oauth/consent?request=$id&client_name=spoofed",
            "cowork://oauth/%63onsent?request=$id",
            "cowork://oauth/consent/?request=$id",
            "cowork://oauth:80/consent?request=$id",
            "cowork://attacker@oauth/consent?request=$id",
            "$consentUri#fragment",
        ).forEach { assertNull(parseConsentRequestId(URI(it)), it) }
    }

    @Test
    fun `HTTPS and exact HTTP loopback hosts allow browser callbacks`() {
        listOf(
            "https://client.example/callback?code=code&state=s%26t",
            "https://client.example:9443/callback?error=access_denied",
            "http://localhost:123/callback",
            "http://LOCALHOST/callback",
            "http://127.0.0.1:123/callback",
            "http://[::1]:123/callback",
        ).forEach { assertEquals(URI(it), consentBrowserRedirect(it), it) }

        listOf(
            "http://client.example/callback", "http://localhost.example/callback",
            "http://127.0.0.2/callback", "http://127.1/callback", "http://localhost./callback",
            "http://[::ffff:127.0.0.1]/callback", "http://[::1%25zone]/callback",
            "http://localhost:99999/callback", "https://client.example:/callback",
            "https://client.example:0/callback", "https://client.example/callback#fragment",
            "https://attacker@client.example/callback", "http://localhost@client.example/callback",
            "http://localhost%2f.example/callback", "https:///callback", "https:opaque",
            "//client.example/callback", "file:///callback", "cowork://oauth/callback",
            "javascript:alert(1)", "https://a\\@b/callback",
        ).forEach { assertNull(consentBrowserRedirect(it), it) }
    }

    private companion object {
        val id = "a1".repeat(32)
        val consentUri = "cowork://oauth/consent?request=$id"
    }
}
