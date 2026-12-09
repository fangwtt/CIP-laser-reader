package com.dsh.cipreader;

import com.dsh.cip.ValueType;

/**
 * Display/write format for one catalog address. AUTO trusts the CIP type code.
 * HEX is display-only; writes fall back to REAL unless another format is chosen.
 */
public enum ValueFormat {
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

    public final String label;
    public final ValueType type;
    public final boolean hex;

    ValueFormat(String label, ValueType type, boolean hex) {
        this.label = label;
        this.type = type;
        this.hex = hex;
    }

    public static ValueFormat fromName(String name) {
        if (name == null) return AUTO;
        try {
            return valueOf(name);
        } catch (IllegalArgumentException ignored) {
            return AUTO;
        }
    }

    public ValueType writeType() {
        return type == null ? ValueType.REAL : type;
    }

    /** Short badge shown in the table. */
    public String badge() {
        if (this == AUTO) return "AUTO";
        if (this == HEX) return "HEX";
        return type != null ? type.name() : name();
    }

    @Override
    public String toString() {
        return label;
    }
}
