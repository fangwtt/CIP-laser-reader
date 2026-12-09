package com.dsh.cipreader.core.cip

/**
 * CIP 元素类型（ValueType.java 的 Kotlin 移植）。
 * AUTO 使用 PLC 返回的类型码。
 */
enum class ValueType(
    val label: String,
    val width: Int,
    val floating: Boolean,
    val unsigned: Boolean
) {
    AUTO("自动识别", 0, false, false),
    BOOL("BOOL", 1, false, true),
    SINT("SINT 8位有符号", 1, false, false),
    INT("INT 16位有符号", 2, false, false),
    DINT("DINT 32位有符号", 4, false, false),
    LINT("LINT 64位有符号", 8, false, false),
    USINT("USINT 8位无符号", 1, false, true),
    UINT("UINT 16位无符号", 2, false, true),
    UDINT("UDINT 32位无符号", 4, false, true),
    ULINT("ULINT 64位无符号", 8, false, true),
    REAL("REAL 32位浮点", 4, true, false),
    LREAL("LREAL 64位浮点", 8, true, false),
    BYTE("BYTE 8位", 1, false, true),
    WORD("WORD 16位", 2, false, true),
    DWORD("DWORD 32位", 4, false, true),
    LWORD("LWORD 64位", 8, false, true);

    fun cipCode(): Int = when (this) {
        BOOL -> 0x00C1
        SINT -> 0x00C2
        INT -> 0x00C3
        DINT -> 0x00C4
        LINT -> 0x00C5
        USINT -> 0x00C6
        UINT -> 0x00C7
        UDINT -> 0x00C8
        ULINT -> 0x00C9
        REAL -> 0x00CA
        LREAL -> 0x00CB
        BYTE -> 0x00D1
        WORD -> 0x00D2
        DWORD -> 0x00D3
        LWORD -> 0x00D4
        AUTO -> 0
    }

    override fun toString(): String = label

    companion object {
        fun fromName(name: String?): ValueType {
            if (name == null) return AUTO
            return entries.firstOrNull { it.name == name } ?: AUTO
        }

        fun fromTypeCode(code: Int): ValueType? = when (code) {
            0x00C1 -> BOOL
            0x00C2 -> SINT
            0x00C3 -> INT
            0x00C4 -> DINT
            0x00C5 -> LINT
            0x00C6 -> USINT
            0x00C7 -> UINT
            0x00C8 -> UDINT
            0x00C9 -> ULINT
            0x00CA -> REAL
            0x00CB -> LREAL
            0x00D1 -> BYTE
            0x00D2 -> WORD
            0x00D3 -> DWORD
            0x00D4 -> LWORD
            else -> null
        }

        fun typeName(code: Int): String = when (code) {
            0x00C1 -> "BOOL"
            0x00C2 -> "SINT"
            0x00C3 -> "INT"
            0x00C4 -> "DINT"
            0x00C5 -> "LINT"
            0x00C6 -> "USINT"
            0x00C7 -> "UINT"
            0x00C8 -> "UDINT"
            0x00C9 -> "ULINT"
            0x00CA -> "REAL"
            0x00CB -> "LREAL"
            0x00D1 -> "BYTE"
            0x00D2 -> "WORD"
            0x00D3 -> "DWORD"
            0x00D4 -> "LWORD"
            else -> "TYPE_0x" + hex4(code)
        }

        internal fun hex4(v: Int): String = v.toString(16).uppercase().padStart(4, '0')
    }
}
