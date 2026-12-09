package com.dsh.cipreader.core

/**
 * iOS actual：无 Context，返回 null。
 * 设置/资源/导出分别走 NSUserDefaults / NSBundle / 未实现（见 PlatformHooks.ios.kt）。
 */
actual object PlatformContext {
    actual fun appContext(): Any? = null
}
