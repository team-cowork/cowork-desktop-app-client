package com.cowork.desktop.client.util

import com.cowork.desktop.client.feature.auth.openSystemBrowser
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.expectSuccess
import io.ktor.client.request.head
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.util.cio.writeChannel
import io.ktor.utils.io.copyAndClose
import java.io.File
import java.io.IOException
import java.net.URI
import java.nio.file.Files
import java.nio.file.Path
import java.util.Base64
import kotlin.system.exitProcess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val RELEASES_URL = "https://github.com/team-cowork/cowork-desktop-app-client/releases"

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
private fun updateClient(requestTimeoutMillis: Long = 15_000, redirects: Boolean = true) = HttpClient(CIO) {
    expectSuccess = true
    followRedirects = redirects
    engine { requestTimeout = requestTimeoutMillis }
}

actual suspend fun fetchLatestRelease(): AppRelease = updateClient(redirects = false).use { client ->
    fetchLatestRelease(client, installerExtension)
}

private suspend fun HttpClient.releaseHead(url: String) = head(url) {
    expectSuccess = false
    header(HttpHeaders.UserAgent, "cowork-desktop")
}

internal suspend fun fetchLatestRelease(client: HttpClient, extension: String?): AppRelease {
    val latestUrl = "$RELEASES_URL/latest"
    val response = client.releaseHead(latestUrl)
    val location = response.headers[HttpHeaders.Location]
    check(response.status.value in 300..399 && location != null) { "공개 릴리스 조회 실패 (${response.status})" }
    val pageUrl = URI(latestUrl).resolve(location).toString()
    val tag = pageUrl.removePrefix("$RELEASES_URL/tag/")
    val version = releaseTagVersion(tag) ?: error("공식 릴리스의 버전 주소를 확인할 수 없습니다.")
    val fileName = when (extension) {
        ".msi" -> "cowork-$version-windows-x64.msi"
        ".dmg" -> "cowork-$version.dmg"
        else -> null
    }
    val installerUrl = fileName?.let { "$RELEASES_URL/download/$tag/$it" }?.takeIf { url ->
        // 일시적인 조회 실패는 다운로드할 때 다시 시도하고, 파일이 없다고 확인될 때만 릴리스 페이지를 연다.
        try {
            val status = client.releaseHead(url).status
            status != HttpStatusCode.NotFound && status != HttpStatusCode.Gone
        } catch (_: IOException) {
            true
        }
    }
    return AppRelease(tag, version, installerUrl, pageUrl)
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
    val builder = if (isWindows) windowsInstallCommand(installer) else ProcessBuilder("open", installer.path)
    withContext(Dispatchers.IO) { builder.directory(directory).start() }
    // Windows는 MSI 설치 프로그램이 앱을 교체하고, macOS는 DMG만 열리므로 사용자가 앱을 Applications로 끌어 교체한다.
    // 두 경우 모두 실행 중인 앱 파일을 교체할 수 있도록 종료한다.
    exitProcess(0)
}

// 앱이 종료된 뒤에도 남는 PowerShell이 MSI 설치가 끝나길 기다렸다가 앱을 다시 실행한다.
// 설치를 취소하거나 실패해도 기존 앱이 남아 있으므로 그대로 다시 실행한다.
// /passive는 설치 마법사 없이 진행 막대만 보여 줘 앱이 꺼진 동안 업데이트 중임을 알린다.
// 사용자 폴더 설치라 관리자 권한 확인 창도 뜨지 않는다. 앱을 다시 실행하므로 /norestart로 재부팅을 막는다.
private fun windowsInstallCommand(installer: File): ProcessBuilder {
    val script = """
        Start-Process msiexec.exe -ArgumentList '/i', ('"{0}"' -f ${'$'}env:COWORK_UPDATE_INSTALLER), '/passive', '/norestart' -Wait
        if (${'$'}env:COWORK_UPDATE_LAUNCHER) { Start-Process ${'$'}env:COWORK_UPDATE_LAUNCHER }
    """.trimIndent()
    val encoded = Base64.getEncoder().encodeToString(script.toByteArray(Charsets.UTF_16LE))
    val windowsDir = System.getenv("SystemRoot") ?: "C:\\Windows"
    return ProcessBuilder(
        Path.of(windowsDir, "System32", "WindowsPowerShell", "v1.0", "powershell.exe").toString(),
        "-NoProfile", "-NonInteractive", "-WindowStyle", "Hidden", "-EncodedCommand", encoded,
    ).apply {
        environment()["COWORK_UPDATE_INSTALLER"] = installer.path
        // 설치본에서 실행할 때만 jpackage가 실행 파일 경로를 넘긴다.
        System.getProperty("jpackage.app-path")?.let { environment()["COWORK_UPDATE_LAUNCHER"] = it }
    }
}
