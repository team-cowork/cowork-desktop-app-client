package com.cowork.desktop.client

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowDecoration
import androidx.compose.ui.window.WindowScope
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.cowork.desktop.client.Res
import com.cowork.desktop.client.icon_macos
import com.cowork.desktop.client.icon_windows
import org.jetbrains.compose.resources.painterResource
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.decompose.extensions.compose.lifecycle.LifecycleController
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.cowork.desktop.client.data.local.LayoutPreferenceStorage
import com.cowork.desktop.client.data.network.ConnectivityMonitor
import com.cowork.desktop.client.data.remote.ChatSocket
import com.cowork.desktop.client.data.remote.OAuthConsentApi
import com.cowork.desktop.client.data.repository.AuthRepository
import com.cowork.desktop.client.data.repository.ChannelRepository
import com.cowork.desktop.client.data.repository.ChatRepository
import com.cowork.desktop.client.data.repository.MeetingNoteRepository
import com.cowork.desktop.client.data.repository.PreferenceRepository
import com.cowork.desktop.client.data.repository.ProjectRepository
import com.cowork.desktop.client.data.repository.TeamRepository
import com.cowork.desktop.client.data.repository.ThreadRepository
import com.cowork.desktop.client.data.repository.UserRepository
import com.cowork.desktop.client.data.repository.WebhookRepository
import com.cowork.desktop.client.di.commonModule
import com.cowork.desktop.client.di.jvmModule
import com.cowork.desktop.client.feature.auth.DesktopOAuthCallbackRegistry
import com.cowork.desktop.client.feature.auth.OAuthConsentOverlay
import com.cowork.desktop.client.feature.auth.OAuthLauncher
import com.cowork.desktop.client.feature.auth.WindowsConsentMailbox
import com.cowork.desktop.client.feature.auth.WindowsCoworkProtocol
import com.cowork.desktop.client.navigation.DefaultRootComponent
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.ptr.IntByReference
import io.ktor.client.HttpClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import org.koin.core.context.startKoin
import java.awt.Dimension
import java.awt.Frame
import javax.swing.JFrame
import javax.swing.SwingUtilities

fun main(args: Array<String>) {
    WindowsConsentMailbox.openWindows().use { mailbox ->
        var handledByMailbox = false
        DesktopOAuthCallbackRegistry.acceptLaunchArgs(args) { requestId ->
            val delivery = mailbox?.route(requestId)
            if (delivery == WindowsConsentMailbox.Delivery.Rejected) WindowsConsentMailbox.logRejected()
            handledByMailbox = delivery == WindowsConsentMailbox.Delivery.Forwarded ||
                delivery == WindowsConsentMailbox.Delivery.Rejected
            handledByMailbox || DesktopOAuthCallbackRegistry.offerConsent(requestId)
        }
        if (!handledByMailbox) {
            mailbox?.reserveReceiver()
            runDesktopApp(mailbox)
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class) // WindowDecoration.Undecorated(resizerThickness)
private fun runDesktopApp(mailbox: WindowsConsentMailbox?) {
    val isMacOs = System.getProperty("os.name")
        .lowercase()
        .contains("mac")

    val koin = startKoin {
        modules(commonModule, jvmModule)
    }.koin
    val consentApi = OAuthConsentApi(koin.get<HttpClient>())

    val lifecycle = LifecycleRegistry()
    lateinit var root: DefaultRootComponent
    SwingUtilities.invokeAndWait {
        root = DefaultRootComponent(
            componentContext = DefaultComponentContext(lifecycle),
            storeFactory = DefaultStoreFactory(),
            authRepository = koin.get<AuthRepository>(),
            teamRepository = koin.get<TeamRepository>(),
            channelRepository = koin.get<ChannelRepository>(),
            chatRepository = koin.get<ChatRepository>(),
            preferenceRepository = koin.get<PreferenceRepository>(),
            userRepository = koin.get<UserRepository>(),
            projectRepository = koin.get<ProjectRepository>(),
            threadRepository = koin.get<ThreadRepository>(),
            webhookRepository = koin.get<WebhookRepository>(),
            meetingNoteRepository = koin.get<MeetingNoteRepository>(),
            chatSocket = koin.get<ChatSocket>(),
            layoutPreferenceStorage = koin.get<LayoutPreferenceStorage>(),
            oAuthLauncher = koin.get<OAuthLauncher>(),
        )
    }

    application {
        val windowState = rememberWindowState(width = 1280.dp, height = 800.dp)
        val windowIcon = if (isMacOs) painterResource(Res.drawable.icon_macos)
                         else painterResource(Res.drawable.icon_windows)

        // doOnDestroy(소켓 해제·scope 취소)가 실행되도록 lifecycle을 먼저 파괴한 뒤 종료
        val closeApp = {
            lifecycle.destroy()
            koin.get<ConnectivityMonitor>().close()
            consentApi.close()
            koin.get<HttpClient>().close()
            exitApplication()
        }

        Window(
            onCloseRequest = closeApp,
            title = "cowork",
            state = windowState,
            // Windows/Linux는 자체 타이틀바를 쓰고, 가장자리 리사이즈는 Compose 내장 핸들에 맡긴다.
            decoration = if (isMacOs) WindowDecoration.SystemDefault else WindowDecoration.Undecorated(resizerThickness = ResizeBorder),
            icon = windowIcon,
        ) {
            // LocalWindowInfo가 Window 안에서만 제공되므로 여기서 호출
            LifecycleController(lifecycle, windowState)
            val showConsentWindow = {
                window.extendedState = window.extendedState and Frame.ICONIFIED.inv()
                window.toFront()
            }

            LaunchedEffect(Unit) {
                DesktopOAuthCallbackRegistry.installOpenUriHandler()
                window.minimumSize = Dimension(1180, 680)
                if (!isMacOs) roundWindowCorners(window.windowHandle)
                if (isMacOs) {
                    (window as? JFrame)?.rootPane?.apply {
                        putClientProperty("apple.awt.fullWindowContent", true)
                        putClientProperty("apple.awt.transparentTitleBar", true)
                        putClientProperty("apple.awt.windowTitleVisible", false)
                    }
                }
            }
            LaunchedEffect(Unit) {
                withContext(Dispatchers.IO) { WindowsCoworkProtocol.register() }
            }
            LaunchedEffect(mailbox) {
                if (mailbox != null) {
                    while (isActive) {
                        val received = withContext(Dispatchers.IO) {
                            mailbox.receive(DesktopOAuthCallbackRegistry::offerConsent)
                        }
                        if (received) showConsentWindow()
                        delay(250)
                    }
                }
            }

            AppWindowChrome(
                isMacOs = isMacOs,
                onClose = closeApp,
            ) {
                App(root) {
                    OAuthConsentOverlay(root, koin.get<AuthRepository>(), consentApi, showConsentWindow)
                }
            }
        }
    }
}

@Composable
private fun WindowScope.AppWindowChrome(
    isMacOs: Boolean,
    onClose: () -> Unit,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF1E1F22)),
    ) {
        AppTitleBar(
            isMacOs = isMacOs,
            onClose = onClose,
        )

        Box(modifier = Modifier.weight(1f)) {
            content()
        }
    }
}

