package com.cowork.desktop.client.util

import com.cowork.desktop.client.data.network.FakeHttpEngine
import com.cowork.desktop.client.data.network.FakeResponse
import io.ktor.client.HttpClient
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import java.io.IOException
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PublicReleaseLookupTest {
    private val releases = "https://github.com/team-cowork/cowork-desktop-app-client/releases"

    private fun redirect(to: String) = FakeResponse(HttpStatusCode.Found, "", headersOf(HttpHeaders.Location, to))

    @Test
    fun findsBothInstallersWhileTheRestApiIsRateLimited() = runBlocking {
        for ((extension, name) in listOf(".msi" to "cowork-1.0.4-windows-x64.msi", ".dmg" to "cowork-1.0.4.dmg")) {
            val asset = "$releases/download/v1.0.4/$name"
            val engine = FakeHttpEngine { request ->
                when (request.url) {
                    "$releases/latest" -> redirect("$releases/tag/v1.0.4")
                    asset -> redirect("https://release-assets.githubusercontent.com/installer")
                    else -> FakeResponse(HttpStatusCode.Forbidden, "API rate limit exceeded")
                }
            }
            HttpClient(engine) { followRedirects = false }.use { client ->
                assertEquals(AppRelease("v1.0.4", "1.0.4", asset, "$releases/tag/v1.0.4"), fetchLatestRelease(client, extension))
            }
            assertEquals(listOf("$releases/latest", asset), engine.requests.map { it.url })
            assertTrue(engine.requests.all { it.method == HttpMethod.Head })
        }
    }

    @Test
    fun missingInstallerAndUnsupportedPlatformsKeepTheReleasePage() = runBlocking {
        for (extension in listOf(".msi", null)) {
            val engine = FakeHttpEngine { request ->
                if (request.url == "$releases/latest") redirect("/team-cowork/cowork-desktop-app-client/releases/tag/v1.2.0")
                else FakeResponse(HttpStatusCode.NotFound, "")
            }
            HttpClient(engine) { followRedirects = false }.use { client ->
                val release = fetchLatestRelease(client, extension)
                assertNull(release.installerUrl)
                assertEquals("$releases/tag/v1.2.0", release.pageUrl)
            }
            assertEquals(if (extension == null) 1 else 2, engine.requests.size)
        }
    }

    @Test
    fun aTemporaryAssetFailureKeepsTheKnownVersionAndInstaller() = runBlocking {
        for (status in listOf(HttpStatusCode.TooManyRequests, null)) {
            val engine = FakeHttpEngine { request ->
                when {
                    request.url == "$releases/latest" -> redirect("$releases/tag/v1.0.4")
                    status != null -> FakeResponse(status, "")
                    else -> throw IOException("설치 파일 조회 연결 끊김")
                }
            }
            HttpClient(engine) { followRedirects = false }.use { client ->
                val release = fetchLatestRelease(client, ".msi")
                assertEquals("1.0.4", release.version)
                assertEquals("$releases/download/v1.0.4/cowork-1.0.4-windows-x64.msi", release.installerUrl)
            }
        }
    }

    @Test
    fun acceptsOnlyAnOfficialStableReleaseRedirect() = runBlocking {
        for (target in listOf("https://example.org/releases/tag/v1.2.3", "$releases/tag/v1.2.3-rc1", "$releases/tag/v1.2.3?file=other")) {
            val engine = FakeHttpEngine { redirect(target) }
            HttpClient(engine) { followRedirects = false }.use { client ->
                assertFailsWith<IllegalStateException> { fetchLatestRelease(client, ".msi") }
            }
            assertEquals(listOf("$releases/latest"), engine.requests.map { it.url })
        }
    }
}
