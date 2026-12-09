package com.dsh.cipreader;

/**
 * One parameter from the communication specification, mapped to a CIP array
 * element. Modbus addresses from the source document are deliberately ignored.
 */
public final class CatalogEntry {
    public static final String SECTION_COMMON = "common";
    public static final String SECTION_A = "laser_a";
    public static final String SECTION_B = "laser_b";
    public static final String SECTION_C = "c";
    public static final String SECTION_D = "d";

    public final String id;
    public final String name;
    public final String section;
    public final int index;
    public final String unit;
    public final boolean defined;
    /** Functional page group from the document (laser, marking, tab, ...). */
    public final String group;
    /** For C/D: parameter set 1..100. Zero for other functions. */
    public final int subgroup;
    /** For C/D: field slot 0..15 inside the parameter set. */
    public final int slot;

    public CatalogEntry(String id, String name, String section, int index,
                        String unit, boolean defined, String group,
                        int subgroup, int slot) {
        this.id = id;
        this.name = name;
        this.section = section;
        this.index = index;
        this.unit = unit;
        this.defined = defined;
        this.group = group;
        this.subgroup = subgroup;
        this.slot = slot;
    }

    public boolean isLaserScoped() {
        return SECTION_A.equals(section) || SECTION_B.equals(section);
    }

    /** CIP tag name, e.g. A1, B3, A, C, D. */
    public String tag(int laser) {
        switch (section) {
            case SECTION_A:
                return "A" + laser;
            case SECTION_B:
                return "B" + laser;
            case SECTION_C:
                return "C";
            case SECTION_D:
                return "D";
            case SECTION_COMMON:
            default:
                return "A";
        }
    }

    /** Display address, e.g. A1[45], B2[0], A[0], C[1599]. */
    public String address(int laser) {
        return tag(laser) + "[" + index + "]";
    }

    public String sectionLabel() {
        switch (section) {
            case SECTION_A: return "A 激光";
            case SECTION_B: return "B 極耳";
            case SECTION_C: return "C 參數";
            case SECTION_D: return "D 參數2";
            case SECTION_COMMON:
            default: return "共用 A";
        }
    }
}
