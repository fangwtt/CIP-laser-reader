package com.dsh.cipreader.core

import kotlinx.coroutines.CoroutineDispatcher

/**
 * 平台挂钩（Android 专属的 Context / prefs / MediaStore 导出等，用 expect/actual 拆分）。
 * 设置存储键对应原 SharedPreferences("cip_reader_settings")。
 */

// ------------------------------------------------------------------ 设置存储

internal expect fun settingsGetString(key: String, default: String?): String?
internal expect fun settingsPutString(key: String, value: String)
internal expect fun settingsGetInt(key: String, default: Int): Int
internal expect fun settingsPutInt(key: String, value: Int)

// ------------------------------------------------------------------ 资源

/** 读取 catalog.json 资产（Android：assets；iOS：Bundle 资源），失败返回 null。 */
internal expect fun readCatalogAsset(): String?

// ------------------------------------------------------------------ io 线程

/** 单线程串行 io dispatcher（对应 Java 版 Executors.newSingleThreadExecutor）。 */
internal expect fun createCipIoDispatcher(): CoroutineDispatcher

internal expect fun closeCipIoDispatcher(dispatcher: CoroutineDispatcher)

// ------------------------------------------------------------------ 锁

/** 跨平台对象锁（Android：synchronized；iOS：NSLock）。 */
internal expect fun <T> cipLock(lock: Any, block: () -> T): T

// ------------------------------------------------------------------ 其他

/** 导出文件名时间戳 "yyyyMMdd_HHmmss"。 */
expect fun fileTimestamp(): String

/** 日志时间戳 "HH:mm:ss"。 */
expect fun logTime(): String

/** 导出文本到 Download/DSH-Go（Android：MediaStore；iOS 未实现，返回 false）。 */
expect fun saveToDownloads(fileName: String, content: String): Boolean
