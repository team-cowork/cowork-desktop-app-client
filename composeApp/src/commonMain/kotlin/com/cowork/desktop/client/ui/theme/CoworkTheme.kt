package com.cowork.desktop.client.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

// cowork-design-system v0.2.0 tokens/semantic.light.json
// tertiary는 디자인 시스템에서 삭제됐다. Material 기본 보라가 새지 않게 secondary와 같은 값을 둔다.
// surfaceTint를 surface와 같은 색으로 두어 tonalElevation이 면을 물들이지 않게 한다. 깊이는 그림자로만 표현한다.
// (Transparent는 안 된다: Material이 알파를 elevation 값으로 덮어써 검정이 섞인다.)
private val CoworkLightColorScheme = lightColorScheme(
    primary                 = CoworkColors.Red500,
    onPrimary               = CoworkColors.White,
    primaryContainer        = CoworkColors.Red50,
    onPrimaryContainer      = CoworkColors.Red700,

    secondary               = CoworkColors.Bear600,
    onSecondary             = CoworkColors.White,
    secondaryContainer      = CoworkColors.Bear50,
    onSecondaryContainer    = CoworkColors.Bear700,

    tertiary                = CoworkColors.Bear600,
    onTertiary              = CoworkColors.White,
    tertiaryContainer       = CoworkColors.Bear50,
    onTertiaryContainer     = CoworkColors.Bear700,

    background              = CoworkColors.Neutral50,
    onBackground            = CoworkColors.Ink,

    surface                 = CoworkColors.White,
    onSurface               = CoworkColors.Ink,
    surfaceVariant          = CoworkColors.Neutral100,
    onSurfaceVariant        = CoworkColors.Neutral600,
    surfaceTint             = CoworkColors.White,
    surfaceContainerLowest  = CoworkColors.White,
    surfaceContainerLow     = CoworkColors.White,
    surfaceContainer        = CoworkColors.Neutral50,
    surfaceContainerHigh    = CoworkColors.Neutral100,
    surfaceContainerHighest = CoworkColors.Neutral100,

    outline                 = CoworkColors.Neutral200,
    outlineVariant          = CoworkColors.Neutral150,

    error                   = CoworkColors.Red700,
    onError                 = CoworkColors.White,
    errorContainer          = CoworkColors.Red50,
    onErrorContainer        = CoworkColors.Red800,

    inverseSurface          = CoworkColors.Neutral900,
    inverseOnSurface        = CoworkColors.Fog,
    inversePrimary          = CoworkColors.Red300,
)

// cowork-design-system v0.2.0 tokens/semantic.dark.json
private val CoworkDarkColorScheme = darkColorScheme(
    primary                 = CoworkColors.Red500,
    onPrimary               = CoworkColors.White,
    primaryContainer        = CoworkColors.Red950,
    onPrimaryContainer      = CoworkColors.Red200,

    secondary               = CoworkColors.Bear300,
    onSecondary             = CoworkColors.Bear950,
    secondaryContainer      = CoworkColors.Bear900,
    onSecondaryContainer    = CoworkColors.Bear200,

    tertiary                = CoworkColors.Bear300,
    onTertiary              = CoworkColors.Bear950,
    tertiaryContainer       = CoworkColors.Bear900,
    onTertiaryContainer     = CoworkColors.Bear200,

    background              = CoworkColors.Neutral900,
    onBackground            = CoworkColors.Fog,

    surface                 = CoworkColors.Neutral800,
    onSurface               = CoworkColors.Fog,
    surfaceVariant          = CoworkColors.Neutral750,
    onSurfaceVariant        = CoworkColors.Neutral300,
    surfaceTint             = CoworkColors.Neutral800,
    surfaceContainerLowest  = CoworkColors.Neutral900,
    surfaceContainerLow     = CoworkColors.Neutral800,
    surfaceContainer        = CoworkColors.Neutral850,
    surfaceContainerHigh    = CoworkColors.Neutral750,
    surfaceContainerHighest = CoworkColors.Neutral750,

    outline                 = CoworkColors.Neutral700,
    outlineVariant          = CoworkColors.Neutral750,

    error                   = CoworkColors.Red400,
    onError                 = CoworkColors.Neutral950,
    errorContainer          = CoworkColors.Red950,
    onErrorContainer        = CoworkColors.Red200,

    inverseSurface          = CoworkColors.Fog,
    inverseOnSurface        = CoworkColors.Neutral900,
    inversePrimary          = CoworkColors.Red600,
)

@Composable
fun CoworkTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    ProvideCoworkExtendedColors(darkTheme = darkTheme) {
        MaterialTheme(
            colorScheme = if (darkTheme) CoworkDarkColorScheme else CoworkLightColorScheme,
            typography  = coworkTypography(),
            shapes      = CoworkShapes,
            content     = content,
        )
    }
}
