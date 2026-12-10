package com.cowork.desktop.client.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.cowork.desktop.client.Res
import com.cowork.desktop.client.pretendard_bold
import com.cowork.desktop.client.pretendard_extrabold
import com.cowork.desktop.client.pretendard_medium
import com.cowork.desktop.client.pretendard_regular
import com.cowork.desktop.client.pretendard_semibold
import org.jetbrains.compose.resources.Font

@Composable
private fun pretendard() = FontFamily(
    Font(Res.font.pretendard_regular, FontWeight.Normal),
    Font(Res.font.pretendard_medium, FontWeight.Medium),
    Font(Res.font.pretendard_semibold, FontWeight.SemiBold),
    Font(Res.font.pretendard_bold, FontWeight.Bold),
    Font(Res.font.pretendard_extrabold, FontWeight.ExtraBold),
)

private fun style(size: Int, line: Int, weight: FontWeight, family: FontFamily, tracking: Double = 0.0) = TextStyle(
    fontFamily = family,
    fontSize = size.sp,
    lineHeight = line.sp,
    fontWeight = weight,
    letterSpacing = tracking.em,
)

/**
 * cowork-design-system v0.2.0 tokens/typography.json을 Material 슬롯에 맞춘 것.
 * 디자인 시스템은 12px보다 작은 글자를 쓰지 않는다.
 */
@Composable
fun coworkTypography(): Typography {
    val f = pretendard()
    return Typography(
        displayLarge   = style(30, 41, FontWeight.ExtraBold, f, -0.02), // display-large
        displayMedium  = style(28, 38, FontWeight.ExtraBold, f, -0.02), // display-medium
        displaySmall   = style(26, 35, FontWeight.ExtraBold, f, -0.02), // display-small
        headlineLarge  = style(24, 32, FontWeight.Bold, f, -0.01),      // title-large
        headlineMedium = style(22, 30, FontWeight.Bold, f, -0.01),      // title-medium
        headlineSmall  = style(20, 27, FontWeight.Bold, f, -0.01),      // title-small
        titleLarge     = style(20, 27, FontWeight.Bold, f, -0.01),      // title-small (다이얼로그 제목)
        titleMedium    = style(15, 19, FontWeight.SemiBold, f),         // label-small
        titleSmall     = style(13, 16, FontWeight.SemiBold, f),         // label-x-small
        bodyLarge      = style(15, 20, FontWeight.Normal, f),           // subtext-large (입력창 · 기본 Text)
        bodyMedium     = style(15, 20, FontWeight.Normal, f),           // subtext-large (메시지 · 목록)
        bodySmall      = style(13, 18, FontWeight.Normal, f),           // subtext-medium
        labelLarge     = style(15, 19, FontWeight.SemiBold, f),         // label-small (버튼)
        labelMedium    = style(13, 16, FontWeight.SemiBold, f),         // label-x-small
        labelSmall     = style(12, 16, FontWeight.SemiBold, f),         // subtext-small + semibold
    )
}
