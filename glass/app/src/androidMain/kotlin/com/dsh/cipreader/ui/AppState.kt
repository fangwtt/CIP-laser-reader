package com.dsh.cipreader.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dsh.cipreader.CipSession
import com.dsh.cipreader.CipSettings
import com.dsh.cipreader.Ui

/** 首页采集样本（功率% / 频率kHz / 速度 m/min / 累计秒）。 */
class Sample(val power: Double?, val freq: Double?, val speedMmin: Double?, val tSec: Int)

/**
 * 全局应用状态：连接、页签、激光、采集缓冲、写队列计数。
 * 数据读写一律经 CipSession（单地址串行、写后 300ms、写前探读、回读比对）。
 */
class AppState(val context: Context, val session: CipSession) {

    var status by mutableIntStateOf(CipSession.ST_DISCONNECTED)
        private set

    var page by mutableIntStateOf(0)
        private set

    var laser by mutableIntStateOf(1)
        private set

    var laserCount by mutableIntStateOf(8)
        private set

    var pendingWrites by mutableIntStateOf(0)
        private set

    var refreshTick by mutableIntStateOf(0)
        private set

    var readRequest by mutableIntStateOf(0)
        private set

    /** 顶部「读取本页」：所有页面统一入口。 */
    fun requestRead() {
        readRequest++
    }

    var intervalSec by mutableIntStateOf(2)
        private set

    /** 首页趋势：180 点环形缓冲。 */
    val samples = androidx.compose.runtime.mutableStateListOf<Sample>()
    private var sampleCount = 0

    init {
        session.addStatusListener { s -> status = s }
        laserCount = session.laserCount()
        laser = session.laser()
        intervalSec = CipSettings.prefs(context)
            .getInt("sample_interval", 2).coerceIn(1, 10)
    }

    fun selectPage(p: Int) {
        page = p
    }

    /** 激光器显示名称：优先自定义名，否则 L1..L8。 */
    fun laserLabel(n: Int): String {
        val name = CipSettings.prefs(context).getString("laser_name_$n", null)
        return if (name.isNullOrBlank()) "L$n" else name
    }

    fun setLaserName(n: Int, name: String) {
        CipSettings.prefs(context).edit().putString("laser_name_$n", name.trim()).apply()
    }

    fun selectLaser(n: Int) {
        session.setLaser(n)
        laser = session.laser()
        readRequest++
    }

    /** 设置页改激光数量：静默重连。 */
    fun updateLaserCount(n: Int) {
        val v = n.coerceIn(1, 8)
        CipSettings.prefs(context).edit().putInt("laser_count", v).apply()
        laserCount = session.laserCount()
        laser = session.laser()
        session.disconnect()
        session.connect(true)
    }

    fun setInterval(n: Int) {
        intervalSec = n.coerceIn(1, 10)
        CipSettings.prefs(context).edit().putInt("sample_interval", intervalSec).apply()
    }

    fun addSample(power: Double?, freq: Double?, speedMmin: Double?) {
        sampleCount++
        samples.add(Sample(power, freq, speedMmin, sampleCount * intervalSec))
        while (samples.size > 180) samples.removeAt(0)
    }

    fun connect() {
        session.connect(false)
    }

    fun disconnect() {
        session.disconnect()
    }

    /** 套用 A[7]=1（不回读）；写后读 A[6]：0=参数正确，1=有参数不正确。 */
    fun apply(onDone: (Boolean, String) -> Unit = { _, _ -> }) {
        pendingWrites++
        session.write("A", 7, 1.0) { ok, msg ->
            pendingWrites--
            if (ok > 0) {
                session.readValue("A", 6) { t, i, v ->
                    refreshTick++
                    if (v == null || v == 0.0) {
                        toast("参数已套用（A[6]=0，参数正确），已重新读取当前页")
                        onDone(true, "")
                    } else {
                        toast("参数已写入，但 A[6]=1：存在不正确的参数，请检查")
                        onDone(false, "A[6]=1 参数不正确")
                    }
                }
            } else {
                toast("套用失败：" + msg)
                onDone(false, msg)
            }
        }
    }

    fun statusColor(): androidx.compose.ui.graphics.Color {
        return when (status) {
            CipSession.ST_CONNECTED -> Tokens.Ok
            CipSession.ST_CONNECTING -> Tokens.Warn
            CipSession.ST_ERROR -> Tokens.Error
            else -> Tokens.TextMuted
        }
    }

    fun statusText(): String = session.statusText()

    /** 页面内流水通知（替代系统 Toast）。 */
    var notice by mutableStateOf("")

    fun clearNotice() {
        notice = ""
    }

    fun toast(msg: String) {
        notice = msg
    }
}
