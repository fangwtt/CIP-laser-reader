package com.dsh.cipreader

/**
 * 跨平台共享常量与平台开关。
 * useNativeGlass：iOS 用 SwiftUI 原生液态玻璃做根背景（Compose 根背景透明），
 * Android 仍由 Compose 自绘渐变背景。
 */
object Platform {
    const val APP_VERSION = "5.0"
    const val APP_NAME = "CIP激光通讯"
}

/** iOS 上是否由系统原生玻璃承担根背景（androidMain=false，iosMain=true）。 */
expect val useNativeGlass: Boolean
