package com.dsh.cipreader.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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

    var intervalSec by mutableIntStateOf(2)
        private set

    /** 首页趋势：180 点环形缓冲。 */
    val samples = ArrayList<Sample>(200)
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

    fun selectLaser(n: Int) {
        session.setLaser(n)
        laser = session.laser()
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

    /** 套用 A[7]=1（不回读）。 */
    fun apply(onDone: (Boolean, String) -> Unit = { _, _ -> }) {
        pendingWrites++
        session.write("A", 7, 1.0) { ok, msg ->
            pendingWrites--
            if (ok > 0) {
                Ui.toast(context, "已套用 A[7]=1")
                onDone(true, "")
            } else {
                Ui.toast(context, "套用失败：" + msg)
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

    fun toast(msg: String) {
        Ui.toast(context, msg)
    }
}
