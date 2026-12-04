package com.cowork.desktop.client.util

import com.cowork.desktop.client.feature.auth.openSystemBrowser
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.util.cio.writeChannel
import io.ktor.utils.io.copyAndClose
import java.nio.file.Files
import kotlin.system.exitProcess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

private const val RELEASES_URL = "https://github.com/team-cowork/cowork-desktop-app-client/releases"
private const val LATEST_RELEASE_API = "https://api.github.com/repos/team-cowork/cowork-desktop-app-client/releases/latest"

private val osName = System.getProperty("os.name").lowercase()
private val isWindows = osName.startsWith("windows")

// CD가 첨부하는 설치 파일: Windows MSI, macOS DMG.
private val installerExtension = when {
    isWindows -> ".msi"
    osName.contains("mac") -> ".dmg"
    else -> null
}

actual val installedAppVersion: String = System.getProperty("cowork.app.version", "1.0.0")

// 릴리스 조회는 15초로 제한하고, 오래 걸리는 설치 파일 다운로드만 0(무제한)으로 끈다.
private fun updateClient(requestTimeoutMillis: Long = 15_000) = HttpClient(CIO) {
    expectSuccess = true
    engine { requestTimeout = requestTimeoutMillis }
}

actual suspend fun fetchLatestRelease(): AppRelease = updateClient().use { client ->
    val release = Json.parseToJsonElement(
        client.get(LATEST_RELEASE_API) {
            header(HttpHeaders.UserAgent, "cowork-desktop")
            header(HttpHeaders.Accept, "application/vnd.github+json")
        }.bodyAsText()
    ).jsonObject
    val tag = release.getValue("tag_name").jsonPrimitive.content
    val version = releaseTagVersion(tag) ?: error("알 수 없는 릴리스 태그입니다: $tag")
    // 내려받아 실행할 파일이므로 이 저장소의 릴리스 첨부 파일만 받는다.
    val installerUrl = installerExtension?.let { extension ->
        release.getValue("assets").jsonArray
            .map { it.jsonObject.getValue("browser_download_url").jsonPrimitive.content }
            .firstOrNull { it.startsWith("$RELEASES_URL/download/$tag/") && it.endsWith(extension) }
    }
    AppRelease(tag = tag, version = version, installerUrl = installerUrl, pageUrl = "$RELEASES_URL/tag/$tag")
}

actual suspend fun installRelease(release: AppRelease) {
    val url = release.installerUrl ?: return withContext(Dispatchers.IO) { openSystemBrowser(release.pageUrl) }
    val directory = withContext(Dispatchers.IO) { Files.createTempDirectory("cowork-update").toFile() }
    val installer = directory.resolve("cowork-${release.tag}$installerExtension")
    try {
        updateClient(requestTimeoutMillis = 0).use { client ->
            client.prepareGet(url) { header(HttpHeaders.UserAgent, "cowork-desktop") }
                .execute { it.bodyAsChannel().copyAndClose(installer.writeChannel()) }
        }
    } catch (e: Throwable) {
        // 실패하거나 취소된 다운로드의 부분 파일이 임시 폴더에 쌓이지 않게 지운다.
        directory.deleteRecursively()
        throw e
    }
    val command = if (isWindows) listOf("msiexec", "/i", installer.path) else listOf("open", installer.path)
    withContext(Dispatchers.IO) { ProcessBuilder(command).start() }
    // Windows는 MSI 설치 프로그램이 앱을 교체하고, macOS는 DMG만 열리므로 사용자가 앱을 Applications로 끌어 교체한다.
    // 두 경우 모두 실행 중인 앱 파일을 교체할 수 있도록 종료한다.
    exitProcess(0)
}
