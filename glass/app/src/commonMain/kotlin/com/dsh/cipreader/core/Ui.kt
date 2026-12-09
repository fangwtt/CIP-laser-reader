package com.dsh.cipreader.core

import kotlin.math.roundToLong

/**
 * 页面构建小工具（Ui.java 的 Kotlin 移植）。
 * 格式化函数 + 平台导出（saveToDownloads 为 expect/actual）。
 */
object Ui {

    /** 恰好 4 位小数；空值显示 —。 */
    fun fmt4(v: Double?): String = if (v == null) "—" else Num.fmt(v, 4)

    /** 恰好 2 位小数；空值显示 —。 */
    fun fmt2(v: Double?): String = if (v == null) "—" else Num.fmt(v, 2)

    /** 最多 4 位小数并去掉末尾多余的 0。 */
    fun trimNum(v: Double?): String = if (v == null) "—" else Num.trim4(v)

    /** 参数页数值显示：4 位小数；0/1 字段显示 开/关；区间语义字段显示整数。 */
    fun valueText(v: Double?, unit: String?): String {
        if (v == null) return "—"
        if (unit == "0/1") {
            if (v == 1.0) return "开"
            if (v == 0.0) return "关"
            return trimNum(v)
        }
        if (unit != null && Regex("\\d+~\\d+").matches(unit)) {
            return v.roundToLong().toString()
        }
        return Num.fmt(v, 4)
    }

    /** 安全解析小数。 */
    fun parseNumber(text: String?): Double? = Num.parseNumber(text)

    /** mm:ss 时间轴标签。 */
    fun mmss(totalSeconds: Int): String {
        val m = totalSeconds / 60
        val s = totalSeconds % 60
        return "-$m:${s.toString().padStart(2, '0')}"
    }
}
