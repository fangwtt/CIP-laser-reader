package com.dsh.cipreader.core

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToLong

/**
 * 跨平台数字格式化（Java 端 String.format(Locale.US, ...) 的等价实现，
 * 供 Ui / TagChunk / CipSession 使用；不依赖 java.text / java.util.Locale）。
 */
internal object Num {

    /** 四舍五入到 decimals 位小数，固定位宽输出（如 fmt4(1.5) = "1.5000"）。 */
    fun fixed(v: Double, decimals: Int): String {
        if (v.isNaN()) return "NaN"
        if (v.isInfinite()) return if (v > 0) "∞" else "-∞"
        val neg = v < 0.0
        val av = abs(v)
        if (av >= 1e15) {
            // 超出精确表示范围，退回科学计数
            return sci(v, decimals)
        }
        val scale = 10.0.pow(decimals)
        val rounded = (av * scale).roundToLong()
        val intPart = rounded / scale.toLong()
        val frac = (rounded % scale.toLong()).toString().padStart(decimals, '0')
        val sign = if (neg && (intPart != 0L || frac.any { it != '0' })) "-" else ""
        return if (decimals > 0) "$sign$intPart.$frac" else "$sign$intPart"
    }

    /** fixed(v, 4)，去掉末尾多余的 0 和小数点（trimNum 语义）。 */
    fun trim4(v: Double): String = trimZeros(fixed(v, 4))

    /** fixed(v, 2)，去掉末尾多余的 0 和小数点（Java "0.####" 近似）。 */
    fun trim2(v: Double): String = trimZeros(fixed(v, 2))

    /** 与 Java TagChunk.formatDouble 一致的显示格式：0.####，超出范围用 0.####E0。 */
    fun display(v: Double): String {
        val absV = abs(v)
        return if (absV != 0.0 && (absV >= 10_000_000.0 || absV < 0.0001)) {
            sci(v, 4)
        } else {
            trim4(v)
        }
    }

    /** 手动科学计数法：d.ddddE±n。 */
    fun sci(v: Double, decimals: Int): String {
        if (v == 0.0) return "0"
        val neg = v < 0.0
        val av = abs(v)
        var exp = floor(log10(av)).toInt()
        var mant = av / 10.0.pow(exp)
        if (mant >= 10.0) {
            mant /= 10.0
            exp++
        }
        if (mant < 1.0) {
            mant *= 10.0
            exp--
        }
        val mantStr = trimZeros(fixed(mant, decimals))
        return "${if (neg) "-" else ""}$mantStr" + "E" + (if (exp >= 0) "+" else "") + exp
    }

    /** 恰好 decimals 位小数（Java String.format("%.Nf") 语义）。 */
    fun fmt(v: Double, decimals: Int): String = fixed(v, decimals)

    private fun trimZeros(s: String): String {
        if (!s.contains('.')) return s
        var end = s.length
        while (end > 0 && s[end - 1] == '0') end--
        if (end > 0 && s[end - 1] == '.') end--
        return s.substring(0, end)
    }

    /** 无符号 64 位十进制（对应 Java TagChunk.unsignedToString）。 */
    fun unsignedToString(value: Long): String {
        if (value >= 0) return value.toString()
        val quotient = (value ushr 1) / 5
        val remainder = value - quotient * 10
        return quotient.toString() + remainder
    }

    /** 数值安全解析（Java Ui.parseNumber）。 */
    fun parseNumber(text: String?): Double? {
        if (text == null) return null
        val v = text.trim().toDoubleOrNull() ?: return null
        return if (v.isNaN() || v.isInfinite()) null else v
    }
}
