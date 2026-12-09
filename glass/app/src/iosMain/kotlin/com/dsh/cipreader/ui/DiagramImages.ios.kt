package com.dsh.cipreader.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.painter.Painter

/**
 * iOS actual：示意图 PNG 未随 iOS 包分发，返回 null；
 * 页面（PageLaserParams/PagePole）检测到 null 时自动省略示意图卡片内容。
 */
@Composable
actual fun laserDiagramPainter(): Painter? = null

@Composable
actual fun poleDiagramPainter(): Painter? = null
