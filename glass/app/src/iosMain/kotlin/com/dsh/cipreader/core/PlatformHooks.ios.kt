package com.dsh.cipreader.core

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.readBytes
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.CloseableCoroutineDispatcher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ObsoleteCoroutinesApi
import kotlinx.coroutines.newSingleThreadContext
import platform.Foundation.NSBundle
import platform.Foundation.NSData
import platform.Foundation.NSDate
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSNumber
import platform.Foundation.NSRecursiveLock
import platform.Foundation.NSURL
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSUserDefaults
import platform.posix.fclose
import platform.posix.fopen
import platform.posix.fread
import platform.posix.fwrite
import platform.posix.fseek
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication
import platform.posix.ftell

/**
 * iOS actual 挂钩：
 * - 设置存 NSUserDefaults（键名与 Android SharedPreferences 一致）；
 * - catalog.json 从 Bundle 资源读取（Xcode 工程需把 glass/app/src/main/assets/catalog.json
 *   加入 Bundle Resources，见 iosApp 工程说明）；
 * - io dispatcher 用 kotlinx-coroutines 原生单线程 context；
 * - 锁用 NSRecursiveLock；日志/文件名时间戳用 NSDateFormatter；
 * - MediaStore 导出在 iOS 未实现（返回 false，UI 提示「导出失败」）。
 */

private fun defaults(): NSUserDefaults = NSUserDefaults.standardUserDefaults

internal actual fun settingsGetString(key: String, default: String?): String? =
    defaults().stringForKey(key) ?: default

internal actual fun settingsPutString(key: String, value: String) {
    defaults().setObject(value, forKey = key)
}

internal actual fun settingsGetInt(key: String, default: Int): Int {
    val o = defaults().objectForKey(key)
    return if (o is NSNumber) o.intValue else default
}

internal actual fun settingsPutInt(key: String, value: Int) {
    defaults().setInteger(value.toLong(), forKey = key)
}

@OptIn(ExperimentalForeignApi::class)
private fun NSData.toByteArray(): ByteArray {
    val size = length.toInt()
    if (size <= 0) return ByteArray(0)
    val ptr = bytes ?: return ByteArray(0)
    return ptr.readBytes(size)
}

/** catalog.json 需作为 Bundle 资源打进 App（文件名 catalog.json），用 POSIX 读取。 */
@OptIn(ExperimentalForeignApi::class)
internal actual fun readCatalogAsset(): String? {
    val path = NSBundle.mainBundle.pathForResource("catalog", ofType = "json") ?: return null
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
        val read = buf.usePinned { fread(it.addressOf(0), 1u, size.toULong(), f) }
        fclose(f)
        if (read == size.toULong()) buf.decodeToString() else null
    }
}

@OptIn(ObsoleteCoroutinesApi::class)
internal actual fun createCipIoDispatcher(): CoroutineDispatcher =
    newSingleThreadContext("cip-io")

internal actual fun closeCipIoDispatcher(dispatcher: CoroutineDispatcher) {
    (dispatcher as? CloseableCoroutineDispatcher)?.close()
}

/** iOS actual：全局递归锁（临界区只有短小的 map 操作，全局串行无副作用）。 */
private val sharedLock = NSRecursiveLock()

internal actual fun <T> cipLock(lock: Any, block: () -> T): T {
    sharedLock.lock()
    try {
        return block()
    } finally {
        sharedLock.unlock()
    }
}

private fun formatDate(pattern: String): String {
    val fmt = NSDateFormatter()
    fmt.dateFormat = pattern
    return fmt.stringFromDate(NSDate())
}

actual fun fileTimestamp(): String = formatDate("yyyyMMdd_HHmmss")

actual fun logTime(): String = formatDate("HH:mm:ss")

/** 导出：写临时文件（POSIX）后弹系统分享面板（可存到「文件」/隔空投送等）。 */
@OptIn(ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)
actual fun saveToDownloads(fileName: String, content: String): Boolean {
    try {
        val tmpDir = NSTemporaryDirectory()
        val path = tmpDir + "/" + fileName
        val bytes = content.encodeToByteArray()
        memScoped {
            val f = fopen(path, "wb") ?: return false
            bytes.usePinned { pinned ->
                fwrite(pinned.addressOf(0), 1u, bytes.size.toULong(), f)
            }
            fclose(f)
        }
        val url = NSURL.fileURLWithPath(path)
        val share = UIActivityViewController(activityItems = listOf(url), applicationActivities = null)
        val window = UIApplication.sharedApplication.keyWindow
        var presenter = window?.rootViewController
        while (presenter?.presentedViewController != null) {
            presenter = presenter.presentedViewController
        }
        presenter?.presentViewController(share, animated = true, completion = null)
        return true
    } catch (t: Throwable) {
        return false
    }
}
