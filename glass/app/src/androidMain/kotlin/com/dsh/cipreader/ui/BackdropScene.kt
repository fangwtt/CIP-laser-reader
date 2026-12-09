package com.dsh.cipreader.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.kashif_e.backdrop.Backdrop
import com.kashif_e.backdrop.backdrops.CanvasBackdrop

/**
 * 根背景：竖屏 #F6FAFF → #EFF7FF 线性渐变 + 三个冷蓝径向光斑（禁止紫/粉/霓虹）。
 */
@Composable
fun rememberCipBackdrop(): Backdrop {
    return remember {
        CanvasBackdrop {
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
