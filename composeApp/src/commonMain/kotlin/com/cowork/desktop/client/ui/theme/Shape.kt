package com.cowork.desktop.client.ui.theme

import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material3.Shapes
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/**
 * 디자인 시스템의 `pixel-notch`. 네 모서리를 한 칸씩 계단으로 깎는다.
 * 테두리(border)도 이 모양을 따라 그려지므로 웹처럼 바깥 면 · 안쪽 면을 겹칠 필요가 없다.
 */
// Material Shapes가 CornerBasedShape만 받아서 그 위에 만든다. 한국어 UI라 RTL은 따로 뒤집지 않는다.
class PixelNotchShape(
    topStart: CornerSize,
    topEnd: CornerSize,
    bottomEnd: CornerSize,
    bottomStart: CornerSize,
) : CornerBasedShape(topStart, topEnd, bottomEnd, bottomStart) {
    constructor(step: Dp) : this(CornerSize(step), CornerSize(step), CornerSize(step), CornerSize(step))

    override fun copy(topStart: CornerSize, topEnd: CornerSize, bottomEnd: CornerSize, bottomStart: CornerSize) =
        PixelNotchShape(topStart, topEnd, bottomEnd, bottomStart)

    override fun createOutline(
        size: Size,
        topStart: Float,
        topEnd: Float,
        bottomEnd: Float,
        bottomStart: Float,
        layoutDirection: LayoutDirection,
    ): Outline {
        val w = size.width
        val h = size.height
        return Outline.Generic(
            Path().apply {
                moveTo(topStart, 0f)
                lineTo(w - topEnd, 0f); lineTo(w - topEnd, topEnd); lineTo(w, topEnd)
                lineTo(w, h - bottomEnd); lineTo(w - bottomEnd, h - bottomEnd); lineTo(w - bottomEnd, h)
                lineTo(bottomStart, h); lineTo(bottomStart, h - bottomStart); lineTo(0f, h - bottomStart)
                lineTo(0f, topStart); lineTo(topStart, topStart)
                close()
            },
        )
    }
}

// tokens/dimension.json notch: sm 2 · md 3 · lg 4
object CoworkNotch {
    val sm = PixelNotchShape(2.dp)  // 버튼 · 입력창 · 메뉴 · 다이얼로그 · 패널 · 배지
    val md = PixelNotchShape(3.dp)  // 아바타 · 아이콘 타일
    val lg = PixelNotchShape(4.dp)  // 큰 아바타 · 팀 아이콘
}

// 컴포넌트는 radius 대신 2px 계단 하나로 깎는다.
val CoworkShapes = Shapes(
    extraSmall = CoworkNotch.sm,
    small      = CoworkNotch.sm,
    medium     = CoworkNotch.sm,
    large      = CoworkNotch.sm,
    extraLarge = CoworkNotch.lg,
)

// tokens/dimension.json radius. 앱 쪽 예외에만 쓴다.
object CoworkRadius {
    val sm   = 6.dp
    val md   = 10.dp
    val lg   = 16.dp
    val xl   = 24.dp
    val full = 9999.dp
}