@Composable
private fun WindowScope.AppTitleBar(
    isMacOs: Boolean,
    onClose: () -> Unit,
) {
    val titleBarHeight = if (isMacOs) 26.dp else 32.dp

    Column {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(titleBarHeight)
                .background(Color(0xE61E1F22)),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = if (isMacOs) 84.dp else 0.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 버튼과 겹치지 않게 남은 영역만 드래그 대상으로 지정
                WindowDraggableArea(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .pointerInput(isMacOs) {
                            detectTapGestures(onDoubleTap = { if (!isMacOs) toggleMaximized() })
                        },
                ) {
                    Box(Modifier.fillMaxSize())
                }
                if (!isMacOs) {
                    WindowControlButton(
                        label = "−",
                        height = titleBarHeight,
                    ) {
                        (window as? Frame)?.extendedState = Frame.ICONIFIED
                    }
                    WindowControlButton(
                        label = "□",
                        height = titleBarHeight,
                        onClick = { toggleMaximized() },
                    )
                    WindowControlButton(
                        label = "×",
                        height = titleBarHeight,
                        background = Color(0xFFED4245),
                        onClick = onClose,
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Color.White.copy(alpha = 0.08f)),
        )
    }
}

@Composable
private fun WindowControlButton(
    label: String,
    height: androidx.compose.ui.unit.Dp,
    background: Color = Color.Transparent,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(width = 46.dp, height = height)
            .background(background)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = Color(0xFFE3E5E8),
        )
    }
}

private fun WindowScope.toggleMaximized() {
    val frame = window as? Frame ?: return
    val isMaximized = frame.extendedState and Frame.MAXIMIZED_BOTH == Frame.MAXIMIZED_BOTH
    frame.extendedState = if (isMaximized) Frame.NORMAL else Frame.MAXIMIZED_BOTH
}

private val ResizeBorder = 5.dp

private interface Dwmapi : Library {
    fun DwmSetWindowAttribute(hwnd: Pointer, attribute: Int, value: IntByReference, size: Int): Int
}

// 자체 타이틀바를 쓰는 창은 Windows 11이 모서리를 둥글게 그리지 않으므로 직접 요청한다.
// 이 속성이 없는 Windows 10과 다른 운영체제에서는 아무것도 바뀌지 않는다.
private fun roundWindowCorners(windowHandle: Long) {
    if (!System.getProperty("os.name").startsWith("Windows", ignoreCase = true) || windowHandle == 0L) return
    runCatching {
        val dwmWindowCornerPreference = 33
        val dwmCornerRound = 2
        Native.load("dwmapi", Dwmapi::class.java)
            .DwmSetWindowAttribute(Pointer(windowHandle), dwmWindowCornerPreference, IntByReference(dwmCornerRound), Int.SIZE_BYTES)
    }
}
