package com.dsh.cipreader.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toComposeImageBitmap
import platform.Foundation.NSBundle
import platform.UIKit.UIImage

/**
 * iOS actual：从 App Bundle 加载随包分发的示意图 PNG（iosApp 的 Run Script 阶段
 * 会把 app/src/main/res/drawable-nodpi/*.png 拷贝进 .app）。
 */
private fun bundlePainter(name: String): Painter? {
    val path = NSBundle.mainBundle.pathForResource(name, ofType = "png") ?: return null
    val image = UIImage.imageWithContentsOfFile(path) ?: return null
    val bitmap: ImageBitmap = image.toComposeImageBitmap()
    return BitmapPainter(bitmap.asImageBitmap())
}

@Composable
actual fun laserDiagramPainter(): Painter? = remember { bundlePainter("laser_diagram") }

@Composable
actual fun poleDiagramPainter(): Painter? = remember { bundlePainter("pole_diagram") }
