package com.dsh.cipreader.core

import android.content.ContentValues
import android.content.Context
import android.content.SharedPreferences
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExecutorCoroutineDispatcher
import kotlinx.coroutines.asCoroutineDispatcher
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/** Android actual：设置存 SharedPreferences("cip_reader_settings")，键名与原 Java 版一致。 */
private const val PREFS = "cip_reader_settings"

private fun prefs(): SharedPreferences {
    val ctx = PlatformContext.appContext() as? Context
        ?: throw IllegalStateException("PlatformContext 尚未初始化（MainActivity.onCreate 中 init）")
    return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}

internal actual fun settingsGetString(key: String, default: String?): String? =
    prefs().getString(key, default)

internal actual fun settingsPutString(key: String, value: String) {
    prefs().edit().putString(key, value).apply()
}

internal actual fun settingsGetInt(key: String, default: Int): Int =
    prefs().getInt(key, default)

internal actual fun settingsPutInt(key: String, value: Int) {
    prefs().edit().putInt(key, value).apply()
}

/** Android actual：catalog.json 从 assets 读取。 */
internal actual fun readCatalogAsset(): String? {
    val ctx = PlatformContext.appContext() as? Context ?: return null
    return try {
        ctx.assets.open("catalog.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
    } catch (e: Throwable) {
        null
    }
}

/** Android actual：单线程 io dispatcher（对应 Java 版 Executors.newSingleThreadExecutor）。 */
internal actual fun createCipIoDispatcher(): CoroutineDispatcher =
    Executors.newSingleThreadExecutor { r -> Thread(r, "cip-io") }.asCoroutineDispatcher()

internal actual fun closeCipIoDispatcher(dispatcher: CoroutineDispatcher) {
    (dispatcher as? ExecutorCoroutineDispatcher)?.close()
}

/** Android actual：synchronized 对象锁。 */
internal actual fun <T> cipLock(lock: Any, block: () -> T): T =
    synchronized(lock) { block() }

actual fun fileTimestamp(): String =
    SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())

actual fun logTime(): String =
    SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())

/** Android actual：API29+ MediaStore 导出到 Download/DSH-Go（无需存储权限）。 */
actual fun saveToDownloads(fileName: String, content: String): Boolean {
    val ctx = PlatformContext.appContext() as? Context ?: return false
    return try {
        val cv = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
            put(
                MediaStore.MediaColumns.RELATIVE_PATH,
                Environment.DIRECTORY_DOWNLOADS + "/DSH-Go"
            )
        }
        val uri = ctx.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv)
            ?: return false
        val os = ctx.contentResolver.openOutputStream(uri) ?: return false
        os.use { it.write(content.toByteArray(Charsets.UTF_8)) }
        true
    } catch (e: Throwable) {
        false
    }
}
