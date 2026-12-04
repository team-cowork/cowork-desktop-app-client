package com.cowork.desktop.client.util

data class AppRelease(
    val tag: String,
    val version: String,
    /** 이 OS용 설치 파일. 없으면 릴리스 페이지로 안내한다. */
    val installerUrl: String?,
    val pageUrl: String,
)

/** 설치된 앱 버전. 개발 실행은 기본값 1.0.0이다. */
expect val installedAppVersion: String

/** GitHub에 공개된 최신 릴리스를 조회한다. */
expect suspend fun fetchLatestRelease(): AppRelease

/** 설치 파일을 내려받아 실행하고 앱을 종료한다. 설치 파일이 없으면 릴리스 페이지를 연다. */
expect suspend fun installRelease(release: AppRelease)

/** 릴리스 태그 vX.Y.Z의 앱 버전 X.Y.Z. 다른 형식(예전 vYYYYMMDD.N 등)은 null이다. */
internal fun releaseTagVersion(tag: String): String? =
    Regex("""v(\d+\.\d+\.\d+)""").matchEntire(tag)?.groupValues?.get(1)

internal fun isNewerVersion(candidate: String, current: String): Boolean {
    val a = candidate.split('.').map { it.toIntOrNull() ?: 0 }
    val b = current.split('.').map { it.toIntOrNull() ?: 0 }
    return (0 until maxOf(a.size, b.size))
        .map { a.getOrElse(it) { 0 }.compareTo(b.getOrElse(it) { 0 }) }
        .firstOrNull { it != 0 }?.let { it > 0 } ?: false
}
