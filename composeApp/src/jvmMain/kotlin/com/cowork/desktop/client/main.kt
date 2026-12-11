package com.cowork.desktop.client

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowDecoration
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.decompose.extensions.compose.lifecycle.LifecycleController
import com.arkivanov.decompose.extensions.compose.subscribeAsState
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
import com.cowork.desktop.client.navigation.RootComponent
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.ptr.IntByReference
import io.ktor.client.HttpClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.painterResource
import org.koin.core.context.startKoin
import java.awt.Dimension
import java.awt.Frame
import java.io.IOException
import java.nio.file.Path
import javax.swing.JFrame
import javax.swing.SwingUtilities

fun main(args: Array<String>) {
    DesktopInstance.open(Path.of(System.getProperty("user.home"), ".cowork")).use { instance ->
        val isPrimary = instance?.isPrimary != false
        WindowsConsentMailbox.openWindows().use { mailbox ->
            var handledByMailbox = false
            DesktopOAuthCallbackRegistry.acceptLaunchArgs(args) { requestId ->
                val delivery = mailbox?.route(requestId, allowLocal = isPrimary)
                if (delivery == WindowsConsentMailbox.Delivery.Rejected) WindowsConsentMailbox.logRejected()
                handledByMailbox = delivery == WindowsConsentMailbox.Delivery.Forwarded ||
                    delivery == WindowsConsentMailbox.Delivery.Rejected
                handledByMailbox || (isPrimary && DesktopOAuthCallbackRegistry.offerConsent(requestId))
            }
            if (instance?.isPrimary == false) {
                if (!handledByMailbox) instance.requestActivation()
                return
            }
            if (!handledByMailbox) {
                mailbox?.reserveReceiver()
                runDesktopApp(instance, mailbox)
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class) // WindowDecoration.Undecorated(resizerThickness)
private fun runDesktopApp(instance: DesktopInstance?, mailbox: WindowsConsentMailbox?) {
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
        // 전체 화면으로 시작하고, 창 모드로 줄이면 화면 정중앙에 이 크기로 나타난다.
        val windowState = rememberWindowState(
            placement = WindowPlacement.Maximized,
            position = WindowPosition.Aligned(Alignment.Center),
            width = 1600.dp, height = 890.dp,
        )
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
            val showWindow = {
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
            LaunchedEffect(instance, mailbox) {
                while (isActive && (instance != null || mailbox != null)) {
                    val shouldShowWindow = withContext(Dispatchers.IO) {
                        val receivedConsent = mailbox?.receive(DesktopOAuthCallbackRegistry::offerConsent) == true
                        val activationRequested = try {
                            instance?.takeActivationRequest() == true
                        } catch (e: IOException) {
                            false
                        }
                        receivedConsent || activationRequested
                    }
                    if (shouldShowWindow) showWindow()
                    delay(250)
                }
            }

            Column {
                val child = root.childStack.subscribeAsState().value.active.instance
                val main = (child as? RootComponent.Child.Main)?.component
                if (System.getProperty("os.name").startsWith("Windows", ignoreCase = true)) {
                    LaunchedEffect(window, main) {
                        if (main == null) {
                            updateWindowsTaskbarBadge(window, 0)
                        } else {
                            main.state.map { it.taskbarUnreadCount }.distinctUntilChanged().collect {
                                updateWindowsTaskbarBadge(window, it)
                            }
                        }
                    }
                }
                AppTitleBar(main, windowState, isMacOs, closeApp)
                App(root) {
                    OAuthConsentOverlay(root, koin.get<AuthRepository>(), consentApi, showWindow)
                }
            }
        }
    }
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
