package com.dsh.cipreader.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** 手绘 5 个底部页签图标（避免额外依赖）。 */
object AppIcons {

    val Home: ImageVector by lazy {
        fillIcon("Home") {
            moveTo(12f, 5.2f)
            lineTo(20.2f, 12.2f)
            curveTo(20.6f, 12.6f, 20.9f, 13f, 20.9f, 13.5f)
            verticalLineTo(19.5f)
            curveTo(20.9f, 20.6f, 20f, 21.5f, 18.9f, 21.5f)
            horizontalLineTo(15.4f)
            verticalLineTo(16.2f)
            curveTo(15.4f, 15.5f, 14.8f, 14.9f, 14.1f, 14.9f)
            horizontalLineTo(9.9f)
            curveTo(9.2f, 14.9f, 8.6f, 15.5f, 8.6f, 16.2f)
            verticalLineTo(21.5f)
            horizontalLineTo(5.1f)
            curveTo(4f, 21.5f, 3.1f, 20.6f, 3.1f, 19.5f)
            verticalLineTo(13.5f)
            curveTo(3.1f, 13f, 3.4f, 12.6f, 3.8f, 12.2f)
            lineTo(12f, 5.2f)
            close()
        }
    }

    val Laser: ImageVector by lazy {
        strokeIcon("Laser") {
            // 三条参数滑杆 + 旋钮
            moveTo(5f, 7.6f); lineTo(19f, 7.6f)
            moveTo(5f, 12f); lineTo(19f, 12f)
            moveTo(5f, 16.4f); lineTo(19f, 16.4f)
            circle(9.5f, 7.6f, 1.9f)
            circle(14.5f, 12f, 1.9f)
            circle(10.5f, 16.4f, 1.9f)
        }
    }

    val Pole: ImageVector by lazy {
        strokeIcon("Pole") {
            // 两段式梯形示意（闭合轮廓）
            moveTo(4f, 19f)
            lineTo(20f, 19f)
            lineTo(17.5f, 12f)
            lineTo(11f, 12f)
            lineTo(9f, 6f)
            lineTo(6.5f, 6f)
            lineTo(4f, 19f)
            close()
            // 中缝
            moveTo(11f, 12f); lineTo(17.5f, 12f)
        }
    }

    val Recipe: ImageVector by lazy {
        strokeIcon("Recipe") {
            // 文档轮廓 + 列表行
            moveTo(7f, 3.5f)
            horizontalLineTo(14f)
            lineTo(19f, 8.5f)
            verticalLineTo(19.5f)
            curveTo(19f, 20.6f, 18.1f, 21.5f, 17f, 21.5f)
            horizontalLineTo(7f)
            curveTo(5.9f, 21.5f, 5f, 20.6f, 5f, 19.5f)
            verticalLineTo(5.5f)
            curveTo(5f, 4.4f, 5.9f, 3.5f, 7f, 3.5f)
            close()
            moveTo(14f, 3.5f); lineTo(14f, 8.5f); lineTo(19f, 8.5f)
            moveTo(8.5f, 11f); lineTo(15.5f, 11f)
            moveTo(8.5f, 14.5f); lineTo(15.5f, 14.5f)
            moveTo(8.5f, 18f); lineTo(13f, 18f)
        }
    }

    val Settings: ImageVector by lazy {
        strokeIcon("Settings") {
            // 齿轮：外圆 + 8 根轮辐 + 中心孔
            circle(12f, 12f, 7.6f)
            val angles = listOf(0, 45, 90, 135, 180, 225, 270, 315)
            for (a in angles) {
                val rad = a * PI / 180.0
                val cos = cos(rad).toFloat()
                val sin = sin(rad).toFloat()
                moveTo(12f + cos * 8.9f, 12f + sin * 8.9f)
                lineTo(12f + cos * 11.2f, 12f + sin * 11.2f)
            }
            circle(12f, 12f, 3.2f)
        }
    }

    private fun baseIcon(name: String): ImageVector.Builder {
        return ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        )
    }

    private fun fillIcon(name: String, block: PathBuilder.() -> Unit): ImageVector {
        return baseIcon(name).apply {
            path(
                fill = SolidColor(Color.Black),
                pathFillType = PathFillType.NonZero
            ) { block() }
        }.build()
    }

    private fun strokeIcon(name: String, block: PathBuilder.() -> Unit): ImageVector {
        return baseIcon(name).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.7f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) { block() }
        }.build()
    }

    private fun PathBuilder.circle(cx: Float, cy: Float, r: Float) {
        moveTo(cx + r, cy)
        arcTo(r, r, 0f, false, false, cx - r, cy)
        arcTo(r, r, 0f, false, false, cx + r, cy)
        close()
    }
}
