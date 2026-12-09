package com.dsh.cip;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.List;
import java.util.Locale;

/**
 * One chunk of values read from a CIP tag.
 *
 * The raw CIP payload is kept so the UI can reinterpret the same bytes as
 * REAL, DINT, UDINT, WORD, BOOL or HEX without another network round trip.
 */
public final class TagChunk {
    public final int startIndex;
    public final int typeCode;
    public final String typeName;
    public final boolean floating;
    public final boolean unsigned;
    public final int width;
    public final List<Object> values;
    public final byte[] raw;

    public TagChunk(int startIndex, int typeCode, String typeName,
                    boolean floating, boolean unsigned, int width,
                    List<Object> values, byte[] raw) {
        this.startIndex = startIndex;
        this.typeCode = typeCode;
        this.typeName = typeName;
        this.floating = floating;
        this.unsigned = unsigned;
        this.width = width;
        this.values = values;
        this.raw = raw == null ? new byte[0] : raw;
    }

    public String format(int i) {
        Object value = values.get(i);
        if (floating) {
            return formatDouble(((Number) value).doubleValue());
        }
        long v = ((Number) value).longValue();
        return unsigned ? unsignedToString(v) : Long.toString(v);
    }

    /**
     * Reinterpret element {@code i} using another CIP type of the same width.
     * Returns a human-readable message instead of throwing on mismatch.
     */
    public String formatAs(int i, ValueType type) {
        if (type == null || type == ValueType.AUTO) return format(i);
        if (type.width != width) {
            return "格式不符 " + type.width + "≠" + width;
        }
        int off = i * width;
        if (off < 0 || off + width > raw.length) return "—";
        switch (type) {
            case BOOL:
                return raw[off] == 0 ? "0" : "1";
            case SINT:
                return Long.toString(raw[off]);
            case USINT:
            case BYTE:
                return Integer.toString(raw[off] & 0xFF);
            case INT:
                return Integer.toString((short) u16(raw, off));
            case UINT:
            case WORD:
                return Integer.toString(u16(raw, off));
            case DINT:
                return Integer.toString((int) le32(raw, off));
            case UDINT:
            case DWORD:
                return Long.toString(le32(raw, off));
            case LINT:
                return Long.toString(le64(raw, off));
            case ULINT:
            case LWORD:
                return unsignedToString(le64(raw, off));
            case REAL:
                return formatDouble(Float.intBitsToFloat((int) le32(raw, off)));
            case LREAL:
                return formatDouble(Double.longBitsToDouble(le64(raw, off)));
            default:
                return format(i);
        }
    }

    /** Raw bytes for element i, as hex with spaces. */
    public String hex(int i) {
        int off = i * width;
        if (off < 0 || off + width > raw.length) return "—";
        StringBuilder sb = new StringBuilder(width * 3);
        for (int k = 0; k < width; k++) {
            if (k > 0) sb.append(' ');
            int b = raw[off + k] & 0xFF;
            if (b < 0x10) sb.append('0');
            sb.append(Integer.toHexString(b).toUpperCase(Locale.US));
        }
        return sb.toString();
    }

    public static String formatDouble(double d) {
        if (d == 0.0d) d = 0.0d;
        double abs = Math.abs(d);
        DecimalFormat df;
        if (abs != 0.0d && (abs >= 10_000_000d || abs < 0.0001d)) {
            df = new DecimalFormat("0.####E0", DecimalFormatSymbols.getInstance(Locale.US));
        } else {
            df = new DecimalFormat("0.####", DecimalFormatSymbols.getInstance(Locale.US));
        }
        return df.format(d);
    }

    /** Unsigned 64-bit formatting without java.lang.Long.toUnsignedString (API 26). */
    public static String unsignedToString(long value) {
        if (value >= 0) return Long.toString(value);
        long quotient = (value >>> 1) / 5;
        long remainder = value - quotient * 10;
        return Long.toString(quotient) + remainder;
    }

    private static int u16(byte[] b, int off) {
        return (b[off] & 0xFF) | ((b[off + 1] & 0xFF) << 8);
    }

    private static long le32(byte[] b, int off) {
        return ((long) (b[off] & 0xFF))
                | ((long) (b[off + 1] & 0xFF) << 8)
                | ((long) (b[off + 2] & 0xFF) << 16)
                | ((long) (b[off + 3] & 0xFF) << 24);
    }

    private static long le64(byte[] b, int off) {
        return le32(b, off) | (le32(b, off + 4) << 32);
    }
}
