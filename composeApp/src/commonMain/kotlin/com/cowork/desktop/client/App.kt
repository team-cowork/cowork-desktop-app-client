package com.cowork.desktop.client

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.cowork.desktop.client.data.network.ConnectivityMonitor
import com.cowork.desktop.client.feature.reconnect.ReconnectingScreen
import com.cowork.desktop.client.feature.update.AppUpdateNotice
import com.cowork.desktop.client.feature.update.AppUpdateState
import com.cowork.desktop.client.feature.update.LocalAppUpdates
import com.cowork.desktop.client.navigation.RootComponent
import com.cowork.desktop.client.navigation.RootContent
import com.cowork.desktop.client.ui.theme.CoworkTheme
import org.koin.compose.koinInject

@Composable
fun App(root: RootComponent, overlay: @Composable () -> Unit = {}) {
    CoworkTheme {
        val monitor = koinInject<ConnectivityMonitor>()
        val isConnected by monitor.isConnected.collectAsState()
        val retryIn by monitor.retryIn.collectAsState()
        val scope = rememberCoroutineScope()
        val updates = remember(scope) { AppUpdateState(scope) }

        Box(Modifier.fillMaxSize()) {
            AnimatedContent(
                targetState = isConnected,
                transitionSpec = {
                    if (targetState) {
                        fadeIn(tween(400, delayMillis = 200)) togetherWith fadeOut(tween(200))
                    } else {
                        fadeIn(tween(300)) togetherWith fadeOut(tween(200))
                    }
                },
                label = "connectivityTransition",
            ) { connected ->
                if (connected) {
                    CompositionLocalProvider(LocalAppUpdates provides updates) { RootContent(root) }
                } else {
                    ReconnectingScreen(retryIn = retryIn)
                }
            }
            AppUpdateNotice(updates, isConnected, Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = 84.dp))
            overlay()
        }
    }
}
