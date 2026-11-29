package com.cowork.desktop.client.feature.auth

import com.cowork.desktop.client.config.AppConfig
import kotlinx.coroutines.CompletableDeferred
import java.awt.Desktop
import java.net.URI

object DesktopOAuthCallbackRegistry {
    private val lock = Any()
    private var pendingCallback: CompletableDeferred<URI>? = null
    private var bufferedCallback: URI? = null

    /** 새 로그인 단계를 시작한다. 이전 시도에서 남은 callback은 state가 달라 쓸 수 없으므로 버린다. */
    fun prepareForCallback(): CompletableDeferred<URI> = synchronized(lock) {
        bufferedCallback = null
        pendingCallback?.cancel()
        CompletableDeferred<URI>().also { pendingCallback = it }
    }

    /** 시간 초과·취소·완료 후 대기 중인 callback을 정리한다. */
    fun cancel(deferred: CompletableDeferred<URI>) = synchronized(lock) {
        if (pendingCallback === deferred) pendingCallback = null
        deferred.cancel()
    }

    fun acceptLaunchArgs(args: Array<String>) {
        args.asSequence()
            .mapNotNull { runCatching { URI(it) }.getOrNull() }
            .firstOrNull(::isCoworkOAuthCallback)
            ?.let(::acceptCallback)
    }

    fun installOpenUriHandler() {
        runCatching {
            if (!Desktop.isDesktopSupported()) return

            val desktop = Desktop.getDesktop()
            if (!desktop.isSupported(Desktop.Action.APP_OPEN_URI)) return

            desktop.setOpenURIHandler { event ->
                acceptCallback(event.uri)
            }
        }
    }

    fun acceptCallback(uri: URI): Boolean {
        if (!isCoworkOAuthCallback(uri)) return false

        synchronized(lock) {
            val pending = pendingCallback
            if (pending != null) {
                pendingCallback = null
                pending.complete(uri)
            } else {
                bufferedCallback = uri
            }
        }
        return true
    }

    private fun isCoworkOAuthCallback(uri: URI): Boolean {
        return uri.scheme == AppConfig.DESKTOP_OAUTH_SCHEME &&
            uri.host == AppConfig.DESKTOP_OAUTH_CALLBACK_HOST &&
            uri.path == AppConfig.DESKTOP_OAUTH_CALLBACK_PATH
    }
}
