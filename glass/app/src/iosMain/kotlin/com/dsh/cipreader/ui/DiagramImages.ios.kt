package com.dsh.cipreader.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toComposeImageBitmap
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.usePinned
import platform.Foundation.NSBundle
import platform.posix.fclose
import platform.posix.fopen
import platform.posix.fread
import platform.posix.fseek
import platform.posix.ftell

/**
 * iOS actual：从 App Bundle 读取随包分发的示意图 PNG，用 Skia 解码成位图。
 * iosApp 的 Run Script 阶段会把 drawable-nodpi 目录的图片拷贝进 .app。
 */
@OptIn(ExperimentalForeignApi::class)
private fun readPng(name: String): ByteArray? {
    val path = NSBundle.mainBundle.pathForResource(name, ofType = "png") ?: return null
    return memScoped {
        val f = fopen(path, "rb") ?: return@memScoped null
        fseek(f, 0, 2)
        val size = ftell(f)
        fseek(f, 0, 0)
        if (size <= 0) {
            fclose(f)
            return@memScoped null
        }
        val buf = ByteArray(size.toInt())
        val n = buf.usePinned { fread(it.addressOf(0), 1u, size.toULong(), f) }
        fclose(f)
        if (n == size.toULong()) buf else null
    }
}

@Composable
actual fun laserDiagramPainter(): Painter? = remember {
    readPng("laser_diagram")?.let { bytes ->
        BitmapPainter(org.jetbrains.skia.Image.makeFromEncoded(bytes).toComposeImageBitmap())
    }
}

@Composable
actual fun poleDiagramPainter(): Painter? = remember {
    readPng("pole_diagram")?.let { bytes ->
        BitmapPainter(org.jetbrains.skia.Image.makeFromEncoded(bytes).toComposeImageBitmap())
    }
}
