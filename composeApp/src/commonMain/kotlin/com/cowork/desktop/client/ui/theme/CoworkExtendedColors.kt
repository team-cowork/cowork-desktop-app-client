package com.cowork.desktop.client.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class CoworkExtendedColors(
    // ── Semantic status ───────────────────────────────────────────────────────
    val success: Color,
    val onSuccess: Color,
    val successContainer: Color,
    val warning: Color,
    val onWarning: Color,
    val warningContainer: Color,

    // ── Interactive ───────────────────────────────────────────────────────────
    val link: Color,

    // ── Surface layers (Discord-style depth) ─────────────────────────────────
    val surfaceDepth0: Color,  // 최하단 (앱 배경)
    val surfaceDepth1: Color,  // 사이드바, 패널
    val surfaceDepth2: Color,  // 카드, 리스트 아이템
    val surfaceDepth3: Color,  // 드롭다운, 호버

    // ── User status ───────────────────────────────────────────────────────────
    val statusOnline: Color,
    val statusDnd: Color,
    val statusIdle: Color,
    val statusOffline: Color,

    // ── Text emphasis ─────────────────────────────────────────────────────────
    val textNormal: Color,
    val textMuted: Color,
    val textSubtle: Color,
)

// cowork-design-system v0.2.0 값. 링크는 파랑 팔레트가 삭제되어 보조색(라벤더)을 쓴다.
// 상태 점 색은 디자인 시스템에 토큰이 없어 success · warning · error · 회색을 쓴다.
private val LightExtendedColors = CoworkExtendedColors(
    success          = CoworkColors.Green500,
    onSuccess        = CoworkColors.White,
    successContainer = CoworkColors.Green50,
    warning          = CoworkColors.Amber500,
    onWarning        = CoworkColors.Ink,
    warningContainer = CoworkColors.Amber50,
    link             = CoworkColors.Bear600,
    surfaceDepth0    = CoworkColors.Neutral50,
    surfaceDepth1    = CoworkColors.White,
    surfaceDepth2    = CoworkColors.Neutral50,
    surfaceDepth3    = CoworkColors.Neutral100,
    statusOnline     = CoworkColors.Green500,
    statusDnd        = CoworkColors.Red700,
    statusIdle       = CoworkColors.Amber500,
    statusOffline    = CoworkColors.Neutral400,
    textNormal       = CoworkColors.Ink,
    textMuted        = CoworkColors.Neutral600,
    textSubtle       = CoworkColors.Neutral500,
)

private val DarkExtendedColors = CoworkExtendedColors(
    success          = CoworkColors.Green400,
    onSuccess        = CoworkColors.Neutral950,
    successContainer = CoworkColors.Green900,
    warning          = CoworkColors.Amber400,
    onWarning        = CoworkColors.Neutral950,
    warningContainer = CoworkColors.Amber900,
    link             = CoworkColors.Bear300,
    surfaceDepth0    = CoworkColors.Neutral900,
    surfaceDepth1    = CoworkColors.Neutral850,
    surfaceDepth2    = CoworkColors.Neutral800,
    surfaceDepth3    = CoworkColors.Neutral750,
    statusOnline     = CoworkColors.Green400,
    statusDnd        = CoworkColors.Red400,
    statusIdle       = CoworkColors.Amber400,
    statusOffline    = CoworkColors.Neutral500,
    textNormal       = CoworkColors.Fog,
    textMuted        = CoworkColors.Neutral300,
    textSubtle       = CoworkColors.Neutral400,
)

val LocalCoworkExtendedColors = staticCompositionLocalOf<CoworkExtendedColors> {
    error("CoworkExtendedColors not provided")
}

@Composable
fun ProvideCoworkExtendedColors(
    darkTheme: Boolean,
    content: @Composable () -> Unit,
) {
    val colors = if (darkTheme) DarkExtendedColors else LightExtendedColors
    CompositionLocalProvider(LocalCoworkExtendedColors provides colors, content = content)
}

val coworkExtendedColors: CoworkExtendedColors
    @Composable get() = LocalCoworkExtendedColors.current
