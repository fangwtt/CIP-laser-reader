package com.dsh.cipreader.ui

import androidx.compose.ui.graphics.Color

/** 设计令牌（DESIGN-UI §1）：冷蓝浅色液态玻璃体系。 */
object Tokens {
    // 背景
    val BgTop = Color(0xFFF6FAFF)
    val BgBottom = Color(0xFFEFF7FF)
    val BgDeep = Color(0xFFE9F3FF)
    val Spot1 = Color(0xFFD6E8FF)
    val Spot2 = Color(0xFFBFD9FF)
    val Spot3 = Color(0xFFCDE4FF)

    // 玻璃
    val GlassFill = Color.White.copy(alpha = 0.55f)
    val GlassFillLight = Color.White.copy(alpha = 0.42f)
    val EdgeBlue = Color(0xFF2F6BB4).copy(alpha = 0.18f)
    val Divider = Color(0xFFE3E9F5)

    // 主色 / 文字 / 状态
    val Accent = Color(0xFF3291FF)
    val AccentDark = Color(0xFF0060DF)
    val AccentSoft = Color(0xFFE8F1FF)
    val TextPrimary = Color(0xFF1D1D1F)
    val TextSecondary = Color(0xFF6E6E73)
    val TextMuted = Color(0xFF8E8E93)
    val Ok = Color(0xFF16A34A)
    val OkSoft = Color(0xFFDCFCE7)
    val Warn = Color(0xFFD97706)
    val WarnSoft = Color(0xFFFEF3C7)
    val Error = Color(0xFFDC2626)
    val ErrorSoft = Color(0xFFFEE2E2)
}
