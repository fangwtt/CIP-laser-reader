package com.dsh.cipreader.core

import com.dsh.cipreader.core.cip.CipClient

/**
 * 连接设置（CipSettings.java 的 Kotlin 移植）。
 * Android 版存 SharedPreferences("cip_reader_settings")；iOS 版存 NSUserDefaults，
 * 键名一致（ip / port / mode）。
 */
object CipSettings {
    const val KEY_IP = "ip"
    const val KEY_PORT = "port"
    const val KEY_MODE = "mode"

    fun host(): String = (settingsGetString(KEY_IP, null) ?: "192.168.1.10").trim()

    fun port(): Int {
        val text = settingsGetString(KEY_PORT, null) ?: "44818"
        val p = text.trim().toIntOrNull() ?: return 44818
        return if (p > 0 && p < 65536) p else 44818
    }

    fun connectedMode(): Boolean = settingsGetInt(KEY_MODE, 0) == 1

    fun save(host: String, port: Int, connectedMode: Boolean) {
        settingsPutString(KEY_IP, host)
        settingsPutString(KEY_PORT, port.toString())
        settingsPutInt(KEY_MODE, if (connectedMode) 1 else 0)
    }

    fun newClient(): CipClient =
        CipClient(host(), port(), 4000, connectedMode())

    // ------------------------------------------------------------------ 其他 UI 设置

    /** 端口原样字符串（设置页编辑框用）。 */
    fun portText(): String = settingsGetString(KEY_PORT, null) ?: "44818"

    /** 模式 0/1（设置页 chips 用）。 */
    fun modeInt(): Int = settingsGetInt(KEY_MODE, 0)

    fun sampleInterval(): Int = settingsGetInt("sample_interval", 2)

    fun setSampleInterval(sec: Int) {
        settingsPutInt("sample_interval", sec)
    }

    fun laserCount(): Int = settingsGetInt("laser_count", 8)

    fun setLaserCount(n: Int) {
        settingsPutInt("laser_count", n)
    }

    fun laserName(n: Int): String? = settingsGetString("laser_name_$n", null)

    fun setLaserName(n: Int, name: String) {
        settingsPutString("laser_name_$n", name)
    }
}
