package com.dsh.cipreader.core.cip

import com.dsh.cipreader.core.Num
import com.dsh.cipreader.core.ValueFormat

/**
 * 一次 CIP 标签读取的块数据（TagChunk.java 的 Kotlin 移植）。
 * 保留原始字节，UI 可以按 REAL/DINT/UDINT/WORD/BOOL/HEX 重解释而无需再次联网。
 */
class TagChunk(
    val startIndex: Int,
    val typeCode: Int,
    val typeName: String,
    val floating: Boolean,
    val unsigned: Boolean,
    val width: Int,
    val values: List<Any>,
    raw: ByteArray?
) {
    val raw: ByteArray = raw ?: ByteArray(0)

    fun format(i: Int): String {
        val value = values[i]
        if (floating) {
            return Num.display((value as Number).toDouble())
        }
        val v = (value as Number).toLong()
        return if (unsigned) Num.unsignedToString(v) else v.toString()
    }

    /** 用同宽度的另一种 CIP 类型重解释元素 i；宽度不符时返回提示而非抛异常。 */
    fun formatAs(i: Int, type: ValueType?): String {
        if (type == null || type == ValueType.AUTO) return format(i)
        if (type.width != width) {
            return "格式不符 ${type.width}≠$width"
        }
        val off = i * width
        if (off < 0 || off + width > raw.size) return "—"
        return when (type) {
            ValueType.BOOL -> if (raw[off] == 0.toByte()) "0" else "1"
            ValueType.SINT -> raw[off].toString()
            ValueType.USINT, ValueType.BYTE -> (raw[off].toInt() and 0xFF).toString()
            ValueType.INT -> u16(raw, off).toShort().toString()
            ValueType.UINT, ValueType.WORD -> u16(raw, off).toString()
            ValueType.DINT -> le32(raw, off).toInt().toString()
            ValueType.UDINT, ValueType.DWORD -> le32(raw, off).toString()
            ValueType.LINT -> le64(raw, off).toString()
            ValueType.ULINT, ValueType.LWORD -> Num.unsignedToString(le64(raw, off))
            ValueType.REAL -> Num.display(Float.fromBits(le32(raw, off).toInt()).toDouble())
            ValueType.LREAL -> Num.display(Double.fromBits(le64(raw, off)))
            else -> format(i)
        }
    }

    /** 元素 i 的原始字节，大写十六进制带空格。 */
    fun hex(i: Int): String {
        val off = i * width
        if (off < 0 || off + width > raw.size) return "—"
        val sb = StringBuilder(width * 3)
        for (k in 0 until width) {
            if (k > 0) sb.append(' ')
            sb.append(hex2(raw[off + k].toInt() and 0xFF))
        }
        return sb.toString()
    }

    private fun hex2(v: Int): String = v.toString(16).uppercase().padStart(2, '0')

    companion object {
        internal fun u16(b: ByteArray, off: Int): Int =
            (b[off].toInt() and 0xFF) or ((b[off + 1].toInt() and 0xFF) shl 8)

        internal fun le32(b: ByteArray, off: Int): Long =
            ((b[off].toLong() and 0xFF)) or
                ((b[off + 1].toLong() and 0xFF) shl 8) or
                ((b[off + 2].toLong() and 0xFF) shl 16) or
                ((b[off + 3].toLong() and 0xFF) shl 24)

        internal fun le64(b: ByteArray, off: Int): Long =
            le32(b, off) or (le32(b, off + 4) shl 32)
    }
}

/** TagChunk 内元素的引用（ValueRef.java 的 Kotlin 移植），用于格式切换。 */
class ValueRef(val chunk: TagChunk, val offset: Int) {
    fun format(format: ValueFormat): String = when (format) {
        ValueFormat.HEX -> chunk.hex(offset)
        ValueFormat.AUTO -> chunk.format(offset)
        else -> chunk.formatAs(offset, format.type)
    }

    fun hex(): String = chunk.hex(offset)

    fun actualType(): String = chunk.typeName

    fun typeLabel(format: ValueFormat): String = when (format) {
        ValueFormat.AUTO -> chunk.typeName
        ValueFormat.HEX -> "HEX"
        else -> {
            val badge = format.badge()
            if (format.type != null && format.type.name != chunk.typeName) "$badge*" else badge
        }
    }
}
