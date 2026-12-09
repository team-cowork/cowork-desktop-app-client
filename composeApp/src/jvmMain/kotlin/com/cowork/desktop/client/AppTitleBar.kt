package com.cowork.desktop.client

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CropSquare
import androidx.compose.material.icons.rounded.FilterNone
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowScope
import androidx.compose.ui.window.WindowState
import com.cowork.desktop.client.domain.model.AppTheme
import com.cowork.desktop.client.feature.main.component.MainComponent
import com.cowork.desktop.client.feature.main.ui.rememberRemoteImageBitmap
import com.cowork.desktop.client.ui.theme.CoworkTheme
import io.ktor.client.HttpClient
import org.jetbrains.compose.resources.painterResource
import org.koin.compose.koinInject

@Composable
internal fun WindowScope.AppTitleBar(
    main: MainComponent?,
    windowState: WindowState,
    isMacOs: Boolean,
    onClose: () -> Unit,
) {
    val state = main?.state?.collectAsState()?.value
    val team = state?.selectedTeam
    val maximized = windowState.placement == WindowPlacement.Maximized
    val toggleMaximized = {
        windowState.placement = if (maximized) WindowPlacement.Floating else WindowPlacement.Maximized
    }

    CoworkTheme(darkTheme = state?.let { it.accountTheme == AppTheme.Dark } ?: isSystemInDarkTheme()) {
        Box(
            Modifier.fillMaxWidth().height(32.dp).background(MaterialTheme.colorScheme.background),
        ) {
            WindowDraggableArea(
                Modifier.fillMaxSize().then(
                    if (isMacOs) Modifier else Modifier.pointerInput(maximized) {
                        detectTapGestures(onDoubleTap = { toggleMaximized() })
                    },
                ),
            ) {
                Row(
                    Modifier.fillMaxSize().padding(horizontal = 152.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val icon = team?.iconUrl?.let { rememberRemoteImageBitmap(it, koinInject<HttpClient>()) }
                    if (icon != null) {
                        Image(icon, null, Modifier.size(16.dp).clip(CircleShape), contentScale = ContentScale.Crop)
                    } else {
                        Icon(painterResource(Res.drawable.logo_cowork), null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                    }
                    Text(
                        team?.name ?: if (state == null) "Cowork" else "다이렉트 메시지",
                        color = MaterialTheme.colorScheme.onBackground,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (main != null && state != null) {
                Row(Modifier.align(Alignment.CenterStart).padding(start = if (isMacOs) 80.dp else 4.dp)) {
                    TitleBarButton(Icons.AutoMirrored.Rounded.ArrowBack, "뒤로", enabled = state.canGoBack, onClick = main::onGoBack)
                    TitleBarButton(Icons.AutoMirrored.Rounded.ArrowForward, "앞으로", enabled = state.canGoForward, onClick = main::onGoForward)
                }
            }
            if (!isMacOs) {
                Row(Modifier.align(Alignment.CenterEnd)) {
                    TitleBarButton(Icons.Rounded.Remove, "최소화", width = 38.dp) { windowState.isMinimized = true }
                    TitleBarButton(
                        if (maximized) Icons.Rounded.FilterNone else Icons.Rounded.CropSquare,
                        if (maximized) "이전 크기로 복원" else "최대화",
                        width = 38.dp,
                        onClick = toggleMaximized,
                    )
                    TitleBarButton(Icons.Rounded.Close, "닫기", width = 38.dp, closeButton = true, onClick = onClose)
                }
            }
            HorizontalDivider(Modifier.align(Alignment.BottomCenter), color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

@Composable
private fun TitleBarButton(
    image: ImageVector,
    label: String,
    width: Dp = 28.dp,
    enabled: Boolean = true,
    closeButton: Boolean = false,
    onClick: () -> Unit,
) {
    val interactions = remember { MutableInteractionSource() }
    val hovered by interactions.collectIsHoveredAsState()
    val focused by interactions.collectIsFocusedAsState()
    val colors = MaterialTheme.colorScheme
    val background = when {
        hovered && closeButton -> colors.error
        hovered || focused -> colors.surfaceVariant
        else -> Color.Transparent
    }
    Box(
        Modifier.size(width, 32.dp)
            .background(background)
            .clickable(interactions, indication = null, enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            image, label, Modifier.size(16.dp),
            tint = when {
                !enabled -> colors.onSurface.copy(alpha = 0.3f)
                hovered && closeButton -> colors.onError
                else -> colors.onSurfaceVariant
            },
        )
    }
}
