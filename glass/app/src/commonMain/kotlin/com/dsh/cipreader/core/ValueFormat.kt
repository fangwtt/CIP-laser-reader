package com.dsh.cipreader.core

import com.dsh.cipreader.core.cip.ValueType

/**
 * 单个目录地址的显示/写入格式（ValueFormat.java 的 Kotlin 移植）。
 * AUTO 信任 CIP 类型码；HEX 仅显示，写入回退 REAL（除非另选格式）。
 */
enum class ValueFormat(
    val label: String,
    val type: ValueType?,
    val hex: Boolean
) {
    AUTO("自动（PLC 类型）", null, false),
    REAL("REAL 浮点", ValueType.REAL, false),
    DINT("DINT 32位整数", ValueType.DINT, false),
    UDINT("UDINT 32位无符号", ValueType.UDINT, false),
    DWORD("DWORD 32位无符号", ValueType.DWORD, false),
    INT("INT 16位整数", ValueType.INT, false),
    UINT("UINT 16位无符号", ValueType.UINT, false),
    WORD("WORD 16位", ValueType.WORD, false),
    BOOL("BOOL", ValueType.BOOL, false),
    HEX("HEX 原始字节", null, true);

    fun writeType(): ValueType = type ?: ValueType.REAL

    /** 表格里的短徽标。 */
    fun badge(): String = when (this) {
        AUTO -> "AUTO"
        HEX -> "HEX"
        else -> type?.name ?: name
    }

    override fun toString(): String = label

    companion object {
        fun fromName(name: String?): ValueFormat {
            if (name == null) return AUTO
            return entries.firstOrNull { it.name == name } ?: AUTO
        }
    }
}
