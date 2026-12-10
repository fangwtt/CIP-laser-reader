package com.dsh.cipreader

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeUIViewController
import com.dsh.cipreader.ui.CipApp
import platform.UIKit.UIViewController

/**
 * iOS 入口：SwiftUI 壳（iosApp/ContentView.swift）通过 UIViewControllerRepresentable
 * 挂载本控制器；共享 UI 与 Android 完全一致（CipApp + 五页面 + 玻璃底栏）。
 * 会话/网络/设置全部走 commonMain 的 Kotlin 实现（core 包），
 * PlatformContext 的 iosMain actual 返回 null（设置存 NSUserDefaults）。
 *
 * opaque = false：让 Skia 画布在未绘制处透明，
 * 露出 SwiftUI ZStack 底层的原生液态玻璃（iOS 26+/27 .glassEffect）。
 * CipApp 根背景见 BackdropScene（useNativeGlass=true 时只画极淡白雾）。
 */
@OptIn(ExperimentalComposeUiApi::class)
fun MainViewController(): UIViewController = ComposeUIViewController(
    configure = {
        opaque = false
    }
) {
    CipApp()
}
