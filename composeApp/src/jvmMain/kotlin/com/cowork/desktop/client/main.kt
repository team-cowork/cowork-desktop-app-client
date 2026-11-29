package com.cowork.desktop.client

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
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
import com.cowork.desktop.client.feature.auth.OAuthLauncher
import com.cowork.desktop.client.navigation.DefaultRootComponent
import io.ktor.client.HttpClient
import org.koin.core.context.startKoin
import java.awt.Cursor
import java.awt.Dimension
import java.awt.Frame
import java.awt.MouseInfo
import java.awt.Point
import java.awt.Rectangle
import javax.swing.JFrame
import javax.swing.SwingUtilities

fun main(args: Array<String>) {
    DesktopOAuthCallbackRegistry.acceptLaunchArgs(args)

    val isMacOs = System.getProperty("os.name")
        .lowercase()
        .contains("mac")

    val koin = startKoin {
        modules(commonModule, jvmModule)
    }.koin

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
            koin.get<HttpClient>().close()
            exitApplication()
        }

        Window(
            onCloseRequest = closeApp,
            title = "cowork",
            state = windowState,
            undecorated = !isMacOs,
            icon = windowIcon,
        ) {
            // LocalWindowInfo가 Window 안에서만 제공되므로 여기서 호출
            LifecycleController(lifecycle, windowState)

            LaunchedEffect(Unit) {
                DesktopOAuthCallbackRegistry.installOpenUriHandler()
                window.minimumSize = Dimension(1180, 680)
                if (isMacOs) {
                    (window as? JFrame)?.rootPane?.apply {
                        putClientProperty("apple.awt.fullWindowContent", true)
                        putClientProperty("apple.awt.transparentTitleBar", true)
                        putClientProperty("apple.awt.windowTitleVisible", false)
                    }
                }
            }

            AppWindowChrome(
                isMacOs = isMacOs,
                onClose = closeApp,
            ) {
                App(root)
            }

            // undecorated 창은 OS 가장자리 리사이즈가 없으므로 직접 처리
            if (!isMacOs && windowState.placement == WindowPlacement.Floating) {
                Box(Modifier.fillMaxSize()) {
                    ResizeHandle(window, Alignment.CenterStart, dx = -1, dy = 0, Cursor.W_RESIZE_CURSOR)
                    ResizeHandle(window, Alignment.CenterEnd, dx = 1, dy = 0, Cursor.E_RESIZE_CURSOR)
                    ResizeHandle(window, Alignment.TopCenter, dx = 0, dy = -1, Cursor.N_RESIZE_CURSOR)
                    ResizeHandle(window, Alignment.BottomCenter, dx = 0, dy = 1, Cursor.S_RESIZE_CURSOR)
                    ResizeHandle(window, Alignment.TopStart, dx = -1, dy = -1, Cursor.NW_RESIZE_CURSOR)
                    ResizeHandle(window, Alignment.TopEnd, dx = 1, dy = -1, Cursor.NE_RESIZE_CURSOR)
                    ResizeHandle(window, Alignment.BottomStart, dx = -1, dy = 1, Cursor.SW_RESIZE_CURSOR)
                    ResizeHandle(window, Alignment.BottomEnd, dx = 1, dy = 1, Cursor.SE_RESIZE_CURSOR)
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

// dx/dy: -1 = 왼쪽/위 가장자리, 1 = 오른쪽/아래 가장자리, 0 = 해당 축 고정
@Composable
private fun BoxScope.ResizeHandle(awtWindow: java.awt.Window, alignment: Alignment, dx: Int, dy: Int, cursor: Int) {
    val sizeModifier = when {
        dx != 0 && dy != 0 -> Modifier.size(ResizeBorder * 2)
        dx != 0 -> Modifier.width(ResizeBorder).fillMaxHeight()
        else -> Modifier.height(ResizeBorder).fillMaxWidth()
    }
    Box(
        modifier = Modifier
            .align(alignment)
            .then(sizeModifier)
            .pointerHoverIcon(PointerIcon(Cursor(cursor)))
            .pointerInput(awtWindow, dx, dy) {
                var startPointer = Point()
                var startBounds = Rectangle()
                detectDragGestures(
                    onDragStart = {
                        startPointer = MouseInfo.getPointerInfo().location
                        startBounds = awtWindow.bounds
                    },
                ) { change, _ ->
                    change.consume()
                    // 창이 움직이면 로컬 좌표가 흔들리므로 화면 절대 좌표 기준으로 계산
                    val pointer = MouseInfo.getPointerInfo()?.location ?: return@detectDragGestures
                    val min = awtWindow.minimumSize
                    var x = startBounds.x
                    var y = startBounds.y
                    var w = startBounds.width
                    var h = startBounds.height
                    if (dx != 0) {
                        w = (startBounds.width + dx * (pointer.x - startPointer.x)).coerceAtLeast(min.width)
                        if (dx < 0) x = startBounds.x + startBounds.width - w
                    }
                    if (dy != 0) {
                        h = (startBounds.height + dy * (pointer.y - startPointer.y)).coerceAtLeast(min.height)
                        if (dy < 0) y = startBounds.y + startBounds.height - h
                    }
                    awtWindow.setBounds(x, y, w, h)
                }
            },
    )
}
