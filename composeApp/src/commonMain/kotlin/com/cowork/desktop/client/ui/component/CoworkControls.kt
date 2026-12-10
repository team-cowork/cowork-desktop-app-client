package com.cowork.desktop.client.ui.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonElevation
import androidx.compose.material3.IconButtonColors
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.cowork.desktop.client.ui.theme.CoworkNotch

// Material 버튼 · 아이콘 버튼의 기본 모양은 알약(CornerFull)이라 테마 Shapes를 바꿔도 남는다.
// 같은 이름과 인자로 감싸서 import만 바꾸면 디자인 시스템의 2px 계단 모서리가 들어가게 한다.

/** 채움 버튼 아래 키캡 띠. 누르면 1px 내려가고 띠가 얇아진다 (디자인 시스템 PIXEL_FILL). */
@Composable
internal fun Modifier.keycap(shape: Shape, enabled: Boolean, interactionSource: MutableInteractionSource): Modifier {
    if (!enabled) return this
    val pressed by interactionSource.collectIsPressedAsState()
    return graphicsLayer { translationY = if (pressed) 1.dp.toPx() else 0f }
        .drawWithContent {
            drawContent()
            val band = (if (pressed) 1.dp else 3.dp).toPx()
            val outline = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithContent)) }
            clipPath(outline) {
                drawRect(Color.Black.copy(alpha = 0.18f), topLeft = androidx.compose.ui.geometry.Offset(0f, size.height - band))
            }
        }
}

// 데스크톱이라 48dp 터치 영역을 따로 두지 않는다. 바깥 Modifier가 보이는 버튼 크기와 같아야 키캡 띠가 맞는다.
@Composable
private fun NoTouchPadding(content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified, content = content)

@Composable
fun Button(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = MaterialTheme.shapes.small,
    colors: ButtonColors = ButtonDefaults.buttonColors(
        disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
        disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
    ),
    elevation: ButtonElevation? = null,
    border: BorderStroke? = null,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable RowScope.() -> Unit,
) = NoTouchPadding {
    val source = interactionSource ?: remember { MutableInteractionSource() }
    androidx.compose.material3.Button(
        onClick, modifier.keycap(shape, enabled, source), enabled, shape, colors, elevation, border, contentPadding, source, content,
    )
}

@Composable
fun OutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = MaterialTheme.shapes.small,
    colors: ButtonColors = ButtonDefaults.outlinedButtonColors(),
    elevation: ButtonElevation? = null,
    border: BorderStroke? = ButtonDefaults.outlinedButtonBorder(enabled),
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable RowScope.() -> Unit,
) = NoTouchPadding {
    androidx.compose.material3.OutlinedButton(
        onClick, modifier, enabled, shape, colors, elevation, border, contentPadding, interactionSource, content,
    )
}

@Composable
fun TextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = MaterialTheme.shapes.small,
    // 빨강은 주요 버튼 하나에만 쓰므로 글자 버튼은 중립색이다
    colors: ButtonColors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
    elevation: ButtonElevation? = null,
    border: BorderStroke? = null,
    contentPadding: PaddingValues = ButtonDefaults.TextButtonContentPadding,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable RowScope.() -> Unit,
) = NoTouchPadding {
    androidx.compose.material3.TextButton(
        onClick, modifier, enabled, shape, colors, elevation, border, contentPadding, interactionSource, content,
    )
}

@Composable
fun IconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: IconButtonColors = IconButtonDefaults.iconButtonColors(),
    interactionSource: MutableInteractionSource? = null,
    shape: Shape = MaterialTheme.shapes.small,
    content: @Composable () -> Unit,
) = androidx.compose.material3.IconButton(onClick, modifier, enabled, colors, interactionSource, shape, content)

/** 디자인 시스템 Switch: 켜짐은 빨강이 아니라 라벤더(secondary). */
@Composable
fun Switch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    thumbContent: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    colors: SwitchColors = SwitchDefaults.colors(
        checkedTrackColor = MaterialTheme.colorScheme.secondary,
        checkedThumbColor = MaterialTheme.colorScheme.onSecondary,
        checkedIconColor = MaterialTheme.colorScheme.secondary,
    ),
    interactionSource: MutableInteractionSource? = null,
) = androidx.compose.material3.Switch(checked, onCheckedChange, modifier, thumbContent, enabled, colors, interactionSource)

/** 디자인 시스템 Counter: 안 읽은 수 · 알림 수. 높이 18, 최소 폭 20, 99를 넘으면 99+. */
@Composable
fun CoworkCounter(count: Int, modifier: Modifier = Modifier) {
    Box(
        modifier.height(18.dp).widthIn(min = 20.dp)
            .background(MaterialTheme.colorScheme.primary, CoworkNotch.sm)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            if (count > 99) "99+" else count.toString(),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onPrimary,
        )
    }
}
