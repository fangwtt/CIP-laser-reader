package com.dsh.cipreader;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Loads the generated catalog asset. The catalog order follows the source
 * document: common A, per-laser A, per-laser B, global C, global D.
 */
public final class Catalog {
    private static Catalog instance;

    public final List<CatalogEntry> entries;
    private final Map<String, List<CatalogEntry>> bySection = new LinkedHashMap<>();
    private final Map<String, List<CatalogEntry>> byGroup = new LinkedHashMap<>();

    private Catalog(List<CatalogEntry> entries) {
        this.entries = Collections.unmodifiableList(entries);
        for (String section : sectionKeys()) {
            bySection.put(section, new ArrayList<>());
        }
        for (String group : groupKeys()) {
            byGroup.put(group, new ArrayList<>());
        }
        for (CatalogEntry entry : entries) {
            List<CatalogEntry> list = bySection.get(entry.section);
            if (list != null) list.add(entry);
            List<CatalogEntry> groupList = byGroup.get(entry.group);
            if (groupList != null) groupList.add(entry);
        }
        for (List<CatalogEntry> list : bySection.values()) {
            Collections.unmodifiableList(list);
        }
        for (List<CatalogEntry> list : byGroup.values()) {
            Collections.unmodifiableList(list);
        }
    }

    public static synchronized Catalog get(Context context) {
        if (instance == null) {
            instance = load(context.getApplicationContext());
        }
        return instance;
    }

    private static Catalog load(Context context) {
        try (InputStream in = context.getAssets().open("catalog.json")) {
            byte[] bytes = readAll(in);
            JSONObject root = new JSONObject(new String(bytes, StandardCharsets.UTF_8));
            JSONArray array = root.getJSONArray("entries");
            List<CatalogEntry> list = new ArrayList<>(array.length());
            for (int i = 0; i < array.length(); i++) {
                JSONObject o = array.getJSONObject(i);
                list.add(new CatalogEntry(
                        o.getString("id"),
                        o.getString("name"),
                        o.getString("section"),
                        o.getInt("index"),
                        o.optString("unit", ""),
                        o.optBoolean("defined", true),
                        o.optString("group", "reserved"),
                        o.optInt("subgroup", 0),
                        o.optInt("slot", 0)));
            }
            return new Catalog(list);
        } catch (Exception e) {
            throw new IllegalStateException("参数目录加载失败: " + e.getMessage(), e);
        }
    }

    private static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(256 * 1024);
        byte[] buffer = new byte[8192];
        int n;
        while ((n = in.read(buffer)) >= 0) {
            out.write(buffer, 0, n);
        }
        return out.toByteArray();
    }

    public static String[] groupKeys() {
        return new String[]{
                "common", "laser", "marking", "lens", "tab", "shape", "hole",
                "io", "device", "preview", "correction", "command",
                "pole_a", "pole_b", "c", "d", "reserved"
        };
    }

    public static String groupLabel(String group) {
        switch (group) {
            case "common": return "共用 A";
            case "laser": return "A 激光设定";
            case "marking": return "A 雷雕参数";
            case "lens": return "A 镜头校正";
            case "tab": return "A 极耳参数";
            case "shape": return "A 其他形状";
            case "hole": return "A 定位孔参数";
            case "io": return "A I/O 设定";
            case "device": return "A 设备设定";
            case "preview": return "A 轨迹预览";
            case "correction": return "A 纠偏";
            case "command": return "A 指令";
            case "pole_a": return "A 极片参数";
            case "pole_b": return "B 极片参数";
            case "c": return "C 极耳参数（100组）";
            case "d": return "D 极耳参数-2（100组）";
            case "reserved":
            default: return "A 保留地址";
        }
    }

    public static String[] sectionKeys() {
        return new String[]{
                CatalogEntry.SECTION_COMMON,
                CatalogEntry.SECTION_A,
                CatalogEntry.SECTION_B,
                CatalogEntry.SECTION_C,
                CatalogEntry.SECTION_D
        };
    }

    public static String sectionLabel(String section) {
        switch (section) {
            case CatalogEntry.SECTION_A: return "A 激光";
            case CatalogEntry.SECTION_B: return "B 極耳";
            case CatalogEntry.SECTION_C: return "C 參數";
            case CatalogEntry.SECTION_D: return "D 參數2";
            case CatalogEntry.SECTION_COMMON:
            default: return "共用 A";
        }
    }

    public List<CatalogEntry> section(String section) {
        List<CatalogEntry> list = bySection.get(section);
        return list == null ? Collections.emptyList() : list;
    }

    public List<CatalogEntry> group(String group) {
        List<CatalogEntry> list = byGroup.get(group);
        return list == null ? Collections.emptyList() : list;
    }

    public List<CatalogEntry> subgroup(String group, int subgroup) {
        List<CatalogEntry> source = byGroup.get(group);
        if (source == null) return Collections.emptyList();
        List<CatalogEntry> result = new ArrayList<>();
        for (CatalogEntry entry : source) {
            if (entry.subgroup == subgroup) result.add(entry);
        }
        return result;
    }

    public static boolean hasSubgroups(String group) {
        return "c".equals(group) || "d".equals(group);
    }

    public CatalogEntry findBySectionIndex(String section, int index) {
        List<CatalogEntry> list = bySection.get(section);
        if (list == null) return null;
        for (CatalogEntry entry : list) {
            if (entry.index == index) return entry;
        }
        return null;
    }

    public CatalogEntry findById(String id) {
        for (CatalogEntry entry : entries) {
            if (entry.id.equals(id)) return entry;
        }
        return null;
    }
}
