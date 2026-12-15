package com.cowork.desktop.client.feature.update

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import com.cowork.desktop.client.util.AppRelease
import com.cowork.desktop.client.util.fetchLatestRelease
import com.cowork.desktop.client.util.installRelease
import com.cowork.desktop.client.util.installedAppVersion
import com.cowork.desktop.client.util.isNewerVersion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

internal val LocalAppUpdates = staticCompositionLocalOf<AppUpdateState> { error("업데이트 상태가 필요합니다.") }

@Composable
internal fun CheckForAppUpdate(updates: AppUpdateState, isConnected: Boolean) {
    LaunchedEffect(updates, isConnected) {
        if (isConnected && updates.latest == null) updates.check()
    }
}

internal class AppUpdateState(
    private val scope: CoroutineScope,
    val currentVersion: String = installedAppVersion,
    private val lookup: suspend () -> AppRelease = ::fetchLatestRelease,
    private val install: suspend (AppRelease) -> Unit = ::installRelease,
) {
    var latest by mutableStateOf<AppRelease?>(null)
        private set
    val available: AppRelease? get() = latest?.takeIf { isNewerVersion(it.version, currentVersion) }
    var busy by mutableStateOf(false)
        private set
    var failure by mutableStateOf<String?>(null)
        private set

    fun check() = runAction("최신 버전을 확인하지 못했습니다.") { latest = lookup() }

    fun installAvailable() {
        val release = available ?: return
        runAction("업데이트를 시작하지 못했습니다.") { install(release) }
    }

    private fun runAction(errorMessage: String, action: suspend () -> Unit) {
        if (busy) return
        busy = true
        failure = null
        scope.launch {
            try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                failure = errorMessage
            } finally {
                busy = false
            }
        }
    }
}
