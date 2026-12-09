package com.dsh.cip;

import java.util.Locale;

/**
 * CIP element type. AUTO uses the type code returned by the PLC.
 */
public enum ValueType {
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

    public final String label;
    public final int width;
    public final boolean floating;
    public final boolean unsigned;

    ValueType(String label, int width, boolean floating, boolean unsigned) {
        this.label = label;
        this.width = width;
        this.floating = floating;
        this.unsigned = unsigned;
    }

    public static ValueType fromName(String name) {
        if (name == null) return AUTO;
        try {
            return valueOf(name);
        } catch (IllegalArgumentException ignored) {
            return AUTO;
        }
    }

    public int cipCode() {
        switch (this) {
            case BOOL: return 0x00C1;
            case SINT: return 0x00C2;
            case INT: return 0x00C3;
            case DINT: return 0x00C4;
            case LINT: return 0x00C5;
            case USINT: return 0x00C6;
            case UINT: return 0x00C7;
            case UDINT: return 0x00C8;
            case ULINT: return 0x00C9;
            case REAL: return 0x00CA;
            case LREAL: return 0x00CB;
            case BYTE: return 0x00D1;
            case WORD: return 0x00D2;
            case DWORD: return 0x00D3;
            case LWORD: return 0x00D4;
            case AUTO:
            default: return 0;
        }
    }

    @Override
    public String toString() {
        return label;
    }

    public static ValueType fromTypeCode(int code) {
        switch (code) {
            case 0x00C1: return BOOL;
            case 0x00C2: return SINT;
            case 0x00C3: return INT;
            case 0x00C4: return DINT;
            case 0x00C5: return LINT;
            case 0x00C6: return USINT;
            case 0x00C7: return UINT;
            case 0x00C8: return UDINT;
            case 0x00C9: return ULINT;
            case 0x00CA: return REAL;
            case 0x00CB: return LREAL;
            case 0x00D1: return BYTE;
            case 0x00D2: return WORD;
            case 0x00D3: return DWORD;
            case 0x00D4: return LWORD;
            default: return null;
        }
    }

    public static String typeName(int code) {
        switch (code) {
            case 0x00C1: return "BOOL";
            case 0x00C2: return "SINT";
            case 0x00C3: return "INT";
            case 0x00C4: return "DINT";
            case 0x00C5: return "LINT";
            case 0x00C6: return "USINT";
            case 0x00C7: return "UINT";
            case 0x00C8: return "UDINT";
            case 0x00C9: return "ULINT";
            case 0x00CA: return "REAL";
            case 0x00CB: return "LREAL";
            case 0x00D1: return "BYTE";
            case 0x00D2: return "WORD";
            case 0x00D3: return "DWORD";
            case 0x00D4: return "LWORD";
            default:
                return String.format(Locale.US, "TYPE_0x%04X", code);
        }
    }
}
