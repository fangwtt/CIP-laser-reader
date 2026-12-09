package com.dsh.cipreader;

import com.dsh.cip.TagChunk;

/** A reference to one element inside a TagChunk, kept for format switching. */
public final class ValueRef {
    public final TagChunk chunk;
    public final int offset;

    public ValueRef(TagChunk chunk, int offset) {
        this.chunk = chunk;
        this.offset = offset;
    }

    public String format(ValueFormat format) {
        if (format == ValueFormat.HEX) return chunk.hex(offset);
        if (format == ValueFormat.AUTO) return chunk.format(offset);
        return chunk.formatAs(offset, format.type);
    }

    public String hex() {
        return chunk.hex(offset);
    }

    public String actualType() {
        return chunk.typeName;
    }

    public String typeLabel(ValueFormat format) {
        if (format == ValueFormat.AUTO) return chunk.typeName;
        if (format == ValueFormat.HEX) return "HEX";
        String badge = format.badge();
        if (format.type != null && !format.type.name().equals(chunk.typeName)) {
            return badge + "*";
        }
        return badge;
    }
}
