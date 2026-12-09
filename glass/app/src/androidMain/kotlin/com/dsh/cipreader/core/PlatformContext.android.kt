package com.dsh.cipreader.core

import android.content.Context

/**
 * Android actual：返回 applicationContext。
 * 由 MainActivity.onCreate 调用 [init] 注入（在首次 Compose 组合前完成）。
 */
actual object PlatformContext {

    @Volatile
    private var appContext: Context? = null

    /** MainActivity 启动时注入 applicationContext。 */
    fun init(context: Context) {
        appContext = context.applicationContext
    }

    actual fun appContext(): Any? = appContext
}
