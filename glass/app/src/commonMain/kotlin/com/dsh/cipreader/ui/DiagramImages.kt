package com.dsh.cipreader.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.painter.Painter

/**
 * 页面示意图（平台差异）：
 * - androidMain：res/drawable 的 PNG（painterResource）；
 * - iosMain：返回 null（图片未随 iOS 包分发，页面自动省略示意图）。
 */
@Composable
expect fun laserDiagramPainter(): Painter?

@Composable
expect fun poleDiagramPainter(): Painter?
