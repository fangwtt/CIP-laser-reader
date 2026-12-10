package com.dsh.cipreader.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.dsh.cipreader.useNativeGlass
import com.kashif_e.backdrop.Backdrop
import com.kashif_e.backdrop.backdrops.CanvasBackdrop

/**
 * 根背景：
 * - Android：竖屏 #F6FAFF → #EFF7FF 线性渐变 + 三个冷蓝径向光斑（禁止紫/粉/霓虹）。
 * - iOS（useNativeGlass=true）：不画底色渐变，只铺极淡白雾，
 *   让 SwiftUI 底层的系统液态玻璃（iOS 26+/27 .glassEffect）透出；
 *   玻璃卡片照常由 backdrop 采样本层（近白色）折射，视觉不受影响。
 */
@Composable
fun rememberCipBackdrop(): Backdrop {
    return remember {
        CanvasBackdrop {
            if (useNativeGlass) {
                drawRect(Color.White.copy(alpha = 0.08f))
            } else {
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(Tokens.BgTop, Tokens.BgBottom)
                    )
                )
                val w = size.width
                val h = size.height
                fun spot(color: Color, alpha: Float, center: Offset, radiusDp: Float) {
                    val radius = radiusDp.dp.toPx()
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(color.copy(alpha = alpha), Color.Transparent),
                            center = center,
                            radius = radius
                        ),
                        radius = radius,
                        center = center
                    )
                }
                spot(Tokens.Spot1, 0.45f, Offset(w * 0.08f, h * 0.04f), 220f)
                spot(Tokens.Spot2, 0.35f, Offset(w * 0.95f, h * 0.30f), 280f)
                spot(Tokens.Spot3, 0.50f, Offset(w * 0.30f, h * 0.92f), 200f)
            }
        }
    }
}
