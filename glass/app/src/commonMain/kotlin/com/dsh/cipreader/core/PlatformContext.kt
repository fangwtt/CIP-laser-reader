package com.dsh.cipreader.core

/**
 * 平台上下文（任务要求的 expect object）：
 * - androidMain actual 返回 applicationContext；
 * - iosMain actual 返回 null（iOS 无 Context，设置/资源走 NSUserDefaults/NSBundle）。
 */
expect object PlatformContext {
    fun appContext(): Any?
}
